package com.locator.geospatial.repository;

import com.locator.geospatial.domain.entity.BuildingEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BuildingRepository extends JpaRepository<BuildingEntity, UUID> {

    Page<BuildingEntity> findByNameContainingIgnoreCaseOrAddressContainingIgnoreCase(
            String name, String address, Pageable pageable);

    @Query(value = """
            SELECT
              CASE WHEN b.boundary IS NOT NULL
                   THEN ST_Covers(b.boundary, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326))
                   ELSE FALSE
              END AS insideBoundary,
              ST_Distance(
                COALESCE(b.boundary::geography, b.centroid::geography),
                ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
              ) AS distanceMeters
            FROM buildings b
            WHERE b.id = :buildingId
            """, nativeQuery = true)
    Optional<GeofenceProjection> evaluateGeofence(
            @Param("buildingId") UUID buildingId,
            @Param("latitude") double latitude,
            @Param("longitude") double longitude
    );

    interface GeofenceProjection {
        Boolean getInsideBoundary();
        Double getDistanceMeters();
    }
}
