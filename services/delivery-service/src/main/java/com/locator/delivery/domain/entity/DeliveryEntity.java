package com.locator.delivery.domain.entity;

import com.locator.delivery.domain.model.DeliveryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "deliveries")
public class DeliveryEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "delivery_partner_id")
    private UUID deliveryPartnerId;

    @Column(name = "destination_id", nullable = false)
    private UUID destinationId;

    @Column(name = "selected_handover_point_id")
    private UUID selectedHandoverPointId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DeliveryStatus status;

    @Column(name = "status_notes", length = 300)
    private String statusNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected DeliveryEntity() {
    }

    public DeliveryEntity(
            UUID id,
            UUID customerId,
            UUID deliveryPartnerId,
            UUID destinationId,
            UUID selectedHandoverPointId,
            DeliveryStatus status
    ) {
        this.id = id;
        this.customerId = customerId;
        this.deliveryPartnerId = deliveryPartnerId;
        this.destinationId = destinationId;
        this.selectedHandoverPointId = selectedHandoverPointId;
        this.status = status;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getDeliveryPartnerId() { return deliveryPartnerId; }
    public void setDeliveryPartnerId(UUID deliveryPartnerId) { this.deliveryPartnerId = deliveryPartnerId; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getSelectedHandoverPointId() { return selectedHandoverPointId; }
    public void setSelectedHandoverPointId(UUID selectedHandoverPointId) { this.selectedHandoverPointId = selectedHandoverPointId; }
    public DeliveryStatus getStatus() { return status; }
    public void setStatus(DeliveryStatus status) { this.status = status; }
    public String getStatusNotes() { return statusNotes; }
    public void setStatusNotes(String statusNotes) { this.statusNotes = statusNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
