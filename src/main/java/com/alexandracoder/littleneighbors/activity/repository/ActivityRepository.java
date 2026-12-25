package com.alexandracoder.littleneighbors.activity.repository;

import com.alexandracoder.littleneighbors.activity.entity.ActivityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ActivityRepository
        extends JpaRepository<ActivityEntity, Long>, JpaSpecificationExecutor<ActivityEntity> {

    Optional<ActivityEntity> findBySourceNameAndExternalId(String sourceName, String externalId);
}
