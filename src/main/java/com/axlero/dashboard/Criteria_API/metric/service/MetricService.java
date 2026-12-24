package com.axlero.dashboard.Criteria_API.metric.service;

import com.axlero.dashboard.Criteria_API.metric.cache.CacheKeys;
import com.axlero.dashboard.Criteria_API.metric.cache.MetricCache;
import com.axlero.dashboard.Criteria_API.metric.cache.MetricResultCodec;
import com.axlero.dashboard.Criteria_API.dataset.service.DatasetService;
import com.axlero.dashboard.Criteria_API.dataset.service.SalesRecordColumns;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse.FieldError;
import com.axlero.dashboard.Criteria_API.metric.dto.FilterDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricPoint;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricResult;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.dataset.entity.DatasetColumn;
import com.axlero.dashboard.Criteria_API.dataset.entity.SalesRecord;
import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import com.axlero.dashboard.Criteria_API.metric.enums.DateBucket;
import com.axlero.dashboard.Criteria_API.metric.enums.FilterOperator;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetColumnRepository;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetRepository;
import com.axlero.dashboard.Criteria_API.dataset.validation.ColumnRule;
import com.axlero.dashboard.Criteria_API.datetime.DateTimeFormat;
import com.axlero.dashboard.Criteria_API.metric.query.FiltersJson;
import com.axlero.dashboard.Criteria_API.metric.validation.WidgetQueryValidator;
import jakarta.persistence.EntityManager;
import jakarta.persistence.QueryTimeoutException;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Selection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The query engine: one saved or ad-hoc MetricQuery in, chart-ready points out. Built with the Criteria API on SalesRecord.
 *
 * Safety rules, in the order they are applied:
 * 1. The dataset is looked up inside the workspace; every field name (metric, group-by, filters) must be a column of that
 *    dataset (DATASET_COLUMNS) AND an attribute that the JPA metamodel reports for SalesRecord. The Criteria API is only ever
 *    given the allowlist's own attribute strings; no request text becomes a path, a function name or part of a query string.
 * 2. Operators, aggregations, group-by and date buckets must fit the column's data type (WidgetQueryValidator); limits on
 *    the number of filters and IN values come from configuration. Over a limit: 400 VALIDATION_FAILED.
 * 3. Every filter value is bound as a parameter, converted to the attribute's type first (BigDecimal, LocalDate, String).
 *    Filters are AND-combined; the dataset id is always part of the WHERE clause.
 * 4. The statement has a timeout (app.query.timeout-seconds); a timeout is reported as a generic 500 INTERNAL_ERROR.
 * 5. The result has at most app.query.max-points groups (400 above), so a grouped query cannot return an unbounded list.
 * DATE filters compare the DATE PART: the value is parsed as a LocalDateTime and its date is compared with sale_date.
 * A KPI (no group-by) with no matching rows is one point: label "total", value 0.
 */
@Service
public class MetricService {

    private static final String KPI_LABEL = "total";
    private static final String NULL_LABEL = "(none)";

    private final EntityManager entityManager;
    private final DatasetRepository datasetRepository;
    private final DatasetColumnRepository columnRepository;
    private final SalesRecordColumns salesRecordColumns;
    private final MetricCache cache;
    private final int maxFilters;
    private final int maxInValues;
    private final int maxPoints;
    private final int timeoutSeconds;

    public MetricService(EntityManager entityManager, DatasetRepository datasetRepository,
                         DatasetColumnRepository columnRepository, SalesRecordColumns salesRecordColumns, MetricCache cache,
                         @Value("${app.query.max-filters:20}") int maxFilters,
                         @Value("${app.query.max-in-values:500}") int maxInValues,
                         @Value("${app.query.max-points:1000}") int maxPoints,
                         @Value("${app.query.timeout-seconds:8}") int timeoutSeconds) {
        this.entityManager = entityManager;
        this.datasetRepository = datasetRepository;
        this.columnRepository = columnRepository;
        this.salesRecordColumns = salesRecordColumns;
        this.cache = cache;
        this.maxFilters = maxFilters;
        this.maxInValues = maxInValues;
        this.maxPoints = maxPoints;
        this.timeoutSeconds = timeoutSeconds;
    }

