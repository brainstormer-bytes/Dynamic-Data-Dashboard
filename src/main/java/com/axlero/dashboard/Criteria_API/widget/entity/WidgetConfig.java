package com.axlero.dashboard.Criteria_API.widget.entity;

import com.axlero.dashboard.Criteria_API.audit.listener.AuditEntityListener;
import com.axlero.dashboard.Criteria_API.dashboard.entity.Dashboard;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.trash.model.SoftDeletable;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import jakarta.persistence.*;
import org.hibernate.annotations.SQLRestriction;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "widget_configs")
@SQLRestriction("is_deleted = false")
@EntityListeners(AuditEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
public class WidgetConfig implements SoftDeletable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // R8: DASHBOARDS 1 : M WIDGET_CONFIGS
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dashboard_id", nullable = false)
    private Dashboard dashboard;

    // kept for tenant isolation checks (note 3 in the ER diagram)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    // R9: DATASETS 1 : M WIDGET_CONFIGS
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dataset_id", nullable = false)
    private Dataset dataset;

    @Column(name = "widget_name", nullable = false)
    private String widgetName;

    @Column(name = "chart_type", nullable = false)
    private String chartType;

    @Column(name = "metric_column_key", nullable = false)
    private String metricColumnKey;

    @Column(nullable = false)
    private String aggregation;

    // null for KPI widgets (no grouping)
    @Column(name = "group_by_column_key")
    private String groupByColumnKey;

    /** DAY or MONTH (CHECK in V3); only meaningful when the group-by column is a DATE. */
    @Column(name = "date_bucket", length = 10)
    private String dateBucket;

    /** JSON array of MetricQuery filters ({field, operator, value}); null/empty = no filters. */
    @Column(name = "filters_json")
    private String filtersJson;

    // WidgetPosition (x, y, w, h) - all optional in v1
    @Column(name = "position_x")
    private Integer positionX;

    @Column(name = "position_y")
    private Integer positionY;

    @Column(name = "position_w")
    private Integer positionW;

    @Column(name = "position_h")
    private Integer positionH;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    // Soft delete, see Workspace.
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted = false;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Not a column: the deleted flag as loaded, so the audit listener can tell DELETE / RESTORE from UPDATE. */
    @Transient
    private boolean deletedWhenLoaded;

    @PostLoad
    @Override
    public void rememberDeletedState() {
        this.deletedWhenLoaded = this.deleted;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
