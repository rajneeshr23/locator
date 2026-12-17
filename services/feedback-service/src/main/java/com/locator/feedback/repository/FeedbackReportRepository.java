package com.locator.feedback.repository;

import com.locator.feedback.domain.entity.FeedbackReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface FeedbackReportRepository
        extends JpaRepository<FeedbackReportEntity, UUID>, JpaSpecificationExecutor<FeedbackReportEntity> {
    List<FeedbackReportEntity> findByTargetIdOrderByCreatedAtDesc(UUID targetId);
}
