package com.axlero.dashboard.Criteria_API.dataset.service;

import com.axlero.dashboard.Criteria_API.dataset.dto.ColumnMetadata;
import com.axlero.dashboard.Criteria_API.dataset.dto.DatasetCreateRequest;
import com.axlero.dashboard.Criteria_API.dataset.dto.DatasetResponse;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse.FieldError;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.dataset.entity.DatasetColumn;
import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetColumnRepository;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetRepository;
import com.axlero.dashboard.Criteria_API.dataset.validation.DatasetRequestValidator;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccess;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DatasetService {

    public static final int MAX_DATASETS_PER_WORKSPACE = 5;

    private final DatasetRepository datasetRepository;
    private final DatasetColumnRepository columnRepository;
    private final WorkspaceAccessService accessService;
    private final SalesRecordColumns salesRecordColumns;

    /** Every member can read the datasets: they fill the widget builder dropdowns. */
    @Transactional(readOnly = true)
    public List<DatasetResponse> list(Long callerId, Long workspaceId) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.VIEWER);
        List<Dataset> datasets = datasetRepository.findByWorkspaceIdOrderByNameAscIdAsc(workspaceId);
        if (datasets.isEmpty()) {
            return List.of();
        }
        Map<Long, List<ColumnMetadata>> columnsByDataset = new LinkedHashMap<>();
        for (DatasetColumn column : columnRepository.findByDatasetIds(datasets.stream().map(Dataset::getId).toList())) {
            columnsByDataset.computeIfAbsent(column.getDataset().getId(), id -> new ArrayList<>()).add(toMetadata(column));
        }
        return datasets.stream()
                .map(d -> new DatasetResponse(d.getDatasetKey(), d.getName(), columnsByDataset.getOrDefault(d.getId(), List.of())))
                .toList();
    }

    /**
     * ADMIN only. Order of checks: permission (404 / 403), then the injection checks (400, nothing is saved), then the
     * duplicate key and the 5-dataset limit (409, counted with the workspace row locked). Stored column names are the
     * allowlist's own strings, never the text the client sent.
     */
    @Transactional
    public DatasetResponse create(Long callerId, Long workspaceId, DatasetCreateRequest request) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);

        Map<String, DataType> allowlist = salesRecordColumns.allowlist();
        List<FieldError> errors = DatasetRequestValidator.validate(request, allowlist);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }

        Long wsId = access.workspace().getId();
        if (datasetRepository.findByWorkspaceIdAndDatasetKey(wsId, request.key()).isPresent()) {
            throw ApiException.conflict("A dataset with this key already exists in the workspace");
        }
        if (datasetRepository.countByWorkspaceId(wsId) >= MAX_DATASETS_PER_WORKSPACE) {
            throw ApiException.conflict("A workspace can have at most " + MAX_DATASETS_PER_WORKSPACE + " datasets");
        }

        Dataset dataset = new Dataset();
        dataset.setWorkspace(access.workspace());
        dataset.setDatasetKey(request.key());
        dataset.setName(request.label().trim());
        dataset = datasetRepository.saveAndFlush(dataset);

        List<ColumnMetadata> saved = new ArrayList<>();
        for (ColumnMetadata requested : request.columns()) {
            String canonicalName = DatasetRequestValidator.canonicalKey(requested.key(), allowlist);
            DatasetColumn column = new DatasetColumn();
            column.setDataset(dataset);
            column.setColumnName(canonicalName);
            column.setLabel(requested.label().trim());
            column.setDataType(allowlist.get(canonicalName).name());   // the entity's type, which the validator required to match
            column.setGroupable(requested.groupable());
            column.setFilterable(requested.filterable());
            column.setAllowedAggregations(toCsv(requested.allowedAggregations()));
            saved.add(toMetadata(columnRepository.save(column)));
        }
        columnRepository.flush();
        return new DatasetResponse(dataset.getDatasetKey(), dataset.getName(), saved);
    }

    // ------------------------------------------------------------ mapping (also used by WidgetService)

    static ColumnMetadata toMetadata(DatasetColumn column) {
        return new ColumnMetadata(column.getColumnName(), column.getLabel(), DataType.valueOf(column.getDataType()),
                column.isGroupable(), column.isFilterable(), new ArrayList<>(parseAggregations(column.getAllowedAggregations())));
    }

    public static Set<Aggregation> parseAggregations(String csv) {
        Set<Aggregation> result = EnumSet.noneOf(Aggregation.class);
        if (csv != null) {
            Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(s -> result.add(Aggregation.valueOf(s)));
        }
        return result;
    }

    private static String toCsv(List<Aggregation> aggregations) {
        return aggregations.stream().distinct().sorted().map(Enum::name).collect(Collectors.joining(","));
    }
}
