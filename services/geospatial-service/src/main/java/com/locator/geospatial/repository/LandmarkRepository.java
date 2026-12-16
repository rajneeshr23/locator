package com.locator.geospatial.repository;

import com.locator.geospatial.domain.entity.LandmarkEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LandmarkRepository extends JpaRepository<LandmarkEntity, UUID> {

    List<LandmarkEntity> findByBuildingIdOrderByNameAsc(UUID buildingId);
}
