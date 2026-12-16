package com.locator.location.repository;

import com.locator.location.domain.entity.LocationSampleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LocationSampleRepository extends JpaRepository<LocationSampleEntity, UUID> {

    List<LocationSampleEntity> findTop50ByDeliveryIdOrderByRecordedAtDesc(UUID deliveryId);

    List<LocationSampleEntity> findTop50ByPartnerIdOrderByRecordedAtDesc(UUID partnerId);
}
