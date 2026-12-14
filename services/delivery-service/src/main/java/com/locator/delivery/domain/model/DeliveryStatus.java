package com.locator.delivery.domain.model;

import java.util.EnumSet;
import java.util.Set;

public enum DeliveryStatus {
    CREATED,
    ASSIGNED,
    EN_ROUTE,
    ARRIVED_AT_ENTRANCE,
    COMPLETED,
    CANCELLED;

    public boolean canTransitionTo(DeliveryStatus target) {
        if (this == target) {
            return true;
        }
        return allowedTargets().contains(target);
    }

    private Set<DeliveryStatus> allowedTargets() {
        return switch (this) {
            case CREATED -> EnumSet.of(ASSIGNED, CANCELLED);
            case ASSIGNED -> EnumSet.of(EN_ROUTE, COMPLETED, CANCELLED);
            case EN_ROUTE -> EnumSet.of(ARRIVED_AT_ENTRANCE, COMPLETED, CANCELLED);
            case ARRIVED_AT_ENTRANCE -> EnumSet.of(COMPLETED, CANCELLED);
            case COMPLETED, CANCELLED -> EnumSet.noneOf(DeliveryStatus.class);
        };
    }
}
