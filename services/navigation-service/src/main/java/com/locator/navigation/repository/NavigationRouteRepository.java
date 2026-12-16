package com.locator.navigation.repository;

import com.locator.navigation.domain.entity.NavigationRouteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface NavigationRouteRepository extends JpaRepository<NavigationRouteEntity, UUID> {

    Optional<NavigationRouteEntity> findTopByDeliveryIdAndActiveTrueOrderByCreatedAtDesc(UUID deliveryId);

    @Modifying
    @Query("update NavigationRouteEntity r set r.active = false where r.deliveryId = :deliveryId and r.active = true")
    void deactivateActiveRoutesForDelivery(@Param("deliveryId") UUID deliveryId);
}
