export type UserRole = 'CUSTOMER' | 'DELIVERY_PARTNER' | 'ADMIN';

export type VerificationStatus =
  | 'UNVERIFIED'
  | 'PENDING_REVIEW'
  | 'VERIFIED'
  | 'REJECTED'
  | 'STALE';

export type BuildingCategory =
  | 'APARTMENT_COMPLEX'
  | 'COMMERCIAL_COMPLEX'
  | 'MALL'
  | 'HOSPITAL'
  | 'RAILWAY_STATION'
  | 'OTHER';

export type EntranceType =
  | 'MAIN_GATE'
  | 'PEDESTRIAN_GATE'
  | 'TOWER_ENTRANCE'
  | 'DELIVERY_ENTRANCE'
  | 'SECURITY_CABIN'
  | 'STATION_ENTRANCE';

export type HandoverPointType =
  | 'MAIN_GATE'
  | 'PEDESTRIAN_ENTRANCE'
  | 'TOWER_ENTRANCE'
  | 'SECURITY_CABIN'
  | 'DELIVERY_BAY'
  | 'PICKUP_ZONE'
  | 'CUSTOMER_PREFERRED';

export interface FieldError {
  field: string;
  message: string;
  rejectedValue?: unknown;
}

export interface ErrorResponse {
  timestamp: string;
  status: number;
  errorCode: string;
  message: string;
  correlationId: string;
  path: string;
  fieldErrors?: FieldError[];
}

