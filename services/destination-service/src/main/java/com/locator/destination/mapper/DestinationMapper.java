package com.locator.destination.mapper;

import com.locator.common.domain.CoordinateDto;
import com.locator.destination.domain.entity.DestinationEntity;
import com.locator.destination.dto.response.DestinationResponse;
import org.springframework.stereotype.Component;

@Component
public class DestinationMapper {

    public DestinationResponse toResponse(DestinationEntity entity) {
        return new DestinationResponse(
                entity.getId(),
                entity.getCustomerId(),
                entity.getName(),
                entity.getAddress(),
                entity.getBuildingId(),
                entity.getBuildingName(),
                entity.getTower(),
                entity.getFloor(),
                entity.getFlatNumber(),
                entity.getLandmarkNotes(),
                new CoordinateDto(entity.getLatitude(), entity.getLongitude(), entity.getLocationAccuracy()),
                entity.getPreferredEntranceId(),
                entity.getPreferredHandoverPointId(),
                entity.getVerificationStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
