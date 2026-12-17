package com.locator.feedback.repository;

import com.locator.feedback.domain.entity.LocationReviewEligibilityEntity;
import com.locator.feedback.domain.model.ReviewEligibilityStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LocationReviewEligibilityRepository extends JpaRepository<LocationReviewEligibilityEntity, UUID> {
    List<LocationReviewEligibilityEntity> findByEligibilityStatus(ReviewEligibilityStatus eligibilityStatus);
}
