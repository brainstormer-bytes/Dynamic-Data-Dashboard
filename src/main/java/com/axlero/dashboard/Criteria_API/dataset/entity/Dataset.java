package com.axlero.dashboard.Criteria_API.dataset.entity;

import com.axlero.dashboard.Criteria_API.audit.listener.AuditEntityListener;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;


@Entity
@Table(name = "datasets")
@EntityListeners(AuditEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
public class Dataset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    /** Stable key clients send as MetricQuery.datasetKey. Unique per workspace; name stays the display label. */
    @Column(name = "dataset_key", nullable = false, length = 100)
    private String datasetKey;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
