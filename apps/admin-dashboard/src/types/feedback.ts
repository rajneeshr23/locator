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

export type VerificationStatus =
  | 'UNVERIFIED'
  | 'PENDING_REVIEW'
  | 'VERIFIED'
  | 'REJECTED'
  | 'STALE';

export type GeospatialEntityType =
  | 'BUILDING'
  | 'ENTRANCE'
  | 'HANDOVER_POINT'
  | 'LANDMARK'
  | 'ACCESS_PATH';

export interface Coordinate {
  latitude: number;
  longitude: number;
  accuracyMeters?: number | null;
}

export interface GeospatialBuilding {
  id: string;
  name: string;
  address: string;
  category: string;
  centroid: Coordinate;
  verificationStatus: VerificationStatus;
  createdAt: string;
  updatedAt: string;
}

export interface GeospatialEntrance {
  id: string;
  buildingId: string;
  name: string;
  entranceType: string;
  coordinate: Coordinate;
  verificationStatus: VerificationStatus;
  confidenceScore: number;
}

export interface GeospatialHandoverPoint {
  id: string;
  buildingId: string;
  name: string;
  pointType: string;
  coordinate: Coordinate;
  navigationInstructions?: string | null;
  verificationStatus: VerificationStatus;
  confidenceScore: number;
}

export interface GeospatialBuildingDetails {
  building: GeospatialBuilding;
  entrances: GeospatialEntrance[];
  handoverPoints: GeospatialHandoverPoint[];
}

export interface DeliveryRecord {
  id: string;
  customerId: string;
  deliveryPartnerId?: string | null;
  destinationId: string;
  selectedHandoverPointId?: string | null;
  status: string;
  createdAt: string;
  completedAt?: string | null;
}

export type EstimationMode = 'GPS_FILTERED' | 'MAP_MATCHED' | 'DEAD_RECKONING';

export interface LiveDeliveryTelemetry {
  deliveryId: string;
  deliveryPartnerId: string;
  rawCoordinate: Coordinate;
  estimatedCoordinate: Coordinate;
  confidenceScore: number;
  source: string;
  estimationMode: EstimationMode;
  speedMps?: number | null;
  bearingDegrees?: number | null;
  poorAccuracy: boolean;
  sampledToHistory?: boolean;
  estimationNote?: string | null;
  recordedAt: string;
  updatedAt: string;
}

export interface ServiceHealthItem {
  id: string;
  label: string;
  port: number;
  status: 'UP' | 'DOWN';
  detail: string;
}

