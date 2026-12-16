package com.locator.handover.repository;

import com.locator.handover.domain.entity.HandoverSelectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface HandoverSelectionRepository extends JpaRepository<HandoverSelectionEntity, UUID> {
    Optional<HandoverSelectionEntity> findTopByDeliveryIdOrderBySelectedAtDesc(UUID deliveryId);
}
