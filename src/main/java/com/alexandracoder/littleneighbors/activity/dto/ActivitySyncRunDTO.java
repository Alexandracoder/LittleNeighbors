package com.alexandracoder.littleneighbors.activity.dto;

import com.alexandracoder.littleneighbors.enums.SyncRunStatus;

import java.time.LocalDateTime;

public record ActivitySyncRunDTO(
        Long id,
        String sourceName,
        String triggerType,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        SyncRunStatus status,
        int fetchedCount,
        int createdCount,
        int updatedCount,
        String errorMessage
) {}
