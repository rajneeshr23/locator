package com.locator.delivery.mapper;

import com.locator.delivery.domain.entity.DeliveryEntity;
import com.locator.delivery.dto.response.DeliveryResponse;
import org.springframework.stereotype.Component;

@Component
public class DeliveryMapper {

    public DeliveryResponse toResponse(DeliveryEntity entity) {
        return new DeliveryResponse(
                entity.getId(),
                entity.getCustomerId(),
                entity.getDeliveryPartnerId(),
                entity.getDestinationId(),
                entity.getSelectedHandoverPointId(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getCompletedAt()
        );
    }
}
