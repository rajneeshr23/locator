export type FeedbackReviewStatus =
  | 'PENDING_REVIEW'
  | 'VERIFIED'
  | 'REJECTED'
  | 'NEEDS_MORE_INFORMATION';

export type ReviewEligibilityStatus =
  | 'UNDER_THRESHOLD'
  | 'ELIGIBLE_FOR_REVIEW'
  | 'RESOLVED';

export type ReportCategory =
  | 'INCORRECT_ENTRANCE'
  | 'WRONG_HANDOVER_POINT'
  | 'INACCESSIBLE_PATH'
  | 'INCORRECT_PHOTOGRAPH'
  | 'OUTDATED_INFORMATION'
  | 'INCORRECT_LOCATION_COORDINATES'
  | 'NAVIGATION_FAILURE';

export interface LocationCorrectionProposal {
  currentLatitude?: number | null;
  currentLongitude?: number | null;
  currentEntranceId?: string | null;
  currentHandoverPointId?: string | null;
  currentAccessNotes?: string | null;
  proposedLatitude?: number | null;
  proposedLongitude?: number | null;
  proposedEntranceId?: string | null;
  proposedHandoverPointId?: string | null;
  proposedAccessNotes?: string | null;
  supportingMediaId?: string | null;
}

export interface FeedbackReport {
  id: string;
  reporterId: string;
  reporterRole: string;
  targetId: string;
  targetEntityType: string;
  deliveryId?: string | null;
  destinationId?: string | null;
  buildingId?: string | null;
  entranceId?: string | null;
  handoverPointId?: string | null;
  reportCategory: ReportCategory;
  description: string;
  reviewStatus: FeedbackReviewStatus;
  reviewReason?: string | null;
  reviewedBy?: string | null;
  reviewedAt?: string | null;
  correctionProposal?: LocationCorrectionProposal | null;
  proposalApplied: boolean;
  geospatialSyncStatus: string;
  targetEligibilityStatus: ReviewEligibilityStatus;
  corroboratingReporterCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface FeedbackAuditEntry {
  id: string;
  reportId: string;
  targetId: string;
  actorId: string;
  actorRole: string;
  previousStatus?: string | null;
  newStatus: string;
  changedFieldsJson: string;
  reason: string;
  correlationId: string;
  createdAt: string;
}

export interface PageResponse<T> {
  items: T[];
  pagination: {
    page: number;
    size: number;
    totalElements: number;
    totalPages: number;
    hasNext: boolean;
    hasPrevious: boolean;
  };
}

export interface AdminUser {
  id: string;
  name: string;
  email: string;
  role: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  user: AdminUser;
}

export interface ReviewDecisionPayload {
  decision: FeedbackReviewStatus;
  reviewReason: string;
  applyCorrectionProposal: boolean;
}
