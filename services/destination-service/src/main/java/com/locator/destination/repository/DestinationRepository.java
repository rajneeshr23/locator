package com.locator.destination.repository;

import com.locator.destination.domain.entity.DestinationEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DestinationRepository extends JpaRepository<DestinationEntity, UUID> {

    Page<DestinationEntity> findByCustomerId(UUID customerId, Pageable pageable);
}
