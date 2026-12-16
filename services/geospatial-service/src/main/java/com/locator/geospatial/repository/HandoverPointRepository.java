package com.locator.geospatial.repository;

import com.locator.geospatial.domain.entity.HandoverPointEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface HandoverPointRepository extends JpaRepository<HandoverPointEntity, UUID> {

    List<HandoverPointEntity> findByBuildingIdOrderByNameAsc(UUID buildingId);

    @Query(value = """
            SELECT h.id AS id,
                   h.building_id AS buildingId,
                   h.name AS name,
                   h.point_type AS pointType,
                   ST_Y(h.location) AS latitude,
                   ST_X(h.location) AS longitude,
                   CAST(h.accessibility_metadata AS TEXT) AS accessibilityMetadataJson,
                   h.navigation_instructions AS navigationInstructions,
                   h.verification_status AS verificationStatus,
                   h.confidence_score AS confidenceScore,
                   h.last_verified_at AS lastVerifiedAt,
                   ST_Distance(
                       h.location::geography,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
                   ) AS distanceMeters
            FROM handover_points h
            WHERE ST_DWithin(
                h.location::geography,
                ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
                :radiusMeters
            )
            ORDER BY distanceMeters ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<NearbyHandoverProjection> findNearbyHandoverPoints(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusMeters") double radiusMeters,
            @Param("limit") int limit
    );

    interface NearbyHandoverProjection {
        UUID getId();
        UUID getBuildingId();
        String getName();
        String getPointType();
        Double getLatitude();
        Double getLongitude();
        String getAccessibilityMetadataJson();
        String getNavigationInstructions();
        String getVerificationStatus();
        Double getConfidenceScore();
        Instant getLastVerifiedAt();
        Double getDistanceMeters();
    }
}
