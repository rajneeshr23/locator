package com.locator.communication.repository;

import com.locator.communication.domain.entity.ConversationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<ConversationEntity, UUID> {
    Optional<ConversationEntity> findByDeliveryId(UUID deliveryId);
}
