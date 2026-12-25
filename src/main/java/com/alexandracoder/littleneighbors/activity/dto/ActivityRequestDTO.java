package com.alexandracoder.littleneighbors.activity.dto;

import com.alexandracoder.littleneighbors.enums.ActivityCategory;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

public record ActivityRequestDTO(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 4000) String description,
        ActivityCategory category,
        @NotNull LocalDateTime startsAt,
        LocalDateTime endsAt,
        @Size(max = 255) String venueName,
        @Size(max = 255) String address,
        // Null = actividad de toda la ciudad.
        Long neighborhoodId,
        @Size(max = 100) String cityName,
        @Min(0) @Max(18) Integer minAgeYears,
        @Min(0) @Max(18) Integer maxAgeYears,
        @Size(max = 100) String priceInfo,
        @Size(max = 2048)
        @Pattern(
                regexp = "^$|^https?://[\\w.-]+(:\\d+)?(/[^\\s]*)?$",
                message = "sourceUrl must be blank or a valid http(s):// URL"
        )
        String sourceUrl
) {}
