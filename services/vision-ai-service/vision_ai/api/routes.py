from uuid import UUID

from fastapi import APIRouter, Depends, Request

from locator_common import LocatorError
from vision_ai.models import (
    AnalyzeMediaRequest,
    CompareImagesRequest,
    CompareImagesResponse,
    ImageAnalysisResponse,
)
from vision_ai.pipeline.processor import VisionPipelineService
from vision_ai.repository import VisionRepositoryProtocol
from vision_ai.security import AuthenticatedUser, get_current_user

router = APIRouter(prefix="/api/v1/vision", tags=["Vision AI"])


def _get_repository(request: Request) -> VisionRepositoryProtocol:
    return request.app.state.repository


def _get_pipeline(request: Request) -> VisionPipelineService:
    return request.app.state.pipeline


@router.post("/analyze", response_model=ImageAnalysisResponse)
async def analyze_media(
    body: AnalyzeMediaRequest,
    _user: AuthenticatedUser = Depends(get_current_user),
    pipeline: VisionPipelineService = Depends(_get_pipeline),
) -> ImageAnalysisResponse:
    return await pipeline.analyze_media(
        media_id=body.mediaId,
        destination_id=body.destinationId,
        entrance_id=body.entranceId,
        handover_point_id=body.handoverPointId,
        category=body.category,
        description_hint=body.descriptionHint,
    )


@router.post("/compare", response_model=CompareImagesResponse)
async def compare_images(
    body: CompareImagesRequest,
    _user: AuthenticatedUser = Depends(get_current_user),
    pipeline: VisionPipelineService = Depends(_get_pipeline),
) -> CompareImagesResponse:
    return await pipeline.compare_media(body.sourceMediaId, body.targetMediaId)


@router.get("/analyses/by-destination/{destination_id}", response_model=list[ImageAnalysisResponse])
async def list_analyses_by_destination(
    destination_id: UUID,
    _user: AuthenticatedUser = Depends(get_current_user),
    repository: VisionRepositoryProtocol = Depends(_get_repository),
) -> list[ImageAnalysisResponse]:
    return await repository.list_by_destination(destination_id)


@router.get("/analyses/{media_id}", response_model=ImageAnalysisResponse)
async def get_analysis(
    media_id: UUID,
    _user: AuthenticatedUser = Depends(get_current_user),
    repository: VisionRepositoryProtocol = Depends(_get_repository),
) -> ImageAnalysisResponse:
    record = await repository.get_by_media_id(media_id)
    if record is None:
        raise LocatorError.not_found("VISION_ANALYSIS_NOT_FOUND", f"No visual analysis found for media {media_id}")
    return record
