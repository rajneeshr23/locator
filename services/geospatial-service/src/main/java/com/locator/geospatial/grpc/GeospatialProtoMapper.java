package com.locator.geospatial.grpc;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.dto.response.BuildingResponse;
import com.locator.geospatial.dto.response.EntranceResponse;
import com.locator.geospatial.dto.response.HandoverPointResponse;
import com.locator.proto.common.v1.Coordinate;
import com.locator.proto.geospatial.v1.BuildingDto;
import com.locator.proto.geospatial.v1.EntranceDto;
import com.locator.proto.geospatial.v1.HandoverPointDto;
import org.springframework.stereotype.Component;

@Component
public class GeospatialProtoMapper {

    public BuildingDto toProto(BuildingResponse b) {
        return BuildingDto.newBuilder()
                .setId(b.id().toString())
                .setName(b.name())
                .setAddress(b.address())
                .setCategory(b.category().name())
                .setCentroid(Coordinate.newBuilder()
                        .setLatitude(b.centroid().latitude())
                        .setLongitude(b.centroid().longitude())
                        .build())
                .setVerificationStatus(mapStatus(b.verificationStatus()))
                .build();
    }

    public EntranceDto toProto(EntranceResponse e) {
        EntranceDto.Builder builder = EntranceDto.newBuilder()
                .setId(e.id().toString())
                .setBuildingId(e.buildingId().toString())
                .setName(e.name())
                .setEntranceType(e.entranceType().name())
                .setCoordinate(Coordinate.newBuilder()
                        .setLatitude(e.coordinate().latitude())
                        .setLongitude(e.coordinate().longitude())
                        .build())
                .setVerificationStatus(mapStatus(e.verificationStatus()))
                .setConfidenceScore(e.confidenceScore())
                .setRestricted(e.accessRestrictions() != null && !e.accessRestrictions().isEmpty());
        if (e.distanceMeters() != null) {
            builder.setDistanceMeters(e.distanceMeters());
        }
        return builder.build();
    }

    public HandoverPointDto toProto(HandoverPointResponse h) {
        boolean accessible = isHandoverAccessible(h.accessibilityMetadata());
        HandoverPointDto.Builder builder = HandoverPointDto.newBuilder()
                .setId(h.id().toString())
                .setBuildingId(h.buildingId().toString())
                .setName(h.name())
                .setPointType(h.pointType().name())
                .setCoordinate(Coordinate.newBuilder()
                        .setLatitude(h.coordinate().latitude())
                        .setLongitude(h.coordinate().longitude())
                        .build())
                .setVerificationStatus(mapStatus(h.verificationStatus()))
                .setConfidenceScore(h.confidenceScore())
                .setAccessible(accessible)
                .setNavigationInstructions(h.navigationInstructions() == null ? "" : h.navigationInstructions());
        if (h.distanceMeters() != null) {
            builder.setDistanceMeters(h.distanceMeters());
        }
        return builder.build();
    }

    private static boolean isHandoverAccessible(java.util.Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return true;
        }
        if (Boolean.FALSE.equals(metadata.get("accessible"))) {
            return false;
        }
        return !Boolean.TRUE.equals(metadata.get("restricted"))
                && !Boolean.TRUE.equals(metadata.get("closed"))
                && !Boolean.TRUE.equals(metadata.get("unsafe"));
    }

    private static com.locator.proto.common.v1.VerificationStatus mapStatus(VerificationStatus status) {
        return switch (status) {
            case UNVERIFIED -> com.locator.proto.common.v1.VerificationStatus.VERIFICATION_STATUS_UNVERIFIED;
            case PENDING_REVIEW -> com.locator.proto.common.v1.VerificationStatus.VERIFICATION_STATUS_PENDING_REVIEW;
            case VERIFIED -> com.locator.proto.common.v1.VerificationStatus.VERIFICATION_STATUS_VERIFIED;
            case REJECTED -> com.locator.proto.common.v1.VerificationStatus.VERIFICATION_STATUS_REJECTED;
            case STALE -> com.locator.proto.common.v1.VerificationStatus.VERIFICATION_STATUS_STALE;
        };
    }
}
