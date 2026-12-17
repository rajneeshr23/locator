package com.locator.location.repository;

import com.locator.location.domain.entity.LocationSampleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface LocationSampleRepository extends JpaRepository<LocationSampleEntity, UUID> {

    List<LocationSampleEntity> findTop50ByDeliveryIdOrderByRecordedAtDesc(UUID deliveryId);

    List<LocationSampleEntity> findTop50ByPartnerIdOrderByRecordedAtDesc(UUID partnerId);

    @Modifying
    @Query(
            value = "DELETE FROM location_samples WHERE id IN ("
                    + "SELECT id FROM location_samples WHERE recorded_at < :cutoff ORDER BY recorded_at ASC LIMIT :batchSize)",
            nativeQuery = true
    )
    int deleteExpiredBatch(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
