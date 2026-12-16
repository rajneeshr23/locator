package com.locator.handover.repository;

import com.locator.handover.domain.entity.HandoverRecommendationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface HandoverRecommendationRepository extends JpaRepository<HandoverRecommendationEntity, UUID> {
    Optional<HandoverRecommendationEntity> findTopByDeliveryIdOrderByCreatedAtDesc(UUID deliveryId);
}
