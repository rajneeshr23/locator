package com.locator.feedback.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.CorrelationIdHolder;
import com.locator.common.web.PageResponse;
import com.locator.feedback.client.GeospatialSyncClient;
import com.locator.feedback.config.FeedbackProperties;
import com.locator.feedback.domain.entity.FeedbackAuditHistoryEntity;
import com.locator.feedback.domain.entity.FeedbackReportEntity;
import com.locator.feedback.domain.entity.LocationReviewEligibilityEntity;
import com.locator.feedback.domain.model.FeedbackReviewStatus;
import com.locator.feedback.domain.model.ReportCategory;
import com.locator.feedback.domain.model.ReviewEligibilityStatus;
import com.locator.feedback.dto.AdminReviewDecisionRequest;
import com.locator.feedback.dto.FeedbackAuditEntryResponse;
import com.locator.feedback.dto.FeedbackReportResponse;
import com.locator.feedback.dto.LocationCorrectionProposalDto;
import com.locator.feedback.dto.LocationFeedbackSummaryResponse;
import com.locator.feedback.dto.SubmitFeedbackReportRequest;
import com.locator.feedback.messaging.OutboxWriter;
import com.locator.feedback.repository.FeedbackAuditHistoryRepository;
import com.locator.feedback.repository.FeedbackReportRepository;
import com.locator.feedback.repository.LocationReviewEligibilityRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FeedbackService {

    private final FeedbackReportRepository reportRepository;
    private final LocationReviewEligibilityRepository eligibilityRepository;
    private final FeedbackAuditHistoryRepository auditHistoryRepository;
    private final GeospatialSyncClient geospatialSyncClient;
    private final OutboxWriter outboxWriter;
    private final FeedbackProperties properties;
    private final ObjectMapper objectMapper;

    @Value("${locator.kafka.topics.incorrect-entrance-reported:locator.feedback.incorrect-entrance.v1}")
    private String incorrectEntranceTopic;

    @Value("${locator.kafka.topics.review-eligibility-flagged:locator.feedback.review-eligibility-flagged.v1}")
    private String reviewEligibilityFlaggedTopic;

    @Value("${locator.kafka.topics.location-correction-approved:locator.feedback.location-correction-approved.v1}")
    private String locationCorrectionApprovedTopic;

    public FeedbackService(
            FeedbackReportRepository reportRepository,
            LocationReviewEligibilityRepository eligibilityRepository,
            FeedbackAuditHistoryRepository auditHistoryRepository,
            GeospatialSyncClient geospatialSyncClient,
            OutboxWriter outboxWriter,
            FeedbackProperties properties,
            ObjectMapper objectMapper
    ) {
        this.reportRepository = reportRepository;
        this.eligibilityRepository = eligibilityRepository;
        this.auditHistoryRepository = auditHistoryRepository;
        this.geospatialSyncClient = geospatialSyncClient;
        this.outboxWriter = outboxWriter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public FeedbackReportResponse submitReport(
            SubmitFeedbackReportRequest request,
            LocatorUserPrincipal principal
    ) {
        String rawCategory = request.reportCategory() != null && !request.reportCategory().isBlank()
                ? request.reportCategory()
                : request.reportType();
        ReportCategory category = ReportCategory.parse(rawCategory);

        ResolvedTarget target = resolveTarget(request);
        Instant now = Instant.now();

        // Anti-spam & trust rule: single report is NEVER auto-verified on submission
        FeedbackReviewStatus initialStatus = request.needsMoreInfoDraft()
                ? FeedbackReviewStatus.NEEDS_MORE_INFORMATION
                : FeedbackReviewStatus.PENDING_REVIEW;

        LocationCorrectionProposalDto proposal = request.correctionProposal();
        FeedbackReportEntity savedReport = reportRepository.save(new FeedbackReportEntity(
                UUID.randomUUID(),
                principal.userId(),
                principal.role() == null || principal.role().isBlank() ? "CUSTOMER" : principal.role(),
                target.targetId(),
                target.targetEntityType(),
                request.deliveryId(),
                request.destinationId(),
                request.buildingId(),
                request.entranceId(),
                request.handoverPointId(),
                category,
                request.description().trim(),
                initialStatus,
                proposal == null ? null : proposal.currentLatitude(),
                proposal == null ? null : proposal.currentLongitude(),
                proposal == null ? null : proposal.currentEntranceId(),
                proposal == null ? null : proposal.currentHandoverPointId(),
                proposal == null ? null : proposal.currentAccessNotes(),
                proposal == null ? null : proposal.proposedLatitude(),
                proposal == null ? null : proposal.proposedLongitude(),
                proposal == null ? null : proposal.proposedEntranceId(),
                proposal == null ? null : proposal.proposedHandoverPointId(),
                proposal == null ? null : proposal.proposedAccessNotes(),
                proposal == null ? null : proposal.supportingMediaId(),
                now
        ));

        LocationReviewEligibilityEntity eligibility = updateEligibilityCounters(
                target.targetId(),
                target.targetEntityType(),
                principal.userId(),
                now
        );

        Map<String, Object> submittedFields = new LinkedHashMap<>();
        submittedFields.put("reportCategory", category.name());
        submittedFields.put("targetEntityType", target.targetEntityType());
        submittedFields.put("distinctReporterCount", eligibility.getDistinctReporterCount());
        submittedFields.put("eligibilityStatus", eligibility.getEligibilityStatus().name());
        if (proposal != null) {
            submittedFields.put("hasCorrectionProposal", true);
        }

        recordAuditEntry(
                savedReport.getId(),
                savedReport.getTargetId(),
                principal,
                null,
                initialStatus.name(),
                submittedFields,
                "Feedback report submitted",
                now
        );

        Map<String, Object> eventPayload = new LinkedHashMap<>();
        eventPayload.put("reportId", savedReport.getId());
        eventPayload.put("reporterId", savedReport.getReporterId());
        eventPayload.put("deliveryId", savedReport.getDeliveryId());
        eventPayload.put("buildingId", savedReport.getBuildingId());
        eventPayload.put("entranceId", savedReport.getEntranceId());
        eventPayload.put("reportType", category.name());
        eventPayload.put("status", "PENDING_REVIEW");
        eventPayload.put("reportedAt", now.toString());

        outboxWriter.enqueue(
                "FeedbackReport",
                savedReport.getId(),
                "IncorrectEntranceReported",
                1,
                incorrectEntranceTopic,
                eventPayload
        );

        return toReportResponse(savedReport, eligibility);
    }

    @Transactional(readOnly = true)
    public FeedbackReportResponse getReport(UUID reportId, LocatorUserPrincipal principal) {
        FeedbackReportEntity report = reportRepository.findById(reportId)
                .orElseThrow(() -> LocatorException.notFound("REPORT_NOT_FOUND", "Feedback report not found: " + reportId));
        if (!principal.isAdmin() && !principal.userId().equals(report.getReporterId())) {
            throw LocatorException.forbidden("FORBIDDEN_REPORT_ACCESS", "Cannot view another user's feedback report");
        }
        LocationReviewEligibilityEntity eligibility = eligibilityRepository.findById(report.getTargetId()).orElse(null);
        return toReportResponse(report, eligibility);
    }

    @Transactional(readOnly = true)
    public LocationFeedbackSummaryResponse getLocationSummary(UUID targetId) {
        return getLocationSummary(targetId, null);
    }

    @Transactional(readOnly = true)
    public LocationFeedbackSummaryResponse getLocationSummary(UUID targetId, LocatorUserPrincipal principal) {
        LocationReviewEligibilityEntity eligibility = eligibilityRepository.findById(targetId)
                .orElseThrow(() -> LocatorException.notFound(
                        "LOCATION_FEEDBACK_NOT_FOUND",
                        "No feedback recorded for target " + targetId));
        List<FeedbackReportEntity> reports = reportRepository.findByTargetIdOrderByCreatedAtDesc(targetId);
        boolean includeReporterId = principal != null && principal.isAdmin();
        return new LocationFeedbackSummaryResponse(
                eligibility.getTargetId(),
                eligibility.getTargetEntityType(),
                eligibility.getDistinctReporterCount(),
                eligibility.getTotalReportCount(),
                eligibility.getEligibilityStatus(),
                eligibility.getWindowStartAt(),
                eligibility.getLastReportedAt(),
                eligibility.getFlaggedAt(),
                reports.stream()
                        .map(r -> toReportResponse(r, eligibility))
                        .map(resp -> includeReporterId ? resp : redactReporter(resp))
                        .toList()
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<FeedbackReportResponse> listAdminQueue(
            FeedbackReviewStatus status,
            ReportCategory category,
            boolean eligibleOnly,
            int page,
            int size
    ) {
        Set<UUID> eligibleTargetIds = null;
        if (eligibleOnly) {
            eligibleTargetIds = eligibilityRepository
                    .findByEligibilityStatus(ReviewEligibilityStatus.ELIGIBLE_FOR_REVIEW)
                    .stream()
                    .map(LocationReviewEligibilityEntity::getTargetId)
                    .collect(java.util.stream.Collectors.toSet());
            if (eligibleTargetIds.isEmpty()) {
                return PageResponse.of(List.of(), Math.max(0, page), Math.min(Math.max(1, size), 100), 0);
            }
        }

        final Set<UUID> targetFilter = eligibleTargetIds;
        Specification<FeedbackReportEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("reviewStatus"), status));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("reportCategory"), category));
            }
            if (targetFilter != null) {
                predicates.add(root.get("targetId").in(targetFilter));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<FeedbackReportEntity> results = reportRepository.findAll(
                spec,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        Map<UUID, LocationReviewEligibilityEntity> eligibilityCache = new HashMap<>();
        results.getContent().forEach(r -> eligibilityCache.computeIfAbsent(
                r.getTargetId(),
                id -> eligibilityRepository.findById(id).orElse(null)));

        return PageResponse.of(
                results.getContent().stream()
                        .map(r -> toReportResponse(r, eligibilityCache.get(r.getTargetId())))
                        .toList(),
                results.getNumber(),
                results.getSize(),
                results.getTotalElements()
        );
    }

    @Transactional
    public FeedbackReportResponse reviewReport(
            UUID reportId,
            AdminReviewDecisionRequest request,
            LocatorUserPrincipal adminPrincipal,
            String rawBearerToken
    ) {
        FeedbackReportEntity report = reportRepository.findById(reportId)
                .orElseThrow(() -> LocatorException.notFound("REPORT_NOT_FOUND", "Feedback report not found: " + reportId));

        Instant now = Instant.now();
        String previousStatus = report.getReviewStatus().name();
        String trimmedReason = request.reviewReason().trim();

        Map<String, Object> changedFields = new LinkedHashMap<>();
        if (request.overrideLatitude() != null || request.overrideLongitude() != null
                || request.overrideEntranceId() != null || request.overrideHandoverPointId() != null
                || request.overrideAccessNotes() != null) {
            report.overrideProposalValues(
                    request.overrideLatitude(),
                    request.overrideLongitude(),
                    request.overrideEntranceId(),
                    request.overrideHandoverPointId(),
                    request.overrideAccessNotes()
            );
            changedFields.put("adminProposalOverride", true);
        }

        boolean applyProposal = request.decision() == FeedbackReviewStatus.VERIFIED
                && (request.applyCorrectionProposal() || hasProposalDetails(report));

        String syncStatus = "NOT_APPLICABLE";
        if (request.decision() == FeedbackReviewStatus.VERIFIED && applyProposal) {
            String correlationId = CorrelationIdHolder.getOrGenerate();
            syncStatus = (report.getProposedLatitude() != null || report.getProposedLongitude() != null || report.getProposedAccessNotes() != null)
                    ? geospatialSyncClient.syncVerifiedLocation(
                            report.getTargetEntityType(),
                            report.getTargetId(),
                            report.getProposedLatitude(),
                            report.getProposedLongitude(),
                            report.getProposedAccessNotes(),
                            trimmedReason,
                            correlationId,
                            rawBearerToken
                    )
                    : geospatialSyncClient.syncVerifiedLocation(
                            report.getTargetEntityType(),
                            report.getTargetId(),
                            trimmedReason,
                            correlationId,
                            rawBearerToken
                    );

            changedFields.put("proposalApplied", true);
            changedFields.put("geospatialSyncStatus", syncStatus);
            if (report.getProposedLatitude() != null) {
                changedFields.put("proposedLatitude", report.getProposedLatitude());
                changedFields.put("proposedLongitude", report.getProposedLongitude());
            }
            if (report.getProposedEntranceId() != null) {
                changedFields.put("proposedEntranceId", report.getProposedEntranceId());
            }
            if (report.getProposedHandoverPointId() != null) {
                changedFields.put("proposedHandoverPointId", report.getProposedHandoverPointId());
            }

            Map<String, Object> approvedEvent = new LinkedHashMap<>();
            approvedEvent.put("reportId", report.getId());
            approvedEvent.put("targetId", report.getTargetId());
            approvedEvent.put("targetEntityType", report.getTargetEntityType());
            approvedEvent.put("approvedBy", adminPrincipal.userId());
            approvedEvent.put("reason", trimmedReason);
            approvedEvent.put("proposedLatitude", report.getProposedLatitude());
            approvedEvent.put("proposedLongitude", report.getProposedLongitude());
            approvedEvent.put("proposedEntranceId", report.getProposedEntranceId());
            approvedEvent.put("proposedHandoverPointId", report.getProposedHandoverPointId());
            approvedEvent.put("proposedAccessNotes", report.getProposedAccessNotes());
            approvedEvent.put("approvedAt", now.toString());

            outboxWriter.enqueue(
                    "FeedbackReport",
                    report.getId(),
                    "LocationCorrectionApproved",
                    1,
                    locationCorrectionApprovedTopic,
                    approvedEvent
            );
        }

        report.applyReviewDecision(
                request.decision(),
                trimmedReason,
                adminPrincipal.userId(),
                applyProposal,
                syncStatus,
                now
        );
        FeedbackReportEntity saved = reportRepository.save(report);

        LocationReviewEligibilityEntity eligibility = eligibilityRepository.findById(report.getTargetId()).orElse(null);
        if (eligibility != null && (request.decision() == FeedbackReviewStatus.VERIFIED
                || request.decision() == FeedbackReviewStatus.REJECTED)) {
            eligibility.updateCounts(
                    eligibility.getDistinctReporterCount(),
                    eligibility.getTotalReportCount(),
                    eligibility.getDistinctReportersJson(),
                    ReviewEligibilityStatus.RESOLVED,
                    eligibility.getWindowStartAt(),
                    eligibility.getLastReportedAt(),
                    eligibility.getFlaggedAt(),
                    now
            );
            eligibility = eligibilityRepository.save(eligibility);
        }

        changedFields.put("reviewReason", trimmedReason);
        recordAuditEntry(
                saved.getId(),
                saved.getTargetId(),
                adminPrincipal,
                previousStatus,
                saved.getReviewStatus().name(),
                changedFields,
                trimmedReason,
                now
        );

        return toReportResponse(saved, eligibility);
    }

    @Transactional(readOnly = true)
    public PageResponse<FeedbackAuditEntryResponse> listAuditHistory(
            UUID reportId,
            UUID targetId,
            int page,
            int size
    ) {
        Specification<FeedbackAuditHistoryEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (reportId != null) {
                predicates.add(cb.equal(root.get("reportId"), reportId));
            }
            if (targetId != null) {
                predicates.add(cb.equal(root.get("targetId"), targetId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<FeedbackAuditHistoryEntity> results = auditHistoryRepository.findAll(
                spec,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        return PageResponse.of(
                results.getContent().stream().map(e -> new FeedbackAuditEntryResponse(
                        e.getId(),
                        e.getReportId(),
                        e.getTargetId(),
                        e.getActorId(),
                        e.getActorRole(),
                        e.getPreviousStatus(),
                        e.getNewStatus(),
                        e.getChangedFieldsJson(),
                        e.getReason(),
                        e.getCorrelationId(),
                        e.getCreatedAt()
                )).toList(),
                results.getNumber(),
                results.getSize(),
                results.getTotalElements()
        );
    }

    private LocationReviewEligibilityEntity updateEligibilityCounters(
            UUID targetId,
            String targetEntityType,
            UUID reporterId,
            Instant now
    ) {
        int threshold = Math.max(1, properties.reviewEligibilityThreshold());
        long windowHours = Math.max(1L, properties.reviewWindowHours());

        LocationReviewEligibilityEntity entity = eligibilityRepository.findById(targetId)
                .orElseGet(() -> new LocationReviewEligibilityEntity(targetId, targetEntityType, now));

        boolean windowExpired = entity.getWindowStartAt() != null
                && entity.getWindowStartAt().plus(windowHours, ChronoUnit.HOURS).isBefore(now);

        Set<String> distinctReporters = windowExpired
                ? new LinkedHashSet<>()
                : readReportersJson(entity.getDistinctReportersJson());
        int totalCount = windowExpired ? 0 : entity.getTotalReportCount();
        Instant windowStart = windowExpired ? now : entity.getWindowStartAt();

        distinctReporters.add(reporterId.toString());
        totalCount += 1;
        int distinctCount = distinctReporters.size();

        boolean newlyFlagged = distinctCount >= threshold
                && entity.getEligibilityStatus() != ReviewEligibilityStatus.ELIGIBLE_FOR_REVIEW;
        ReviewEligibilityStatus newEligibility = distinctCount >= threshold
                ? ReviewEligibilityStatus.ELIGIBLE_FOR_REVIEW
                : ReviewEligibilityStatus.UNDER_THRESHOLD;
        Instant flaggedAt = newlyFlagged ? now : entity.getFlaggedAt();

        entity.updateCounts(
                distinctCount,
                totalCount,
                writeJson(distinctReporters),
                newEligibility,
                windowStart,
                now,
                flaggedAt,
                now
        );
        LocationReviewEligibilityEntity saved = eligibilityRepository.save(entity);

        if (newlyFlagged) {
            outboxWriter.enqueue(
                    "LocationReviewEligibility",
                    targetId,
                    "LocationReviewEligibilityFlagged",
                    1,
                    reviewEligibilityFlaggedTopic,
                    Map.of(
                            "targetId", targetId,
                            "targetEntityType", targetEntityType,
                            "distinctReporterCount", distinctCount,
                            "totalReportCount", totalCount,
                            "flaggedAt", now.toString()
                    )
            );
        }

        return saved;
    }

    private void recordAuditEntry(
            UUID reportId,
            UUID targetId,
            LocatorUserPrincipal actor,
            String previousStatus,
            String newStatus,
            Map<String, Object> changedFields,
            String reason,
            Instant now
    ) {
        auditHistoryRepository.save(new FeedbackAuditHistoryEntity(
                UUID.randomUUID(),
                reportId,
                targetId,
                actor.userId(),
                actor.role() == null || actor.role().isBlank() ? "CUSTOMER" : actor.role(),
                previousStatus,
                newStatus,
                writeJson(changedFields),
                reason,
                CorrelationIdHolder.getOrGenerate(),
                now
        ));
    }

    private static ResolvedTarget resolveTarget(SubmitFeedbackReportRequest request) {
        if (request.targetLocationId() != null) {
            String type = request.targetEntityType() != null && !request.targetEntityType().isBlank()
                    ? request.targetEntityType().trim().toUpperCase()
                    : "ENTRANCE";
            return new ResolvedTarget(request.targetLocationId(), type);
        }
        if (request.entranceId() != null) {
            return new ResolvedTarget(request.entranceId(), "ENTRANCE");
        }
        if (request.handoverPointId() != null) {
            return new ResolvedTarget(request.handoverPointId(), "HANDOVER_POINT");
        }
        if (request.buildingId() != null) {
            return new ResolvedTarget(request.buildingId(), "BUILDING");
        }
        if (request.destinationId() != null) {
            return new ResolvedTarget(request.destinationId(), "DESTINATION");
        }
        if (request.deliveryId() != null) {
            return new ResolvedTarget(request.deliveryId(), "DELIVERY");
        }
        throw LocatorException.badRequest(
                "MISSING_TARGET_LOCATION",
                "Provide targetLocationId, entranceId, handoverPointId, buildingId, destinationId, or deliveryId");
    }

    private static boolean hasProposalDetails(FeedbackReportEntity r) {
        return r.getProposedLatitude() != null
                || r.getProposedLongitude() != null
                || r.getProposedEntranceId() != null
                || r.getProposedHandoverPointId() != null
                || (r.getProposedAccessNotes() != null && !r.getProposedAccessNotes().isBlank());
    }

    private FeedbackReportResponse toReportResponse(FeedbackReportEntity r, LocationReviewEligibilityEntity eligibility) {
        LocationCorrectionProposalDto proposal = (r.getCurrentLatitude() != null || r.getProposedLatitude() != null
                || r.getCurrentEntranceId() != null || r.getProposedEntranceId() != null
                || r.getCurrentHandoverPointId() != null || r.getProposedHandoverPointId() != null
                || r.getCurrentAccessNotes() != null || r.getProposedAccessNotes() != null
                || r.getSupportingMediaId() != null)
                ? new LocationCorrectionProposalDto(
                        r.getCurrentLatitude(),
                        r.getCurrentLongitude(),
                        r.getCurrentEntranceId(),
                        r.getCurrentHandoverPointId(),
                        r.getCurrentAccessNotes(),
                        r.getProposedLatitude(),
                        r.getProposedLongitude(),
                        r.getProposedEntranceId(),
                        r.getProposedHandoverPointId(),
                        r.getProposedAccessNotes(),
                        r.getSupportingMediaId())
                : null;

        return new FeedbackReportResponse(
                r.getId(),
                r.getReporterId(),
                r.getReporterRole(),
                r.getTargetId(),
                r.getTargetEntityType(),
                r.getDeliveryId(),
                r.getDestinationId(),
                r.getBuildingId(),
                r.getEntranceId(),
                r.getHandoverPointId(),
                r.getReportCategory(),
                r.getDescription(),
                r.getReviewStatus(),
                r.getReviewReason(),
                r.getReviewedBy(),
                r.getReviewedAt(),
                proposal,
                r.isProposalApplied(),
                r.getGeospatialSyncStatus(),
                eligibility == null ? ReviewEligibilityStatus.UNDER_THRESHOLD : eligibility.getEligibilityStatus(),
                eligibility == null ? 1 : eligibility.getDistinctReporterCount(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private static FeedbackReportResponse redactReporter(FeedbackReportResponse resp) {
        return new FeedbackReportResponse(
                resp.id(), null, resp.reporterRole(), resp.targetId(), resp.targetEntityType(),
                resp.deliveryId(), resp.destinationId(), resp.buildingId(), resp.entranceId(),
                resp.handoverPointId(), resp.reportCategory(), resp.description(),
                resp.reviewStatus(), resp.reviewReason(), resp.reviewedBy(), resp.reviewedAt(),
                resp.correctionProposal(), resp.proposalApplied(), resp.geospatialSyncStatus(),
                resp.targetEligibilityStatus(), resp.corroboratingReporterCount(),
                resp.createdAt(), resp.updatedAt()
        );
    }

    private Set<String> readReportersJson(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashSet<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return new LinkedHashSet<>();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private record ResolvedTarget(UUID targetId, String targetEntityType) {
    }
}
