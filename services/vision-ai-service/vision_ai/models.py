from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, HttpUrl

MediaCategory = Literal["ENTRANCE", "LANDMARK", "HANDOVER_POINT", "DELIVERY_PROOF"]
AnalysisStatus = Literal["COMPLETED", "FAILED"]
ClueType = Literal[
    "SIGNBOARD",
    "GATE_NUMBER",
    "TOWER_MARKER",
    "LANDMARK",
    "ACCESS_PATH",
    "HANDOVER_SPOT",
]


class NavigationClue(BaseModel):
    model_config = ConfigDict(extra="forbid")

    cueType: ClueType
    label: str = Field(min_length=1, max_length=120)
    confidence: float = Field(ge=0.0, le=1.0)
    detail: str | None = Field(default=None, max_length=240)


class OpenCvFeatures(BaseModel):
    model_config = ConfigDict(extra="forbid")

    widthPx: int = Field(ge=1)
    heightPx: int = Field(ge=1)
    brightnessMean: float = Field(ge=0.0, le=255.0)
    contrastStd: float = Field(ge=0.0)
    sharpnessLaplacian: float = Field(ge=0.0)
    edgeDensity: float = Field(ge=0.0, le=1.0)
    dominantColorName: str = Field(min_length=1, max_length=32)
    hasSignboardRegion: bool
    signboardCandidateCount: int = Field(ge=0)
    qualityWarning: str | None = None


class OcrExtractionResult(BaseModel):
    model_config = ConfigDict(extra="forbid")

    engine: str = Field(min_length=1)
    rawText: str = ""
    detectedLines: list[str] = Field(default_factory=list)
    gateOrTowerTokens: list[str] = Field(default_factory=list)


class VisionProviderOutput(BaseModel):
    """Strictly validated multimodal model output before persistence or Kafka publishing."""

    model_config = ConfigDict(extra="forbid")

    provider: str = Field(min_length=1, max_length=64)
    landmarks: list[str] = Field(default_factory=list)
    detectedText: list[str] = Field(default_factory=list)
    description: str = Field(min_length=1, max_length=600)
    suggestedInstruction: str = Field(min_length=1, max_length=400)
    navigationClues: list[NavigationClue] = Field(default_factory=list)
    confidence: float = Field(ge=0.0, le=1.0)


class AnalyzeMediaRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    mediaId: UUID
    destinationId: UUID | None = None
    entranceId: UUID | None = None
    handoverPointId: UUID | None = None
    category: MediaCategory = "ENTRANCE"
    descriptionHint: str | None = Field(default=None, max_length=300)


class CompareImagesRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    sourceMediaId: UUID
    targetMediaId: UUID


class ImageAnalysisResponse(BaseModel):
    id: UUID
    mediaId: UUID
    destinationId: UUID | None = None
    entranceId: UUID | None = None
    handoverPointId: UUID | None = None
    storageKey: str | None = None
    provider: str
    status: AnalysisStatus
    landmarks: list[str]
    detectedText: list[str]
    navigationClues: list[NavigationClue]
    cvMetrics: OpenCvFeatures | dict
    description: str | None = None
    suggestedInstruction: str | None = None
    confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    errorReason: str | None = None
    createdAt: datetime
    updatedAt: datetime
    completedAt: datetime | None = None


class VisualComparisonBreakdown(BaseModel):
    dhashSimilarity: float = Field(ge=0.0, le=1.0)
    histogramCorrelation: float = Field(ge=0.0, le=1.0)
    featureMatchScore: float = Field(ge=0.0, le=1.0)
    structuralSimilarity: float = Field(ge=0.0, le=1.0)


class CompareImagesResponse(BaseModel):
    sourceMediaId: UUID
    targetMediaId: UUID
    similarityScore: float = Field(ge=0.0, le=1.0)
    sameLocationLikely: bool
    breakdown: VisualComparisonBreakdown
    summary: str


class ReferenceImageUploadedPayload(BaseModel):
    model_config = ConfigDict(extra="forbid")

    imageId: UUID
    ownerId: UUID
    destinationId: UUID | None = None
    entranceId: UUID | None = None
    handoverPointId: UUID | None = None
    storageKey: str = Field(min_length=1)
    contentType: Literal["image/jpeg", "image/png", "image/webp"]
    uploadedAt: datetime


class ImageAnalysisRequestedPayload(BaseModel):
    model_config = ConfigDict(extra="forbid")

    imageId: UUID
    destinationId: UUID | None = None
    entranceId: UUID | None = None
    storageKey: str = Field(min_length=1)
    signedDownloadUrl: HttpUrl | None = None
    requestedAt: datetime


class ImageAnalysisCompletedPayload(BaseModel):
    model_config = ConfigDict(extra="forbid")

    imageId: UUID
    destinationId: UUID | None = None
    entranceId: UUID | None = None
    provider: str = Field(min_length=1)
    status: AnalysisStatus
    landmarks: list[str]
    detectedText: list[str]
    description: str | None = None
    suggestedInstruction: str | None = None
    confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    errorReason: str | None = None
    completedAt: datetime