export interface PageMetadata {
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

export interface PageResponse<T> {
  items: T[];
  pagination: PageMetadata;
}

export interface Coordinate {
  latitude: number;
  longitude: number;
  accuracyMeters?: number | null;
}

export interface UserProfile {
  id: string;
  name: string;
  email: string;
  phone?: string | null;
  role: UserRole;
  preferredLanguage: string;
  createdAt: string;
  updatedAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface RegisterInput {
  name: string;
  email: string;
  phone?: string;
  password: string;
  role: UserRole;
  preferredLanguage: string;
}

export interface LoginInput {
  email: string;
  password: string;
}

export interface Destination {
  id: string;
  customerId: string;
  name: string;
  address: string;
  buildingId?: string | null;
  buildingName?: string | null;
  tower?: string | null;
  floor?: string | null;
  flatNumber?: string | null;
  landmarkNotes?: string | null;
  coordinate: Coordinate;
  preferredEntranceId?: string | null;
  preferredHandoverPointId?: string | null;
  verificationStatus: VerificationStatus;
  createdAt: string;
  updatedAt: string;
}

export interface DestinationUpsertInput {
  name: string;
  address: string;
  buildingId?: string | null;
  buildingName?: string | null;
  tower?: string | null;
  floor?: string | null;
  flatNumber?: string | null;
  landmarkNotes?: string | null;
  coordinate: Coordinate;
  preferredEntranceId?: string | null;
  preferredHandoverPointId?: string | null;
}

export interface Building {
  id: string;
  name: string;
  address: string;
  category: BuildingCategory;
  centroid: Coordinate;
  verificationStatus: VerificationStatus;
  createdAt: string;
  updatedAt: string;
}

export interface CreateBuildingInput {
  name: string;
  address: string;
  category: BuildingCategory;
  centroid: Coordinate;
}

export interface Entrance {
  id: string;
  buildingId: string;
  name: string;
  entranceType: EntranceType;
  coordinate: Coordinate;
  accessibilityMetadata?: Record<string, unknown> | null;
  accessRestrictions?: Record<string, unknown> | null;
  verificationStatus: VerificationStatus;
  confidenceScore: number;
  distanceMeters?: number | null;
  lastVerifiedAt?: string | null;
}

export interface CreateEntranceInput {
  buildingId: string;
  name: string;
  entranceType: EntranceType;
  coordinate: Coordinate;
}

export interface HandoverPoint {
  id: string;
  buildingId: string;
  name: string;
  pointType: HandoverPointType;
  coordinate: Coordinate;
  accessibilityMetadata?: Record<string, unknown> | null;
  navigationInstructions?: string | null;
  verificationStatus: VerificationStatus;
  confidenceScore: number;
  distanceMeters?: number | null;
  lastVerifiedAt?: string | null;
}

export interface CreateHandoverPointInput {
  buildingId: string;
  name: string;
  pointType: HandoverPointType;
  coordinate: Coordinate;
  navigationInstructions?: string | null;
}

export interface BuildingDetails {
  building: Building;
  entrances: Entrance[];
  handoverPoints: HandoverPoint[];
  landmarks?: Array<{ id: string; name: string; landmarkType: string; description?: string | null; coordinate: Coordinate }>;
  accessPaths?: Array<{ id: string; pathType: string; accessibilityMetadata?: Record<string, unknown> }>;
}

export interface GeofenceCheckResult {
  insideBoundary: boolean;
  withinRadius: boolean;
  distanceMeters: number;
}

export type MediaCategory = 'ENTRANCE' | 'LANDMARK' | 'HANDOVER_POINT' | 'DELIVERY_PROOF';

export interface MediaMetadataResponse {
  id: string;
  ownerId: string;
  category: MediaCategory;
  destinationId?: string | null;
  entranceId?: string | null;
  handoverPointId?: string | null;
  storageKey: string;
  thumbnailStorageKey?: string | null;
  contentType: 'image/jpeg' | 'image/png' | 'image/webp';
  fileSizeBytes: number;
  sha256Checksum?: string | null;
  description?: string | null;
  uploadStatus: 'PENDING_UPLOAD' | 'CONFIRMED' | 'DELETED';
  analysisStatus: string;
  downloadUrl?: string | null;
  thumbnailUrl?: string | null;
  expiresAt?: string | null;
  urlExpiresAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface LocalReferencePhoto {
  uri: string;
  fileName: string;
  mimeType: 'image/jpeg' | 'image/png' | 'image/webp';
  fileSizeBytes: number;
  width?: number;
  height?: number;
  caption?: string;
  category?: MediaCategory;
  uploadStatus: 'LOCAL_STAGED' | 'UPLOADING' | 'UPLOADED' | 'FAILED';
  mediaId?: string;
  uploadedMetadata?: MediaMetadataResponse;
  errorMessage?: string;
}

export interface RankedHandoverCandidate {
  handoverPointId: string;
  name: string;
  pointType: string;
  coordinate?: Coordinate | null;
  rank: number;
  score: number;
  verificationStatus: VerificationStatus;
  accessible?: boolean | null;
  customerPreferred: boolean;
  distanceMeters?: number | null;
  restrictions: string[];
  navigationInstructions?: string | null;
  explanation: string;
  scoreBreakdown?: Record<string, number>;
}

export interface ExcludedHandoverCandidate {
  handoverPointId: string;
  name: string;
  pointType: string;
  verificationStatus: VerificationStatus;
  customerPreferred: boolean;
  restrictions: string[];
  exclusionReason: string;
}

export interface HandoverRecommendationResponse {
  recommendationId: string;
  deliveryId?: string | null;
  destinationId?: string | null;
  recommendedHandoverPointId: string;
  customerPreferenceOverridden: boolean;
  overrideReason?: string | null;
  candidates: RankedHandoverCandidate[];
  excludedCandidates: ExcludedHandoverCandidate[];
  generatedAt: string;
}

export interface SelectHandoverPointResponse {
  selectionId: string;
  deliveryId: string;
  destinationId?: string | null;
  handoverPointId: string;
  overrideCustomerPreference: boolean;
  reason?: string | null;
  selectedAt: string;
}

export type MessageDeliveryStatus = 'SENT' | 'DELIVERED' | 'READ';

export interface ConversationResponse {
  id: string;
  deliveryId: string;
  customerId: string;
  deliveryPartnerId: string;
  customerLanguage: string;
  partnerLanguage: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface ChatMessageResponse {
  id: string;
  conversationId: string;
  deliveryId: string;
  senderId: string;
  senderRole: string;
  originalText: string;
  sourceLanguage: string;
  translatedText?: string | null;
  targetLanguage?: string | null;
  translationStatus: 'TRANSLATED' | 'SAME_LANGUAGE' | 'FALLBACK_ORIGINAL_ONLY' | string;
  translationProvider?: string | null;
  preservedEntities: string[];
  templateKey?: string | null;
  deliveryStatus: MessageDeliveryStatus;
  deliveredAt?: string | null;
  readAt?: string | null;
  createdAt: string;
}

export interface MessageStatusEvent {
  messageId: string;
  conversationId: string;
  deliveryId: string;
  deliveryStatus: MessageDeliveryStatus;
  deliveredAt?: string | null;
  readAt?: string | null;
  updatedAt: string;
}

export interface DeliveryTemplateItem {
  key: string;
  category: string;
  language: string;
  template: string;
  renderedText?: string | null;
  placeholders: string[];
  supportedLanguages: string[];
}

export interface TemplatesResponse {
  language: string;
  supportedLanguages: string[];
  templates: DeliveryTemplateItem[];
}

export interface SpeechTranslateResponse {
  originalText?: string | null;
  translatedText?: string | null;
  detectedSourceLanguage?: string | null;
  targetLanguage: string;
  provider: string;
  preservedEntities: string[];
  textFallbackRequired: boolean;
  fallbackReason?: string | null;
}

export interface DeliverySummaryItem {
  id: string;
  destinationId: string;
  customerId: string;
  deliveryPartnerId: string;
  selectedHandoverPointId?: string | null;
  status: string;
  createdAt?: string;
  completedAt?: string | null;
  updatedAt?: string;
}
