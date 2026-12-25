package com.alexandracoder.littleneighbors.activity.dto;

import com.alexandracoder.littleneighbors.activity.entity.ActivityEntity;
import com.alexandracoder.littleneighbors.activity.entity.ActivitySyncRunEntity;
import org.springframework.stereotype.Component;

@Component
public class ActivityMapper {

    public ActivityResponseDTO toResponse(ActivityEntity a) {
        return new ActivityResponseDTO(
                a.getId(),
                a.getTitle(),
                a.getDescription(),
                a.getCategory(),
                a.getStartsAt(),
                a.getEndsAt(),
                a.getVenueName(),
                a.getAddress(),
                a.getNeighborhood() != null ? a.getNeighborhood().getId() : null,
                a.getNeighborhood() != null ? a.getNeighborhood().getName() : null,
                a.getCityName(),
                a.getMinAgeYears(),
                a.getMaxAgeYears(),
                a.getPriceInfo(),
                a.getSourceName(),
                a.getSourceUrl(),
                a.getStatus(),
                a.getUpdatedAt()
        );
    }

    public ActivitySyncRunDTO toRunResponse(ActivitySyncRunEntity r) {
        return new ActivitySyncRunDTO(
                r.getId(),
                r.getSourceName(),
                r.getTriggerType(),
                r.getStartedAt(),
                r.getFinishedAt(),
                r.getStatus(),
                r.getFetchedCount(),
                r.getCreatedCount(),
                r.getUpdatedCount(),
                r.getErrorMessage()
        );
    }
}
