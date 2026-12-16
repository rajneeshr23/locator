package com.locator.geospatial.repository;

import com.locator.geospatial.domain.entity.LocationVerificationEntity;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LocationVerificationRepository extends JpaRepository<LocationVerificationEntity, UUID> {

    List<LocationVerificationEntity> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(
            GeospatialEntityType entityType, UUID entityId);
}
