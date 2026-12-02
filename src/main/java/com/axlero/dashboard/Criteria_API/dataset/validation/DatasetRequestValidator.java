package com.axlero.dashboard.Criteria_API.dataset.validation;

import com.axlero.dashboard.Criteria_API.dataset.dto.ColumnMetadata;
import com.axlero.dashboard.Criteria_API.dataset.dto.DatasetCreateRequest;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse.FieldError;
import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import com.axlero.dashboard.Criteria_API.validation.PlainText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * POST /datasets checks (openapi 2.5.0). Nothing is saved while this returns errors.
 *
 * The injection defence is an ALLOWLIST: a column key is accepted only if it equals an attribute name that the JPA
 * metamodel reports for SalesRecord ({@code allowlist}: name -> DataType). The text the client sent is only compared
 * with the allowlist; what gets stored is the allowlist's own string (see {@link #canonicalKey}). Keys, data types,
 * aggregations are checked against fixed sets, names and labels are length-limited plain text, and the key has to match
 * ^[a-z][a-z0-9_]{2,99}$. Later stages read the stored names only to look attributes up on the entity, never to build SQL.
 */
public final class DatasetRequestValidator {

    public static final Pattern KEY_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{2,99}$");
    public static final int MAX_LABEL = 150;
    public static final int MAX_COLUMNS = 20;

    private DatasetRequestValidator() {
    }

    public static List<FieldError> validate(DatasetCreateRequest request, Map<String, DataType> allowlist) {
        List<FieldError> errors = new ArrayList<>();

        if (request.key() == null || !KEY_PATTERN.matcher(request.key()).matches()) {
            errors.add(new FieldError("key", "key must match ^[a-z][a-z0-9_]{2,99}$"));
        }
        if (!PlainText.isValid(request.label(), MAX_LABEL)) {
            errors.add(new FieldError("label", "label must be 1 to " + MAX_LABEL + " characters of plain text"));
        }

        List<ColumnMetadata> columns = request.columns();
        if (columns == null || columns.isEmpty() || columns.size() > MAX_COLUMNS) {
            errors.add(new FieldError("columns", "columns must contain 1 to " + MAX_COLUMNS + " entries"));
            return errors;
        }

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < columns.size(); i++) {
            ColumnMetadata column = columns.get(i);
            String at = "columns[" + i + "]";
            if (column == null) {
                errors.add(new FieldError(at, "column is required"));
                continue;
            }
            validateColumn(column, at, allowlist, seen, errors);
        }
        return errors;
    }

    private static void validateColumn(ColumnMetadata column, String at, Map<String, DataType> allowlist,
                                       Set<String> seen, List<FieldError> errors) {
        String key = canonicalKey(column.key(), allowlist);
        DataType backing = key == null ? null : allowlist.get(key);
        if (key == null) {
            // The rejected text is not echoed back.
            errors.add(new FieldError(at + ".key", "key is not an attribute of the backing entity. Allowed: "
                    + String.join(", ", new java.util.TreeSet<>(allowlist.keySet()))));
        } else if (!seen.add(key)) {
            errors.add(new FieldError(at + ".key", "key is listed more than once"));
        }

        if (!PlainText.isValid(column.label(), MAX_LABEL)) {
            errors.add(new FieldError(at + ".label", "label must be 1 to " + MAX_LABEL + " characters of plain text"));
        }

        DataType type = column.dataType();
        if (type == null) {
            errors.add(new FieldError(at + ".dataType", "dataType is required"));
        } else if (backing != null && type != backing) {
            errors.add(new FieldError(at + ".dataType", "dataType of " + key + " must be " + backing));
        }

        DataType effective = backing != null ? backing : type;
        if (column.groupable() == null) {
            errors.add(new FieldError(at + ".groupable", "groupable is required"));
        } else if (column.groupable() && effective != null && !effective.canBeGrouped()) {
            errors.add(new FieldError(at + ".groupable", effective + " columns cannot be grouped"));
        }
        if (column.filterable() == null) {
            errors.add(new FieldError(at + ".filterable", "filterable is required"));
        }

        List<Aggregation> aggregations = column.allowedAggregations();
        if (aggregations == null) {
            errors.add(new FieldError(at + ".allowedAggregations", "allowedAggregations is required"));
        } else {
            for (Aggregation aggregation : aggregations) {
                if (aggregation == null) {
                    errors.add(new FieldError(at + ".allowedAggregations", "aggregation must not be null"));
                } else if (effective != null && !effective.allowedAggregations().contains(aggregation)) {
                    errors.add(new FieldError(at + ".allowedAggregations",
                            aggregation + " is not allowed for a " + effective + " column"));
                }
            }
        }
    }

    /** The allowlist's own string that equals the client's text, or null. The client string itself is never stored. */
    public static String canonicalKey(String requested, Map<String, DataType> allowlist) {
        if (requested == null) {
            return null;
        }
        for (String allowed : allowlist.keySet()) {
            if (allowed.equals(requested)) {
                return allowed;
            }
        }
        return null;
    }
}
