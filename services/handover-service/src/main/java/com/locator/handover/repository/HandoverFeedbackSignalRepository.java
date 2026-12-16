package com.locator.handover.repository;

import com.locator.handover.domain.entity.HandoverFeedbackSignalEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface HandoverFeedbackSignalRepository extends JpaRepository<HandoverFeedbackSignalEntity, UUID> {
}
