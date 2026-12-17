package com.locator.feedback.repository;

import com.locator.feedback.domain.entity.FeedbackAuditHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface FeedbackAuditHistoryRepository
        extends JpaRepository<FeedbackAuditHistoryEntity, UUID>, JpaSpecificationExecutor<FeedbackAuditHistoryEntity> {
}
