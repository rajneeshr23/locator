package com.locator.handover.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "handover_selections")
public class HandoverSelectionEntity {

    @Id
    private UUID id;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "handover_point_id", nullable = false)
    private UUID handoverPointId;

    @Column(name = "selected_by_user_id", nullable = false)
    private UUID selectedByUserId;

    @Column(name = "override_customer_preference", nullable = false)
    private boolean overrideCustomerPreference;

    @Column(length = 300)
    private String reason;

    @Column(name = "selected_at", nullable = false)
    private Instant selectedAt;

    protected HandoverSelectionEntity() {
    }

    public HandoverSelectionEntity(
            UUID id,
            UUID deliveryId,
            UUID destinationId,
            UUID handoverPointId,
            UUID selectedByUserId,
            boolean overrideCustomerPreference,
            String reason,
            Instant selectedAt
    ) {
        this.id = id;
        this.deliveryId = deliveryId;
        this.destinationId = destinationId;
        this.handoverPointId = handoverPointId;
        this.selectedByUserId = selectedByUserId;
        this.overrideCustomerPreference = overrideCustomerPreference;
        this.reason = reason;
        this.selectedAt = selectedAt;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.selectedAt == null) {
            this.selectedAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getHandoverPointId() { return handoverPointId; }
    public UUID getSelectedByUserId() { return selectedByUserId; }
    public boolean isOverrideCustomerPreference() { return overrideCustomerPreference; }
    public String getReason() { return reason; }
    public Instant getSelectedAt() { return selectedAt; }
}