    /** The caller has already been authorised for the workspace (WorkspaceAccessService). Cached for 10 minutes. */
    @Transactional(readOnly = true)
    public MetricResult query(Long workspaceId, MetricQueryDto request) {
        Prepared prepared = prepare(workspaceId, request);
        String key = CacheKeys.metricKey(workspaceId, prepared.dataset().getDatasetKey(), prepared.canonical());

        Optional<MetricResultCodec.Cached> hit = cache.get(key).flatMap(MetricResultCodec::decode);
        if (hit.isPresent()) {
            return result(prepared, hit.get().points(), Instant.ofEpochMilli(hit.get().generatedAtMillis()), true);
        }
        Instant now = Instant.now();
        List<MetricPoint> points = execute(prepared, maxPoints, "too many groups (limit " + maxPoints
                + "). Add filters or use a coarser date bucket");
        cache.put(key, MetricResultCodec.encode(now.toEpochMilli(), points));
        return result(prepared, points, now, false);
    }

    /** For export: not cached (files can be large), with its own row limit; over the limit is a 400 that asks for filters. */
    @Transactional(readOnly = true)
    public MetricResult queryForExport(Long workspaceId, MetricQueryDto request, int maxRows) {
        Prepared prepared = prepare(workspaceId, request);
        List<MetricPoint> points = execute(prepared, maxRows, "The result has more than " + maxRows
                + " rows. Apply filters to narrow it down before exporting");
        return result(prepared, points, Instant.now(), false);
    }

    // ------------------------------------------------------------ preparation (allowlist, validation, canonical names)

    private record Prepared(Dataset dataset, MetricQueryDto query, String metric, DataType metricType, String groupBy,
                            DataType groupType, DateBucket bucket, List<FilterDto> filters, Map<String, DataType> types,
                            String canonical) {
    }

    private Prepared prepare(Long workspaceId, MetricQueryDto request) {
        Dataset dataset = datasetRepository.findByWorkspaceIdAndDatasetKey(workspaceId, request.datasetKey())
                .orElseThrow(() -> ApiException.invalidField("datasetKey", "datasetKey is not a dataset of this workspace"));

        Map<String, DatasetColumn> columns = new LinkedHashMap<>();
        Map<String, ColumnRule> rules = new LinkedHashMap<>();
        for (DatasetColumn column : columnRepository.findByDatasetId(dataset.getId())) {
            columns.put(column.getColumnName(), column);
            rules.put(column.getColumnName(), new ColumnRule(DataType.valueOf(column.getDataType()), column.isGroupable(),
                    column.isFilterable(), DatasetService.parseAggregations(column.getAllowedAggregations())));
        }

        List<FieldError> errors = WidgetQueryValidator.validate(request, rules, maxFilters, maxInValues);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }

        Map<String, DataType> types = new LinkedHashMap<>();
        String metric = attribute(columns.get(request.metricField()).getColumnName(), "metricField", types, rules);
        boolean grouped = request.groupByField() != null && !request.groupByField().isBlank();
        String groupBy = grouped ? attribute(columns.get(request.groupByField()).getColumnName(), "groupByField", types, rules) : null;
        List<FilterDto> filters = new ArrayList<>();
        if (request.filters() != null) {
            for (int i = 0; i < request.filters().size(); i++) {
                FilterDto filter = request.filters().get(i);
                String field = attribute(columns.get(filter.field()).getColumnName(), "filters[" + i + "].field", types, rules);
                filters.add(new FilterDto(field, filter.operator(), filter.value()));
            }
        }

