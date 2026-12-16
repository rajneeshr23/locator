package com.locator.geospatial.repository;

import com.locator.geospatial.domain.entity.EntranceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EntranceRepository extends JpaRepository<EntranceEntity, UUID> {

    List<EntranceEntity> findByBuildingIdOrderByNameAsc(UUID buildingId);

    @Query(value = """
            SELECT e.id AS id,
                   e.building_id AS buildingId,
                   e.name AS name,
                   e.entrance_type AS entranceType,
                   ST_Y(e.location) AS latitude,
                   ST_X(e.location) AS longitude,
                   CAST(e.accessibility_metadata AS TEXT) AS accessibilityMetadataJson,
                   CAST(e.access_restrictions AS TEXT) AS accessRestrictionsJson,
                   e.verification_status AS verificationStatus,
                   e.confidence_score AS confidenceScore,
                   e.last_verified_at AS lastVerifiedAt,
                   ST_Distance(
                       e.location::geography,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
                   ) AS distanceMeters
            FROM entrances e
            WHERE ST_DWithin(
                e.location::geography,
                ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
                :radiusMeters
            )
            ORDER BY distanceMeters ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<NearbyEntranceProjection> findNearbyEntrances(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusMeters") double radiusMeters,
            @Param("limit") int limit
    );

    interface NearbyEntranceProjection {
        UUID getId();
        UUID getBuildingId();
        String getName();
        String getEntranceType();
        Double getLatitude();
        Double getLongitude();
        String getAccessibilityMetadataJson();
        String getAccessRestrictionsJson();
        String getVerificationStatus();
        Double getConfidenceScore();
        Instant getLastVerifiedAt();
        Double getDistanceMeters();
    }
}
