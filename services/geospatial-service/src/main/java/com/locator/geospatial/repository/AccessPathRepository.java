package com.locator.geospatial.repository;

import com.locator.geospatial.domain.entity.AccessPathEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AccessPathRepository extends JpaRepository<AccessPathEntity, UUID> {

    List<AccessPathEntity> findByBuildingIdOrderByCreatedAtAsc(UUID buildingId);
}
