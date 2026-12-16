package com.locator.geospatial.mapper;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.entity.AccessPathEntity;
import com.locator.geospatial.domain.entity.BuildingEntity;
import com.locator.geospatial.domain.entity.EntranceEntity;
import com.locator.geospatial.domain.entity.HandoverPointEntity;
import com.locator.geospatial.domain.entity.LandmarkEntity;
import com.locator.geospatial.domain.entity.LocationVerificationEntity;
import com.locator.geospatial.domain.model.EntranceType;
import com.locator.geospatial.domain.model.HandoverPointType;
import com.locator.geospatial.dto.response.AccessPathResponse;
import com.locator.geospatial.dto.response.BuildingResponse;
import com.locator.geospatial.dto.response.EntranceResponse;
import com.locator.geospatial.dto.response.HandoverPointResponse;
import com.locator.geospatial.dto.response.LandmarkResponse;
import com.locator.geospatial.dto.response.LocationVerificationResponse;
import com.locator.geospatial.repository.EntranceRepository;
import com.locator.geospatial.repository.HandoverPointRepository;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class GeospatialMapper {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final GeometryConverter geometryConverter;
    private final ObjectMapper objectMapper;

    public GeospatialMapper(GeometryConverter geometryConverter, ObjectMapper objectMapper) {
        this.geometryConverter = geometryConverter;
        this.objectMapper = objectMapper;
    }

    public BuildingResponse toBuildingResponse(BuildingEntity entity) {
        return new BuildingResponse(
                entity.getId(),
                entity.getName(),
                entity.getAddress(),
                entity.getCategory(),
                geometryConverter.toCoordinateDto(entity.getCentroid()),
                entity.getVerificationStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public EntranceResponse toEntranceResponse(EntranceEntity entity, Double distanceMeters) {
        return new EntranceResponse(
                entity.getId(),
                entity.getBuildingId(),
                entity.getName(),
                entity.getEntranceType(),
                geometryConverter.toCoordinateDto(entity.getLocation()),
                entity.getAccessibilityMetadata(),
                entity.getAccessRestrictions(),
                entity.getVerificationStatus(),
                entity.getConfidenceScore(),
                distanceMeters,
                entity.getLastVerifiedAt()
        );
    }

    public EntranceResponse toEntranceResponse(EntranceRepository.NearbyEntranceProjection row) {
        return new EntranceResponse(
                row.getId(),
                row.getBuildingId(),
                row.getName(),
                EntranceType.valueOf(row.getEntranceType()),
                new CoordinateDto(row.getLatitude(), row.getLongitude(), null),
                parseJsonMap(row.getAccessibilityMetadataJson()),
                parseJsonMap(row.getAccessRestrictionsJson()),
                VerificationStatus.valueOf(row.getVerificationStatus()),
                row.getConfidenceScore(),
                roundMeters(row.getDistanceMeters()),
                row.getLastVerifiedAt()
        );
    }

    public HandoverPointResponse toHandoverPointResponse(HandoverPointEntity entity, Double distanceMeters) {
        return new HandoverPointResponse(
                entity.getId(),
                entity.getBuildingId(),
                entity.getName(),
                entity.getPointType(),
                geometryConverter.toCoordinateDto(entity.getLocation()),
                entity.getAccessibilityMetadata(),
                entity.getNavigationInstructions(),
                entity.getVerificationStatus(),
                entity.getConfidenceScore(),
                distanceMeters,
                entity.getLastVerifiedAt()
        );
    }

    public HandoverPointResponse toHandoverPointResponse(HandoverPointRepository.NearbyHandoverProjection row) {
        return new HandoverPointResponse(
                row.getId(),
                row.getBuildingId(),
                row.getName(),
                HandoverPointType.valueOf(row.getPointType()),
                new CoordinateDto(row.getLatitude(), row.getLongitude(), null),
                parseJsonMap(row.getAccessibilityMetadataJson()),
                row.getNavigationInstructions(),
                VerificationStatus.valueOf(row.getVerificationStatus()),
                row.getConfidenceScore(),
                roundMeters(row.getDistanceMeters()),
                row.getLastVerifiedAt()
        );
    }

    public LandmarkResponse toLandmarkResponse(LandmarkEntity entity) {
        return new LandmarkResponse(
                entity.getId(),
                entity.getBuildingId(),
                entity.getName(),
                entity.getLandmarkType(),
                entity.getDescription(),
                geometryConverter.toCoordinateDto(entity.getLocation()),
                entity.getVerificationStatus()
        );
    }

    public AccessPathResponse toAccessPathResponse(AccessPathEntity entity) {
        return new AccessPathResponse(
                entity.getId(),
                entity.getBuildingId(),
                entity.getSourceNodeId(),
                entity.getDestinationNodeId(),
                geometryConverter.toCoordinateList(entity.getPathGeometry()),
                entity.getPathType(),
                entity.getAccessibilityMetadata(),
                entity.getVerificationStatus()
        );
    }

    public LocationVerificationResponse toVerificationResponse(LocationVerificationEntity entity) {
        return new LocationVerificationResponse(
                entity.getId(),
                entity.getEntityType(),
                entity.getEntityId(),
                entity.getPreviousStatus(),
                entity.getNewStatus(),
                entity.getVerifiedBy(),
                entity.getReason(),
                entity.getCreatedAt()
        );
    }

    private Map<String, Object> parseJsonMap(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(rawJson, MAP_TYPE);
        } catch (Exception ex) {
            return null;
        }
    }

    private static Double roundMeters(Double meters) {
        if (meters == null) {
            return null;
        }
        return Math.round(meters * 100.0) / 100.0;
    }
}
