package com.alexandracoder.littleneighbors.activity.repository;

import com.alexandracoder.littleneighbors.activity.entity.ActivitySyncRunEntity;
import com.alexandracoder.littleneighbors.enums.SyncRunStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ActivitySyncRunRepository extends JpaRepository<ActivitySyncRunEntity, Long> {

    Optional<ActivitySyncRunEntity> findFirstByStatusOrderByFinishedAtDesc(SyncRunStatus status);

    List<ActivitySyncRunEntity> findTop10ByOrderByStartedAtDesc();
}
