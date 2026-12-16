package com.locator.handover.repository;

import com.locator.handover.domain.entity.VisualCueSummaryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VisualCueSummaryRepository extends JpaRepository<VisualCueSummaryEntity, UUID> {
    List<VisualCueSummaryEntity> findByDestinationId(UUID destinationId);
    List<VisualCueSummaryEntity> findByEntranceId(UUID entranceId);
}
