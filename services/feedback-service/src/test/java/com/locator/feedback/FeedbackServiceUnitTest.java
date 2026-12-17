package com.locator.feedback;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.feedback.client.GeospatialSyncClient;
import com.locator.feedback.config.FeedbackProperties;
import com.locator.feedback.domain.entity.FeedbackAuditHistoryEntity;
import com.locator.feedback.domain.entity.FeedbackReportEntity;
import com.locator.feedback.domain.entity.LocationReviewEligibilityEntity;
import com.locator.feedback.domain.model.FeedbackReviewStatus;
import com.locator.feedback.domain.model.ReportCategory;
import com.locator.feedback.domain.model.ReviewEligibilityStatus;
import com.locator.feedback.dto.AdminReviewDecisionRequest;
import com.locator.feedback.dto.FeedbackReportResponse;
import com.locator.feedback.dto.LocationCorrectionProposalDto;
import com.locator.feedback.dto.SubmitFeedbackReportRequest;
import com.locator.feedback.messaging.OutboxWriter;
import com.locator.feedback.repository.FeedbackAuditHistoryRepository;
import com.locator.feedback.repository.FeedbackReportRepository;
import com.locator.feedback.repository.LocationReviewEligibilityRepository;
import com.locator.feedback.service.FeedbackService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeedbackServiceUnitTest {

    private FeedbackReportRepository reportRepository;
    private LocationReviewEligibilityRepository eligibilityRepository;
    private FeedbackAuditHistoryRepository auditHistoryRepository;
    private GeospatialSyncClient geospatialSyncClient;
    private OutboxWriter outboxWriter;
    private FeedbackService service;

    private final Map<UUID, FeedbackReportEntity> reportsStore = new ConcurrentHashMap<>();
    private final Map<UUID, LocationReviewEligibilityEntity> eligibilityStore = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        reportRepository = Mockito.mock(FeedbackReportRepository.class);
        eligibilityRepository = Mockito.mock(LocationReviewEligibilityRepository.class);
        auditHistoryRepository = Mockito.mock(FeedbackAuditHistoryRepository.class);
        geospatialSyncClient = Mockito.mock(GeospatialSyncClient.class);
        outboxWriter = Mockito.mock(OutboxWriter.class);

        when(reportRepository.save(any(FeedbackReportEntity.class))).thenAnswer(inv -> {
            FeedbackReportEntity e = inv.getArgument(0);
            reportsStore.put(e.getId(), e);
            return e;
        });
        when(reportRepository.findById(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(reportsStore.get(inv.<UUID>getArgument(0))));

        when(eligibilityRepository.save(any(LocationReviewEligibilityEntity.class))).thenAnswer(inv -> {
            LocationReviewEligibilityEntity e = inv.getArgument(0);
            eligibilityStore.put(e.getTargetId(), e);
            return e;
        });
        when(eligibilityRepository.findById(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(eligibilityStore.get(inv.<UUID>getArgument(0))));

        when(auditHistoryRepository.save(any(FeedbackAuditHistoryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new FeedbackService(
                reportRepository,
                eligibilityRepository,
                auditHistoryRepository,
                geospatialSyncClient,
                outboxWriter,
                new FeedbackProperties(2, 72, "http://localhost:8084", 2000),
                new ObjectMapper()
        );
        ReflectionTestUtils.setField(service, "incorrectEntranceTopic", "locator.feedback.incorrect-entrance.v1");
        ReflectionTestUtils.setField(service, "reviewEligibilityFlaggedTopic", "locator.feedback.review-eligibility-flagged.v1");
        ReflectionTestUtils.setField(service, "locationCorrectionApprovedTopic", "locator.feedback.location-correction-approved.v1");
    }

    @Test
    void supportsAllCategoriesNeverAutoVerifiesAndEnforcesDistinctReporterThreshold() {
        UUID entranceId = UUID.randomUUID();
        LocatorUserPrincipal reporterA = new LocatorUserPrincipal(UUID.randomUUID(), "a@locator.dev", "DELIVERY_PARTNER");
        LocatorUserPrincipal reporterB = new LocatorUserPrincipal(UUID.randomUUID(), "b@locator.dev", "CUSTOMER");

        for (ReportCategory category : ReportCategory.values()) {
            FeedbackReportResponse resp = service.submitReport(
                    new SubmitFeedbackReportRequest(
                            entranceId, "ENTRANCE", null, null, null, entranceId, null,
                            category.name(), null, "Issue description for " + category, false, null
                    ),
                    reporterA
            );
            // Single reporter repeated submissions stay PENDING_REVIEW and UNDER_THRESHOLD
            assertThat(resp.reviewStatus()).isEqualTo(FeedbackReviewStatus.PENDING_REVIEW);
            assertThat(resp.targetEligibilityStatus()).isEqualTo(ReviewEligibilityStatus.UNDER_THRESHOLD);
            assertThat(resp.corroboratingReporterCount()).isEqualTo(1);
        }

        // Second distinct reporter triggers ELIGIBLE_FOR_REVIEW
        FeedbackReportResponse corroborated = service.submitReport(
                new SubmitFeedbackReportRequest(
                        entranceId, "ENTRANCE", null, null, null, entranceId, null,
                        "INCORRECT_ENTRANCE", null, "North Gate permanently closed", false,
                        new LocationCorrectionProposalDto(
                                12.9710, 77.5940, entranceId, null, "Old North Gate",
                                12.9720, 77.5950, null, null, "Use East Pedestrian Gate", null
                        )
                ),
                reporterB
        );
        assertThat(corroborated.reviewStatus()).isEqualTo(FeedbackReviewStatus.PENDING_REVIEW);
        assertThat(corroborated.targetEligibilityStatus()).isEqualTo(ReviewEligibilityStatus.ELIGIBLE_FOR_REVIEW);
        assertThat(corroborated.corroboratingReporterCount()).isEqualTo(2);

        verify(outboxWriter, atLeastOnce()).enqueue(
                eq("LocationReviewEligibility"),
                eq(entranceId),
                eq("LocationReviewEligibilityFlagged"),
                eq(1),
                eq("locator.feedback.review-eligibility-flagged.v1"),
                any()
        );
    }

    @Test
    void adminReviewTransitionsApplyCorrectionsSyncGeospatialAndWriteAuditEntries() {
        UUID targetId = UUID.randomUUID();
        LocatorUserPrincipal reporter = new LocatorUserPrincipal(UUID.randomUUID(), "r@locator.dev", "DELIVERY_PARTNER");
        LocatorUserPrincipal admin = new LocatorUserPrincipal(UUID.randomUUID(), "admin@locator.dev", "ADMIN");

        FeedbackReportResponse created = service.submitReport(
                new SubmitFeedbackReportRequest(
                        targetId, "ENTRANCE", null, null, null, targetId, null,
                        "INCORRECT_LOCATION_COORDINATES", null, "Pin offset by 60m", false,
                        new LocationCorrectionProposalDto(
                                12.9700, 77.5900, targetId, null, "Pinned in alley",
                                12.9705, 77.5906, targetId, null, "Main road security gate", null
                        )
                ),
                reporter
        );

        FeedbackReportResponse moreInfo = service.reviewReport(
                created.id(),
                new AdminReviewDecisionRequest(
                        FeedbackReviewStatus.NEEDS_MORE_INFORMATION,
                        "Please verify signboard photo",
                        false, null, null, null, null, null
                ),
                admin,
                "admin-jwt"
        );
        assertThat(moreInfo.reviewStatus()).isEqualTo(FeedbackReviewStatus.NEEDS_MORE_INFORMATION);
        assertThat(moreInfo.proposalApplied()).isFalse();

        when(geospatialSyncClient.syncVerifiedLocation(
                eq("ENTRANCE"), eq(targetId),
                eq(12.9705), eq(77.5906), eq("Main road security gate"),
                any(), any(), eq("admin-jwt")))
                .thenReturn("APPLIED");

        FeedbackReportResponse verified = service.reviewReport(
                created.id(),
                new AdminReviewDecisionRequest(
                        FeedbackReviewStatus.VERIFIED,
                        "Verified corrected coordinates against gate photo",
                        true, null, null, null, null, null
                ),
                admin,
                "admin-jwt"
        );
        assertThat(verified.reviewStatus()).isEqualTo(FeedbackReviewStatus.VERIFIED);
        assertThat(verified.proposalApplied()).isTrue();
        assertThat(verified.geospatialSyncStatus()).isEqualTo("APPLIED");
        assertThat(verified.reviewedBy()).isEqualTo(admin.userId());

        ArgumentCaptor<FeedbackAuditHistoryEntity> auditCaptor = ArgumentCaptor.forClass(FeedbackAuditHistoryEntity.class);
        verify(auditHistoryRepository, Mockito.times(3)).save(auditCaptor.capture());
        assertThat(auditCaptor.getAllValues())
                .extracting(FeedbackAuditHistoryEntity::getNewStatus)
                .containsExactly("PENDING_REVIEW", "NEEDS_MORE_INFORMATION", "VERIFIED");
    }
}
