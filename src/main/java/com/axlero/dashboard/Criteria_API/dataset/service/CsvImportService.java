package com.axlero.dashboard.Criteria_API.dataset.service;

import com.axlero.dashboard.Criteria_API.dataset.dto.ImportResult;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.dataset.entity.SalesRecord;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetRepository;
import com.axlero.dashboard.Criteria_API.dataset.repository.SalesRecordRepository;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse.FieldError;
import com.axlero.dashboard.Criteria_API.metric.cache.MetricCache;
import com.axlero.dashboard.Criteria_API.validation.PlainText;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Atomic CSV import into sales_records for a single workspace dataset (ADMIN only).
 * Validates every row before persisting anything: if any row is invalid, nothing is saved
 * and 400 VALIDATION_FAILED is returned with row numbers and reasons.
 */
@Service
@RequiredArgsConstructor
public class CsvImportService {

    public static final long MAX_FILE_BYTES = 2L * 1024 * 1024; // 2 MB
    public static final int MAX_ROWS = 10_000;
    private static final int MAX_ERRORS = 50;
    private static final int MAX_TEXT_LENGTH = 255;
    private static final List<String> EXPECTED_HEADER = List.of("region", "product", "amount", "quantity", "saleDate");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "text/csv",
            "application/csv",
            "application/vnd.ms-excel",
            "text/plain",
            "application/octet-stream"
    );

    private final WorkspaceAccessService accessService;
    private final DatasetRepository datasetRepository;
    private final SalesRecordRepository salesRecordRepository;
    private final MetricCache metricCache;

    @Transactional
    public ImportResult importCsv(Long callerId, Long workspaceId, String datasetKey, MultipartFile file) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.ADMIN);

        Dataset dataset = datasetRepository.findByWorkspaceIdAndDatasetKey(workspaceId, datasetKey)
                .orElseThrow(() -> ApiException.notFound("Dataset " + datasetKey + " not found"));

        validateFileMeta(file);

        List<SalesRecord> records = new ArrayList<>();
        List<FieldError> errors = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                throw ApiException.invalidField("file", "CSV file is empty");
            }
            if (headerLine.startsWith("\uFEFF")) {
                headerLine = headerLine.substring(1);
            }
            List<String> header = parseCsvLine(headerLine);
            if (!header.equals(EXPECTED_HEADER)) {
                throw ApiException.invalidField("file",
                        "Invalid header. Expected exact columns: " + String.join(",", EXPECTED_HEADER));
            }

            String line;
            int rowNumber = 1; // header is row 1; first data row is row 2
            int dataRowCount = 0;
            while ((line = reader.readLine()) != null) {
                rowNumber++;
                if (line.isBlank()) {
                    continue;
                }
                dataRowCount++;
                if (dataRowCount > MAX_ROWS) {
                    throw ApiException.invalidField("file",
                            "CSV exceeds the maximum limit of " + MAX_ROWS + " rows");
                }
                List<String> cols = parseCsvLine(line);
                if (cols.size() != EXPECTED_HEADER.size()) {
                    addError(errors, rowNumber, "Expected 5 columns but found " + cols.size());
                    continue;
                }
                SalesRecord record = parseRow(dataset, rowNumber, cols, errors);
                if (record != null) {
                    records.add(record);
                }
            }

            if (dataRowCount == 0) {
                throw ApiException.invalidField("file", "CSV file contains no data rows");
            }
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read uploaded CSV file");
        }

        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }

        salesRecordRepository.saveAll(records);
        salesRecordRepository.flush();
        metricCache.evictDataset(workspaceId, dataset.getDatasetKey());
        return new ImportResult(dataset.getDatasetKey(), records.size());
    }

    private void validateFileMeta(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.invalidField("file", "CSV file is required");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw ApiException.invalidField("file", "File size must not exceed 2 MB");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        boolean okType = ALLOWED_CONTENT_TYPES.stream().anyMatch(contentType::startsWith);
        if (!okType && !filename.endsWith(".csv")) {
            throw ApiException.invalidField("file", "Only CSV files are allowed");
        }
        if ("application/octet-stream".equals(contentType) && !filename.endsWith(".csv")) {
            throw ApiException.invalidField("file", "File must have a .csv extension");
        }
    }

    private SalesRecord parseRow(Dataset dataset, int rowNumber, List<String> cols, List<FieldError> errors) {
        boolean valid = true;
        String region = cols.get(0).trim();
        String product = cols.get(1).trim();
        String amountStr = cols.get(2).trim();
        String quantityStr = cols.get(3).trim();
        String saleDateStr = cols.get(4).trim();

        if (!isSafeText(region)) {
            addError(errors, rowNumber, isFormula(region)
                    ? "region must not start with a formula character (=, +, -, @)"
                    : "region must be non-empty plain text (max 255 chars)");
            valid = false;
        }
        if (!isSafeText(product)) {
            addError(errors, rowNumber, isFormula(product)
                    ? "product must not start with a formula character (=, +, -, @)"
                    : "product must be non-empty plain text (max 255 chars)");
            valid = false;
        }

        BigDecimal amount = null;
        if (isFormula(amountStr)) {
            addError(errors, rowNumber, "amount must not start with a formula character (=, +, -, @)");
            valid = false;
        } else {
            try {
                amount = new BigDecimal(amountStr);
                if (amount.compareTo(BigDecimal.ZERO) < 0) {
                    addError(errors, rowNumber, "amount must be zero or positive");
                    valid = false;
                } else if (amount.scale() > 2) {
                    addError(errors, rowNumber, "amount must have at most 2 decimal places");
                    valid = false;
                } else if (amount.precision() - amount.scale() > 10) {
                    addError(errors, rowNumber, "amount exceeds maximum precision (10 integer digits)");
                    valid = false;
                }
            } catch (NumberFormatException e) {
                addError(errors, rowNumber, "amount must be a valid decimal number");
                valid = false;
            }
        }

        Integer quantity = null;
        if (isFormula(quantityStr)) {
            addError(errors, rowNumber, "quantity must not start with a formula character (=, +, -, @)");
            valid = false;
        } else {
            try {
                quantity = Integer.parseInt(quantityStr);
                if (quantity < 0) {
                    addError(errors, rowNumber, "quantity must be zero or positive");
                    valid = false;
                }
            } catch (NumberFormatException e) {
                addError(errors, rowNumber, "quantity must be a whole integer");
                valid = false;
            }
        }

        LocalDate saleDate = null;
        if (isFormula(saleDateStr)) {
            addError(errors, rowNumber, "saleDate must not start with a formula character (=, +, -, @)");
            valid = false;
        } else {
            try {
                saleDate = LocalDate.parse(saleDateStr);
            } catch (DateTimeParseException e) {
                addError(errors, rowNumber, "saleDate must use YYYY-MM-DD format");
                valid = false;
            }
        }

        if (!valid) {
            return null;
        }

        SalesRecord record = new SalesRecord();
        record.setDataset(dataset);
        record.setRegion(region);
        record.setProduct(product);
        record.setAmount(amount);
        record.setQuantity(quantity);
        record.setSaleDate(saleDate);
        return record;
    }

    private static boolean isFormula(String value) {
        if (value == null || value.isEmpty()) return false;
        char first = value.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r';
    }

    private static boolean isSafeText(String value) {
        return !isFormula(value) && PlainText.isValid(value, MAX_TEXT_LENGTH);
    }

    private static void addError(List<FieldError> errors, int rowNumber, String message) {
        if (errors.size() < MAX_ERRORS) {
            errors.add(new FieldError("row " + rowNumber, message));
        }
    }

    /** Minimal RFC 4180 CSV line parser supporting quoted fields and escaped quotes (""). */
    static List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    result.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(c);
                }
            }
        }
        result.add(current.toString());
        return result;
    }
}
