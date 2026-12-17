package com.locator.feedback.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.feedback.domain.model.FeedbackReviewStatus;
import com.locator.feedback.domain.model.ReportCategory;
import com.locator.feedback.dto.AdminReviewDecisionRequest;
import com.locator.feedback.dto.FeedbackAuditEntryResponse;
import com.locator.feedback.dto.FeedbackReportResponse;
import com.locator.feedback.dto.LocationFeedbackSummaryResponse;
import com.locator.feedback.dto.SubmitFeedbackReportRequest;
import com.locator.feedback.service.FeedbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/feedback")
@Tag(name = "Feedback & Moderation", description = "Location/navigation/image issue reporting and admin moderation workflows")
@SecurityRequirement(name = "bearerAuth")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping({"/reports", "/location-report", "/navigation-report", "/image-report"})
    @Operation(summary = "Submit a structured feedback report (never auto-verifies location)")
    public ResponseEntity<FeedbackReportResponse> submitReport(
            @Valid @RequestBody SubmitFeedbackReportRequest request,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(feedbackService.submitReport(request, principal));
    }

    @GetMapping("/reports/{reportId}")
    public FeedbackReportResponse getReport(
            @PathVariable UUID reportId,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        return feedbackService.getReport(reportId, principal);
    }

    @GetMapping("/locations/{targetId}/summary")
    public LocationFeedbackSummaryResponse getLocationSummary(
            @PathVariable UUID targetId,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        return feedbackService.getLocationSummary(targetId, principal);
    }

    @GetMapping("/admin/queue")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List moderation queue filtered by status, category, or review eligibility")
    public PageResponse<FeedbackReportResponse> listAdminQueue(
            @RequestParam(required = false) FeedbackReviewStatus status,
            @RequestParam(required = false) ReportCategory category,
            @RequestParam(defaultValue = "false") boolean eligibleOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return feedbackService.listAdminQueue(status, category, eligibleOnly, page, size);
    }

    @PostMapping("/admin/reports/{reportId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Record admin review decision and optionally apply location correction proposal")
    public FeedbackReportResponse reviewReport(
            @PathVariable UUID reportId,
            @Valid @RequestBody AdminReviewDecisionRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @AuthenticationPrincipal LocatorUserPrincipal adminPrincipal
    ) {
        String rawToken = null;
        if (authorizationHeader != null && authorizationHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            rawToken = authorizationHeader.substring(7).trim();
        }
        return feedbackService.reviewReport(reportId, request, adminPrincipal, rawToken);
    }

    @PatchMapping("/reports/{reportId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Contract alias for admin report review decision")
    public FeedbackReportResponse patchReviewReportAlias(
            @PathVariable UUID reportId,
            @Valid @RequestBody AdminReviewDecisionRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @AuthenticationPrincipal LocatorUserPrincipal adminPrincipal
    ) {
        return reviewReport(reportId, request, authorizationHeader, adminPrincipal);
    }

    @GetMapping("/admin/audit-history")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Retrieve immutable location feedback moderation audit trail")
    public PageResponse<FeedbackAuditEntryResponse> listAuditHistory(
            @RequestParam(required = false) UUID reportId,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return feedbackService.listAuditHistory(reportId, targetId, page, size);
    }
}
