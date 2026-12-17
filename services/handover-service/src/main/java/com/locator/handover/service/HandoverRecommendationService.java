package com.locator.handover.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.handover.cache.RedisRecommendationCache;
import com.locator.handover.clients.UpstreamHandoverContextClient;
import com.locator.handover.domain.entity.HandoverFeedbackSignalEntity;
import com.locator.handover.domain.entity.HandoverRecommendationEntity;
import com.locator.handover.domain.entity.HandoverSelectionEntity;
import com.locator.handover.domain.entity.VisualCueSummaryEntity;
import com.locator.handover.domain.event.HandoverPointRecommendedPayload;
import com.locator.handover.domain.event.HandoverPointSelectedPayload;
import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;
import com.locator.handover.dto.CandidatePointInput;
import com.locator.handover.dto.CoordinateDto;
import com.locator.handover.dto.request.HandoverRecommendationRequest;
import com.locator.handover.dto.request.SelectHandoverPointRequest;
import com.locator.handover.dto.response.ExcludedCandidateDto;
import com.locator.handover.dto.response.HandoverRecommendationResponse;
import com.locator.handover.dto.response.RankedHandoverCandidateDto;
import com.locator.handover.dto.response.SelectHandoverPointResponse;
import com.locator.handover.messaging.OutboxWriter;
import com.locator.handover.repository.HandoverFeedbackSignalRepository;
import com.locator.handover.repository.HandoverRecommendationRepository;
import com.locator.handover.repository.HandoverSelectionRepository;
import com.locator.handover.repository.VisualCueSummaryRepository;
import com.locator.handover.scoring.CandidateScoringContext;
import com.locator.handover.scoring.HandoverScoringEngine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class HandoverRecommendationService {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final TypeReference<List<RankedHandoverCandidateDto>> RANKED_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<ExcludedCandidateDto>> EXCLUDED_LIST_TYPE = new TypeReference<>() {};

    private final HandoverScoringEngine scoringEngine;
    private final UpstreamHandoverContextClient contextClient;
    private final HandoverFeedbackSignalRepository feedbackRepository;
    private final VisualCueSummaryRepository visualCueRepository;
    private final HandoverRecommendationRepository recommendationRepository;
    private final HandoverSelectionRepository selectionRepository;
    private final RedisRecommendationCache recommendationCache;
    private final OutboxWriter outboxWriter;
    private final ObjectMapper objectMapper;

    @Value("${locator.kafka.topics.handover-recommended:locator.handover.recommended.v1}")
    private String handoverRecommendedTopic;

    @Value("${locator.kafka.topics.handover-selected:locator.handover.selected.v1}")
    private String handoverSelectedTopic;

    public HandoverRecommendationService(
            HandoverScoringEngine scoringEngine,
            UpstreamHandoverContextClient contextClient,
            HandoverFeedbackSignalRepository feedbackRepository,
            VisualCueSummaryRepository visualCueRepository,
            HandoverRecommendationRepository recommendationRepository,
            HandoverSelectionRepository selectionRepository,
            RedisRecommendationCache recommendationCache,
            OutboxWriter outboxWriter,
            ObjectMapper objectMapper
    ) {
        this.scoringEngine = scoringEngine;
        this.contextClient = contextClient;
        this.feedbackRepository = feedbackRepository;
        this.visualCueRepository = visualCueRepository;
        this.recommendationRepository = recommendationRepository;
        this.selectionRepository = selectionRepository;
        this.recommendationCache = recommendationCache;
        this.outboxWriter = outboxWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public HandoverRecommendationResponse recommend(HandoverRecommendationRequest request, String bearerToken) {
        return recommend(null, request, bearerToken);
    }

    @Transactional
    public HandoverRecommendationResponse recommend(
            LocatorUserPrincipal principal,
            HandoverRecommendationRequest request,
            String bearerToken
    ) {
        Optional<UpstreamHandoverContextClient.DeliveryContext> deliveryOpt =
                contextClient.fetchDelivery(request.deliveryId(), bearerToken);
        deliveryOpt.ifPresent(ctx -> ensureDeliveryParticipant(principal, ctx));

        UUID effectiveDestinationId = request.destinationId() != null
                ? request.destinationId()
                : deliveryOpt.map(UpstreamHandoverContextClient.DeliveryContext::destinationId).orElse(null);

        Optional<UpstreamHandoverContextClient.DestinationContext> destOpt =
                contextClient.fetchDestination(effectiveDestinationId, bearerToken);

        UUID effectiveBuildingId = request.buildingId() != null
                ? request.buildingId()
                : destOpt.map(UpstreamHandoverContextClient.DestinationContext::buildingId).orElse(null);

        UUID customerPreferredId = firstNonNull(
                request.customerPreferredPointId(),
                deliveryOpt.map(UpstreamHandoverContextClient.DeliveryContext::selectedHandoverPointId).orElse(null),
                destOpt.map(UpstreamHandoverContextClient.DestinationContext::preferredHandoverPointId).orElse(null),
                deliveryOpt.map(UpstreamHandoverContextClient.DeliveryContext::selectedEntranceId).orElse(null),
                destOpt.map(UpstreamHandoverContextClient.DestinationContext::preferredEntranceId).orElse(null)
        );

        CoordinateDto referenceCoord = firstNonNullCoord(
                request.riderCoordinate(),
                request.destinationCoordinate(),
                destOpt.map(UpstreamHandoverContextClient.DestinationContext::coordinate).orElse(null)
        );

        Map<UUID, CandidatePointInput> merged = new LinkedHashMap<>();
        if (request.candidatePoints() != null) {
            for (CandidatePointInput input : request.candidatePoints()) {
                UUID id = input.handoverPointId() != null ? input.handoverPointId() : UUID.randomUUID();
                merged.put(id, new CandidatePointInput(
                        id,
                        input.name(),
                        input.pointType(),
                        input.coordinate(),
                        input.verificationStatus(),
                        input.accessible(),
                        input.restricted(),
                        input.closed(),
                        input.unsafe(),
                        input.restrictions(),
                        input.navigationInstructions()
                ));
            }
        }
        if (merged.isEmpty()) {
            for (CandidatePointInput fetched : contextClient.fetchCandidates(effectiveBuildingId, referenceCoord, bearerToken)) {
                merged.putIfAbsent(fetched.handoverPointId(), fetched);
            }
        }
        if (merged.isEmpty()) {
            throw LocatorException.notFound(
                    "HANDOVER_NO_CANDIDATES",
                    "No candidate handover points or entrances found for recommendation"
            );
        }

        List<VisualCueSummaryEntity> destCues = effectiveDestinationId != null
                ? visualCueRepository.findByDestinationId(effectiveDestinationId)
                : List.of();
        Double aggregateVisualConfidence = destCues.stream()
                .map(VisualCueSummaryEntity::getConfidence)
                .filter(c -> c != null)
                .max(Comparator.naturalOrder())
                .orElse(null);
        String aggregateVisualDesc = destCues.stream()
                .map(VisualCueSummaryEntity::getDescription)
                .filter(d -> d != null && !d.isBlank())
                .findFirst()
                .orElse(null);

        List<CandidateScoringContext> scoringContexts = new ArrayList<>(merged.size());
        for (CandidatePointInput input : merged.values()) {
            Optional<HandoverFeedbackSignalEntity> feedback = feedbackRepository.findById(input.handoverPointId());
            List<VisualCueSummaryEntity> entranceCues = visualCueRepository.findByEntranceId(input.handoverPointId());
            Double visualConf = entranceCues.stream()
                    .map(VisualCueSummaryEntity::getConfidence)
                    .filter(c -> c != null)
                    .max(Comparator.naturalOrder())
                    .orElse(aggregateVisualConfidence);
            String visualDesc = entranceCues.stream()
                    .map(VisualCueSummaryEntity::getDescription)
                    .filter(d -> d != null && !d.isBlank())
                    .findFirst()
                    .orElse(aggregateVisualDesc);

            Double distanceMeters = (referenceCoord != null && input.coordinate() != null)
                    ? Math.round(haversineMeters(
                            referenceCoord.latitude(),
                            referenceCoord.longitude(),
                            input.coordinate().latitude(),
                            input.coordinate().longitude()
                    ) * 10.0) / 10.0
                    : null;

            scoringContexts.add(new CandidateScoringContext(
                    input.handoverPointId(),
                    input.name() != null && !input.name().isBlank() ? input.name().trim() : "Handover Point",
                    input.pointType() != null ? input.pointType() : HandoverPointType.SECURITY_CABIN,
                    input.coordinate(),
                    input.verificationStatus() != null ? input.verificationStatus() : VerificationStatus.UNVERIFIED,
                    input.accessible(),
                    input.restricted(),
                    input.closed(),
                    input.unsafe(),
                    customerPreferredId != null && customerPreferredId.equals(input.handoverPointId()),
                    distanceMeters,
                    input.restrictions() != null ? input.restrictions() : List.of(),
                    input.navigationInstructions(),
                    visualConf,
                    visualDesc,
                    feedback.map(HandoverFeedbackSignalEntity::getSuccessfulHandoverCount).orElse(0),
                    feedback.map(HandoverFeedbackSignalEntity::getIncorrectReportCount).orElse(0)
            ));
        }

        HandoverScoringEngine.RankingResult ranked = scoringEngine.rankCandidates(scoringContexts);
        UUID recId = UUID.randomUUID();
        HandoverRecommendationEntity saved = recommendationRepository.save(new HandoverRecommendationEntity(
                recId,
                request.deliveryId(),
                effectiveDestinationId,
                ranked.recommendedHandoverPointId(),
                ranked.customerPreferenceOverridden(),
                ranked.overrideReason(),
                toJson(ranked.rankedCandidates()),
                toJson(ranked.excludedCandidates())
        ));

        HandoverRecommendationResponse response = new HandoverRecommendationResponse(
                saved.getId(),
                saved.getDeliveryId(),
                saved.getDestinationId(),
                saved.getRecommendedHandoverPointId(),
                saved.isCustomerPreferenceOverridden(),
                saved.getOverrideReason(),
                ranked.rankedCandidates(),
                ranked.excludedCandidates(),
                saved.getCreatedAt()
        );

        recommendationCache.cacheForDelivery(request.deliveryId(), response);

        UUID eventDestId = firstNonNull(effectiveDestinationId, request.deliveryId(), ranked.recommendedHandoverPointId());
        double topScore = ranked.rankedCandidates().getFirst().score();
        outboxWriter.enqueue(
                "HandoverRecommendation",
                saved.getId(),
                "HandoverPointRecommended",
                1,
                handoverRecommendedTopic,
                new HandoverPointRecommendedPayload(
                        eventDestId,
                        request.deliveryId(),
                        saved.getRecommendedHandoverPointId(),
                        topScore,
                        ranked.rankedCandidates().size(),
                        ranked.customerPreferenceOverridden(),
                        ranked.overrideReason(),
                        Instant.now()
                )
        );

        return response;
    }

    @Transactional
    public HandoverRecommendationResponse getRecommendationsForDelivery(
            UUID deliveryId,
            Double riderLatitude,
            Double riderLongitude,
            String bearerToken
    ) {
        return getRecommendationsForDelivery(null, deliveryId, riderLatitude, riderLongitude, bearerToken);
    }

    @Transactional
    public HandoverRecommendationResponse getRecommendationsForDelivery(
            LocatorUserPrincipal principal,
            UUID deliveryId,
            Double riderLatitude,
            Double riderLongitude,
            String bearerToken
    ) {
        if (riderLatitude != null && riderLongitude != null) {
            return recommend(principal, new HandoverRecommendationRequest(
                    deliveryId,
                    null,
                    null,
                    new CoordinateDto(riderLatitude, riderLongitude, null),
                    null,
                    null,
                    null
            ), bearerToken);
        }

        contextClient.fetchDelivery(deliveryId, bearerToken)
                .ifPresent(ctx -> ensureDeliveryParticipant(principal, ctx));

        Optional<HandoverRecommendationResponse> cached = recommendationCache.getForDelivery(deliveryId);
        if (cached.isPresent()) {
            return cached.get();
        }

        Optional<HandoverRecommendationEntity> latest = recommendationRepository.findTopByDeliveryIdOrderByCreatedAtDesc(deliveryId);
        if (latest.isPresent()) {
            HandoverRecommendationResponse resp = entityToResponse(latest.get());
            recommendationCache.cacheForDelivery(deliveryId, resp);
            return resp;
        }

        return recommend(principal, new HandoverRecommendationRequest(
                deliveryId, null, null, null, null, null, null
        ), bearerToken);
    }

    @Transactional
    public SelectHandoverPointResponse selectHandoverPoint(
            LocatorUserPrincipal principal,
            SelectHandoverPointRequest request,
            String bearerToken
    ) {
        Optional<UpstreamHandoverContextClient.DeliveryContext> deliveryOpt =
                contextClient.fetchDelivery(request.deliveryId(), bearerToken);
        deliveryOpt.ifPresent(ctx -> ensureDeliveryParticipant(principal, ctx));

        UUID destinationId = request.destinationId();
        if (destinationId == null) {
            destinationId = deliveryOpt
                    .map(UpstreamHandoverContextClient.DeliveryContext::destinationId)
                    .orElse(null);
        }

        Optional<HandoverRecommendationEntity> latestRec =
                recommendationRepository.findTopByDeliveryIdOrderByCreatedAtDesc(request.deliveryId());
        if (latestRec.isPresent()) {
            List<ExcludedCandidateDto> excluded = fromJson(latestRec.get().getExcludedJson(), EXCLUDED_LIST_TYPE, List.of());
            boolean isExcluded = excluded.stream()
                    .anyMatch(e -> request.handoverPointId().equals(e.handoverPointId()));
            if (isExcluded) {
                throw LocatorException.badRequest(
                        "HANDOVER_POINT_RESTRICTED",
                        "Selected handover point is restricted, closed, unsafe, or inaccessible"
                );
            }
        }

        Instant selectedAt = Instant.now();
        HandoverSelectionEntity saved = selectionRepository.save(new HandoverSelectionEntity(
                UUID.randomUUID(),
                request.deliveryId(),
                destinationId,
                request.handoverPointId(),
                principal.userId(),
                request.overrideCustomerPreference(),
                request.reason(),
                selectedAt
        ));

        recommendationCache.evictForDelivery(request.deliveryId());

        UUID eventDestId = destinationId != null ? destinationId : request.deliveryId();
        outboxWriter.enqueue(
                "HandoverSelection",
                saved.getId(),
                "HandoverPointSelected",
                1,
                handoverSelectedTopic,
                new HandoverPointSelectedPayload(
                        saved.getDeliveryId(),
                        eventDestId,
                        saved.getHandoverPointId(),
                        saved.getSelectedByUserId(),
                        saved.isOverrideCustomerPreference(),
                        saved.getSelectedAt()
                )
        );

        return new SelectHandoverPointResponse(
                saved.getId(),
                saved.getDeliveryId(),
                saved.getDestinationId(),
                saved.getHandoverPointId(),
                saved.isOverrideCustomerPreference(),
                saved.getReason(),
                saved.getSelectedAt()
        );
    }

    private HandoverRecommendationResponse entityToResponse(HandoverRecommendationEntity entity) {
        return new HandoverRecommendationResponse(
                entity.getId(),
                entity.getDeliveryId(),
                entity.getDestinationId(),
                entity.getRecommendedHandoverPointId(),
                entity.isCustomerPreferenceOverridden(),
                entity.getOverrideReason(),
                fromJson(entity.getCandidatesJson(), RANKED_LIST_TYPE, List.of()),
                fromJson(entity.getExcludedJson(), EXCLUDED_LIST_TYPE, List.of()),
                entity.getCreatedAt()
        );
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize handover recommendation JSON", ex);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> type, T fallback) {
        if (json == null || json.isBlank()) {
            return fallback;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            return fallback;
        }
    }

    private static void ensureDeliveryParticipant(
            LocatorUserPrincipal principal,
            UpstreamHandoverContextClient.DeliveryContext delivery
    ) {
        if (principal == null || principal.isAdmin()) {
            return;
        }
        if (delivery.customerId() == null && delivery.deliveryPartnerId() == null) {
            return;
        }
        boolean matchesCustomer = delivery.customerId() != null && delivery.customerId().equals(principal.userId());
        boolean matchesPartner = delivery.deliveryPartnerId() != null && delivery.deliveryPartnerId().equals(principal.userId());
        if (!matchesCustomer && !matchesPartner) {
            throw LocatorException.forbidden("FORBIDDEN_DELIVERY_ACCESS", "Caller is not a participant in delivery " + delivery.deliveryId());
        }
    }

    @SafeVarargs
    private <T> T firstNonNull(T... values) {
        for (T v : values) {
            if (v != null) return v;
        }
        return null;
    }

    private CoordinateDto firstNonNullCoord(CoordinateDto... coords) {
        for (CoordinateDto c : coords) {
            if (c != null) return c;
        }
        return null;
    }

    private double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        return EARTH_RADIUS_METERS * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
    }
}
