package com.locator.handover.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "handover_recommendations")
public class HandoverRecommendationEntity {

    @Id
    private UUID id;

    @Column(name = "delivery_id")
    private UUID deliveryId;

    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "recommended_handover_point_id", nullable = false)
    private UUID recommendedHandoverPointId;

    @Column(name = "customer_preference_overridden", nullable = false)
    private boolean customerPreferenceOverridden;

    @Column(name = "override_reason", length = 500)
    private String overrideReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "candidates_json", nullable = false, columnDefinition = "jsonb")
    private String candidatesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "excluded_json", nullable = false, columnDefinition = "jsonb")
    private String excludedJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected HandoverRecommendationEntity() {
    }

    public HandoverRecommendationEntity(
            UUID id,
            UUID deliveryId,
            UUID destinationId,
            UUID recommendedHandoverPointId,
            boolean customerPreferenceOverridden,
            String overrideReason,
            String candidatesJson,
            String excludedJson
    ) {
        this.id = id;
        this.deliveryId = deliveryId;
        this.destinationId = destinationId;
        this.recommendedHandoverPointId = recommendedHandoverPointId;
        this.customerPreferenceOverridden = customerPreferenceOverridden;
        this.overrideReason = overrideReason;
        this.candidatesJson = candidatesJson;
        this.excludedJson = excludedJson;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getRecommendedHandoverPointId() { return recommendedHandoverPointId; }
    public boolean isCustomerPreferenceOverridden() { return customerPreferenceOverridden; }
    public String getOverrideReason() { return overrideReason; }
    public String getCandidatesJson() { return candidatesJson; }
    public String getExcludedJson() { return excludedJson; }
    public Instant getCreatedAt() { return createdAt; }
}
