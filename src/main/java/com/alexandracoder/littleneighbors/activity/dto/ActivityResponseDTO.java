package com.alexandracoder.littleneighbors.activity.dto;

import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import com.alexandracoder.littleneighbors.enums.ActivityStatus;

import java.time.LocalDateTime;

public record ActivityResponseDTO(
        Long id,
        String title,
        String description,
        ActivityCategory category,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        String venueName,
        String address,
        Long neighborhoodId,
        String neighborhoodName,
        String cityName,
        Integer minAgeYears,
        Integer maxAgeYears,
        String priceInfo,
        String sourceName,
        String sourceUrl,
        ActivityStatus status,
        // Cuándo se actualizó por última vez el dato (para mostrar "Actualizado el...").
        LocalDateTime updatedAt
) {}
