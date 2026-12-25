package com.alexandracoder.littleneighbors.activity.dto;

import java.util.List;

public record ActivitySyncStatusDTO(
        // Hay algún feed configurado (variable ACTIVITIES_ICAL_FEEDS).
        boolean configured,
        // Hay una sincronización en marcha ahora mismo.
        boolean running,
        List<ActivitySyncRunDTO> runs
) {}