        String canonical = String.join("|", dataset.getDatasetKey(), metric, request.aggregation().name(),
                groupBy == null ? "" : groupBy, request.dateBucket() == null ? "" : request.dateBucket().name(),
                FiltersJson.write(filters));
        return new Prepared(dataset, request, metric, types.get(metric), groupBy, groupBy == null ? null : types.get(groupBy),
                request.dateBucket(), filters, types, canonical);
    }

    /** Dataset column name -> the metamodel's own attribute string (second allowlist), plus its data type. */
    private String attribute(String columnName, String field, Map<String, DataType> types, Map<String, ColumnRule> rules) {
        String attribute = salesRecordColumns.canonicalName(columnName);
        if (attribute == null) {
            throw ApiException.invalidField("query." + field, "column is not available for querying");
        }
        DataType type = rules.get(columnName).dataType();
        if (type == DataType.DATE && salesRecordColumns.javaTypeOf(attribute) != LocalDate.class) {
            throw ApiException.invalidField("query." + field, "column type is not supported for querying");
        }
        types.put(attribute, type);
        return attribute;
    }

    // ------------------------------------------------------------ execution (Criteria API, bound parameters)

    private List<MetricPoint> execute(Prepared p, int limit, String tooManyMessage) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> cq = cb.createTupleQuery();
        Root<SalesRecord> root = cq.from(SalesRecord.class);

        List<Predicate> where = new ArrayList<>();
        where.add(cb.equal(root.get("dataset").get("id"), p.dataset().getId()));   // always scoped to the dataset
        for (FilterDto filter : p.filters()) {
            where.add(filterPredicate(cb, root, filter, p.types().get(filter.field())));
        }
        cq.where(where.toArray(new Predicate[0]));

        List<Expression<?>> groups = p.groupBy() == null ? List.of() : groupExpressions(cb, root, p);
        List<Selection<?>> selection = new ArrayList<>(groups);
        selection.add(metricExpression(cb, root, p));
        cq.multiselect(selection);
        if (!groups.isEmpty()) {
            cq.groupBy(groups);
            cq.orderBy(groups.stream().map(cb::asc).toList());
        }

        TypedQuery<Tuple> typed = entityManager.createQuery(cq);
        typed.setMaxResults(limit + 1);
        typed.setHint("jakarta.persistence.query.timeout", timeoutSeconds * 1000);
        List<Tuple> rows;
        try {
            rows = typed.getResultList();
        } catch (QueryTimeoutException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "The query took too long. Narrow it with filters or a smaller date range");
        }

        if (rows.size() > limit) {
            throw ApiException.badRequest(tooManyMessage);
        }
        return toPoints(rows, p, groups.size());
    }

    private Expression<?> metricExpression(CriteriaBuilder cb, Root<SalesRecord> root, Prepared p) {
        if (p.query().aggregation() == Aggregation.COUNT) {
            return cb.count(root.get(p.metric()));
        }
        Expression<BigDecimal> number = numeric(root, p.metric());
        return switch (p.query().aggregation()) {
            case SUM -> cb.sum(number);
            case AVG -> cb.avg(number);
            case MIN -> cb.least(number);
            case MAX -> cb.greatest(number);
            case COUNT -> throw new IllegalStateException("handled above");
        };
    }

    private List<Expression<?>> groupExpressions(CriteriaBuilder cb, Root<SalesRecord> root, Prepared p) {
        Path<Object> path = root.get(p.groupBy());
        if (p.groupType() == DataType.DATE && p.bucket() == DateBucket.MONTH) {
            // year and month as two grouping keys; the label is built from them as YYYY-MM
            return List.of(cb.function("year", Integer.class, path), cb.function("month", Integer.class, path));
        }
        return List.of(path);   // STRING, or DATE per day
    }

    /** BigDecimal attributes are used as they are; other numeric attributes (Integer) are cast. */
    private Expression<BigDecimal> numeric(Root<SalesRecord> root, String attribute) {
        if (salesRecordColumns.javaTypeOf(attribute) == BigDecimal.class) {
            return root.get(attribute);
        }
        return root.get(attribute).as(BigDecimal.class);
    }

    private Predicate filterPredicate(CriteriaBuilder cb, Root<SalesRecord> root, FilterDto filter, DataType type) {
        String attribute = filter.field();   // already the allowlist's own string (see prepare)
        FilterOperator op = filter.operator();
        switch (type) {
            case NUMBER -> {
                Expression<BigDecimal> e = numeric(root, attribute);
                return op == FilterOperator.IN
                        ? e.in(list(filter.value()).stream().map(MetricService::toBigDecimal).toList())
                        : compare(cb, e, op, toBigDecimal(filter.value()));
            }
            case STRING -> {
                Expression<String> e = root.get(attribute);
                return op == FilterOperator.IN
                        ? e.in(list(filter.value()).stream().map(String::valueOf).toList())
                        : compare(cb, e, op, String.valueOf(filter.value()));
            }
            case DATE -> {
                Expression<LocalDate> e = root.get(attribute);
                return op == FilterOperator.IN
                        ? e.in(list(filter.value()).stream().map(MetricService::toDate).toList())
                        : compare(cb, e, op, toDate(filter.value()));
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private static <Y extends Comparable<? super Y>> Predicate compare(CriteriaBuilder cb, Expression<Y> e, FilterOperator op, Y value) {
        return switch (op) {
            case EQ -> cb.equal(e, value);
            case NEQ -> cb.notEqual(e, value);
            case GT -> cb.greaterThan(e, value);
            case GTE -> cb.greaterThanOrEqualTo(e, value);
            case LT -> cb.lessThan(e, value);
            case LTE -> cb.lessThanOrEqualTo(e, value);
            case IN -> throw new IllegalStateException("IN is handled by the caller");
        };
    }

    private static List<?> list(Object value) {
        return (List<?>) value;   // WidgetQueryValidator guaranteed an array for IN
    }

    private static BigDecimal toBigDecimal(Object value) {
        return new BigDecimal(value.toString());   // validated: a number or a numeric string
    }

    /** "Compared on the date part": 2026-02-10T23:59:59 means the day 2026-02-10. */
    private static LocalDate toDate(Object value) {
        return LocalDateTime.parse((String) value).toLocalDate();
    }

    // ------------------------------------------------------------ result mapping

    private List<MetricPoint> toPoints(List<Tuple> rows, Prepared p, int groupCount) {
        if (groupCount == 0) {
            // KPI: an aggregate over zero rows is NULL (COUNT: 0); the contract wants one point with value 0
            Object value = rows.isEmpty() ? null : rows.get(0).get(0);
            return List.of(new MetricPoint(KPI_LABEL, number(value)));
        }
        List<MetricPoint> points = new ArrayList<>();
        for (Tuple row : rows) {
            String label = groupCount == 2
                    ? String.format("%04d-%02d", ((Number) row.get(0)).intValue(), ((Number) row.get(1)).intValue())
                    : label(row.get(0));
            points.add(new MetricPoint(label, number(row.get(groupCount))));
        }
        return points;
    }

    private static String label(Object raw) {
        return raw == null ? NULL_LABEL : raw.toString();   // LocalDate prints as 2026-02-10
    }

    private static BigDecimal number(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal number = value instanceof BigDecimal b ? b : new BigDecimal(value.toString());
        if (value instanceof Double || value instanceof Float) {
            number = number.setScale(6, RoundingMode.HALF_UP);   // averages: no 17-digit tails
        }
        BigDecimal stripped = number.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    private MetricResult result(Prepared p, List<MetricPoint> points, Instant generatedAt, boolean cached) {
        return new MetricResult(p.dataset().getDatasetKey(), p.metric(), p.query().aggregation(), p.groupBy(),
                points, cached, DateTimeFormat.of(generatedAt));
    }
}
