package com.locator.handover.domain.model;

public enum HandoverPointType {
    MAIN_GATE,
    PEDESTRIAN_ENTRANCE,
    TOWER_ENTRANCE,
    SECURITY_CABIN,
    DESIGNATED_PICKUP_ZONE,
    CUSTOMER_SELECTED_MEETING_POINT;

    public static HandoverPointType parseLenient(String raw) {
        if (raw == null || raw.isBlank()) {
            return SECURITY_CABIN;
        }
        return switch (raw.trim().toUpperCase()) {
            case "MAIN_GATE" -> MAIN_GATE;
            case "PEDESTRIAN_ENTRANCE", "PEDESTRIAN_GATE" -> PEDESTRIAN_ENTRANCE;
            case "TOWER_ENTRANCE" -> TOWER_ENTRANCE;
            case "SECURITY_CABIN" -> SECURITY_CABIN;
            case "DESIGNATED_PICKUP_ZONE", "PICKUP_ZONE", "DELIVERY_BAY", "DELIVERY_ENTRANCE" -> DESIGNATED_PICKUP_ZONE;
            case "CUSTOMER_SELECTED_MEETING_POINT", "CUSTOMER_PREFERRED" -> CUSTOMER_SELECTED_MEETING_POINT;
            default -> SECURITY_CABIN;
        };
    }
}
