package com.locator.delivery.repository;

import com.locator.delivery.domain.entity.DeliveryEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<DeliveryEntity, UUID> {

    Page<DeliveryEntity> findByCustomerId(UUID customerId, Pageable pageable);

    Page<DeliveryEntity> findByDeliveryPartnerId(UUID deliveryPartnerId, Pageable pageable);
}
