package com.alexandracoder.littleneighbors.activity.entity;

import com.alexandracoder.littleneighbors.enums.SyncRunStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Una ejecución de la sincronización de actividades (para ver en el admin). */
@Entity
@Table(name = "activity_sync_runs")
@Getter
@Setter
@NoArgsConstructor
public class ActivitySyncRunEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_name", nullable = false, length = 60)
    private String sourceName;

    // SCHEDULED (automática) o MANUAL (botón del admin).
    @Column(name = "trigger_type", nullable = false, length = 20)
    private String triggerType;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SyncRunStatus status;

    @Column(name = "fetched_count", nullable = false)
    private int fetchedCount;

    @Column(name = "created_count", nullable = false)
    private int createdCount;

    @Column(name = "updated_count", nullable = false)
    private int updatedCount;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;
}
