package com.locator.communication.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
public class ConversationEntity {

    @Id
    private UUID id;

    @Column(name = "delivery_id", nullable = false, unique = true)
    private UUID deliveryId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "delivery_partner_id", nullable = false)
    private UUID deliveryPartnerId;

    @Column(name = "customer_language", nullable = false)
    private String customerLanguage = "en";

    @Column(name = "partner_language", nullable = false)
    private String partnerLanguage = "en";

    @Column(nullable = false)
    private String status = "ACTIVE";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ConversationEntity() {
    }

    public ConversationEntity(
            UUID id,
            UUID deliveryId,
            UUID customerId,
            UUID deliveryPartnerId,
            String customerLanguage,
            String partnerLanguage,
            Instant now
    ) {
        this.id = id;
        this.deliveryId = deliveryId;
        this.customerId = customerId;
        this.deliveryPartnerId = deliveryPartnerId;
        this.customerLanguage = customerLanguage;
        this.partnerLanguage = partnerLanguage;
        this.status = "ACTIVE";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getCustomerId() { return customerId; }
    public UUID getDeliveryPartnerId() { return deliveryPartnerId; }
    public String getCustomerLanguage() { return customerLanguage; }
    public String getPartnerLanguage() { return partnerLanguage; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void touch(Instant now) {
        this.updatedAt = now;
    }
}
