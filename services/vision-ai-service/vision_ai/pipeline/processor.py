import asyncio
from datetime import datetime, timezone
import logging
from typing import Awaitable, Callable, Protocol, TypeVar
from uuid import UUID

from locator_common import EventEnvelope, LocatorError, set_correlation_id
from vision_ai.clients.media_grpc_client import MediaDownloadMetadata, MediaFetchError
from vision_ai.config import VisionSettings
from vision_ai.cv.analyzer import compare_image_bytes, decode_image_in_memory, extract_cv_features
from vision_ai.models import (
    CompareImagesResponse,
    ImageAnalysisCompletedPayload,
    ImageAnalysisRequestedPayload,
    ImageAnalysisResponse,
    MediaCategory,
    ReferenceImageUploadedPayload,
)
from vision_ai.ocr.engine import OcrEngine
from vision_ai.providers.vision_provider import VisionProvider, VisionProviderError
from vision_ai.repository import VisionRepositoryProtocol

logger = logging.getLogger(__name__)
_T = TypeVar("_T")


class EventPublisherProtocol(Protocol):
    async def publish(self, topic: str, key: str, envelope: EventEnvelope) -> None: ...


class MediaClientProtocol(Protocol):
    async def get_download_metadata(self, media_id: UUID, requester_id: UUID | None = None) -> MediaDownloadMetadata: ...
    async def stream_image_bytes(self, signed_download_url: str) -> bytes: ...


class NoOpEventPublisher:
    async def publish(self, topic: str, key: str, envelope: EventEnvelope) -> None:
        return None


class InMemoryEventPublisher:
    def __init__(self) -> None:
        self.published: list[tuple[str, str, EventEnvelope]] = []

    async def publish(self, topic: str, key: str, envelope: EventEnvelope) -> None:
        self.published.append((topic, key, envelope))


class VisionPipelineService:
    """
    Coordinates end-to-end visual analysis and two-image comparison.
    Images remain strictly in memory and are discarded immediately after processing.
    """

    def __init__(
        self,
        *,
        settings: VisionSettings,
        repository: VisionRepositoryProtocol,
        media_client: MediaClientProtocol,
        ocr_engine: OcrEngine,
        vision_provider: VisionProvider,
        publisher: EventPublisherProtocol,
    ) -> None:
        self._settings = settings
        self._repository = repository
        self._media_client = media_client
        self._ocr_engine = ocr_engine
        self._vision_provider = vision_provider
        self._publisher = publisher

    async def handle_reference_image_uploaded(self, raw_message: dict) -> ImageAnalysisResponse | None:
        envelope = EventEnvelope[ReferenceImageUploadedPayload].model_validate(raw_message)
        if envelope.eventType != "ReferenceImageUploaded":
            raise ValueError(f"Unexpected eventType for vision consumer: {envelope.eventType}")
        payload = envelope.payload
        set_correlation_id(str(envelope.correlationId))

        if await self._repository.is_event_processed(envelope.eventId):
            logger.info("Skipping duplicate ReferenceImageUploaded eventId=%s imageId=%s", envelope.eventId, payload.imageId)
            return await self._repository.get_by_media_id(payload.imageId)

        requested_at = datetime.now(timezone.utc)
        requested_envelope = EventEnvelope.create(
            event_type="ImageAnalysisRequested",
            event_version=1,
            aggregate_id=payload.imageId,
            correlation_id=envelope.correlationId,
            payload=ImageAnalysisRequestedPayload(
                imageId=payload.imageId,
                destinationId=payload.destinationId,
                entranceId=payload.entranceId,
                storageKey=payload.storageKey,
                signedDownloadUrl=None,
                requestedAt=requested_at,
            ),
        )
        await self._publisher.publish(
            self._settings.topic_analysis_requested,
            str(payload.imageId),
            requested_envelope,
        )

        try:
            return await self.analyze_media(
                media_id=payload.imageId,
                destination_id=payload.destinationId,
                entrance_id=payload.entranceId,
                handover_point_id=payload.handoverPointId,
                category="HANDOVER_POINT" if payload.handoverPointId else "ENTRANCE",
                storage_key_hint=payload.storageKey,
                correlation_id=envelope.correlationId,
                processed_event_id=envelope.eventId,
                processed_event_type=envelope.eventType,
            )
        except Exception as exc:
            error_reason = str(exc)
            logger.warning(
                "Vision pipeline failed after retries for imageId=%s eventId=%s: %s",
                payload.imageId,
                envelope.eventId,
                error_reason,
            )
            await self._repository.record_dlq_event(
                event_id=envelope.eventId,
                image_id=payload.imageId,
                topic=self._settings.topic_reference_uploaded,
                raw_event=raw_message,
                error_reason=error_reason,
                retry_count=self._settings.max_retries,
            )
            completed_at = datetime.now(timezone.utc)
            failed_record = await self._repository.save_analysis(
                media_id=payload.imageId,
                destination_id=payload.destinationId,
                entrance_id=payload.entranceId,
                handover_point_id=payload.handoverPointId,
                storage_key=payload.storageKey,
                provider=self._vision_provider.provider_name,
                status="FAILED",
                landmarks=[],
                detected_text=[],
                navigation_clues=[],
                cv_metrics={},
                description=None,
                suggested_instruction=None,
                confidence=None,
                error_reason=error_reason[:500],
                completed_at=completed_at,
                processed_event_id=envelope.eventId,
                processed_event_type=envelope.eventType,
            )
            failed_envelope = EventEnvelope.create(
                event_type="ImageAnalysisCompleted",
                event_version=1,
                aggregate_id=payload.imageId,
                correlation_id=envelope.correlationId,
                payload=ImageAnalysisCompletedPayload(
                    imageId=payload.imageId,
                    destinationId=payload.destinationId,
                    entranceId=payload.entranceId,
                    provider=self._vision_provider.provider_name,
                    status="FAILED",
                    landmarks=[],
                    detectedText=[],
                    description=None,
                    suggestedInstruction=None,
                    confidence=None,
                    errorReason=error_reason[:500],
                    completedAt=completed_at,
                ),
            )
            await self._publisher.publish(
                self._settings.topic_analysis_completed,
                str(payload.imageId),
                failed_envelope,
            )
            return failed_record

    async def analyze_media(
        self,
        *,
        media_id: UUID,
        destination_id: UUID | None = None,
        entrance_id: UUID | None = None,
        handover_point_id: UUID | None = None,
        category: MediaCategory = "ENTRANCE",
        description_hint: str | None = None,
        storage_key_hint: str | None = None,
        correlation_id: UUID | None = None,
        processed_event_id: UUID | None = None,
        processed_event_type: str | None = None,
    ) -> ImageAnalysisResponse:
        media_meta = await self._with_retries(
            lambda: self._media_client.get_download_metadata(media_id),
            operation_name=f"grpc.get_download_metadata({media_id})",
        )
        image_bytes = await self._with_retries(
            lambda: self._media_client.stream_image_bytes(media_meta.signed_download_url),
            operation_name=f"http.stream_image_bytes({media_id})",
        )

        hint = description_hint or media_meta.description
        try:
            image_bgr = decode_image_in_memory(image_bytes)
            try:
                cv_features = extract_cv_features(image_bgr)
                ocr_result = self._ocr_engine.extract_text(image_bgr, hint=hint)
            finally:
                del image_bgr

            provider_output = await self._with_retries(
                lambda: self._vision_provider.analyze(
                    image_bytes=image_bytes,
                    content_type=media_meta.content_type,
                    category=category,
                    cv_features=cv_features,
                    ocr_result=ocr_result,
                    description_hint=hint,
                ),
                operation_name=f"vision_provider.analyze({media_id})",
            )
        finally:
            # Discard raw image bytes immediately after analysis completes.
            del image_bytes

        completed_at = datetime.now(timezone.utc)
        saved = await self._repository.save_analysis(
            media_id=media_id,
            destination_id=destination_id,
            entrance_id=entrance_id,
            handover_point_id=handover_point_id,
            storage_key=media_meta.storage_key or storage_key_hint,
            provider=provider_output.provider,
            status="COMPLETED",
            landmarks=provider_output.landmarks,
            detected_text=provider_output.detectedText,
            navigation_clues=provider_output.navigationClues,
            cv_metrics=cv_features,
            description=provider_output.description,
            suggested_instruction=provider_output.suggestedInstruction,
            confidence=provider_output.confidence,
            error_reason=None,
            completed_at=completed_at,
            processed_event_id=processed_event_id,
            processed_event_type=processed_event_type,
        )

        completed_envelope = EventEnvelope.create(
            event_type="ImageAnalysisCompleted",
            event_version=1,
            aggregate_id=media_id,
            correlation_id=correlation_id,
            payload=ImageAnalysisCompletedPayload(
                imageId=media_id,
                destinationId=saved.destinationId,
                entranceId=saved.entranceId,
                provider=provider_output.provider,
                status="COMPLETED",
                landmarks=provider_output.landmarks,
                detectedText=provider_output.detectedText,
                description=provider_output.description,
                suggestedInstruction=provider_output.suggestedInstruction,
                confidence=provider_output.confidence,
                errorReason=None,
                completedAt=completed_at,
            ),
        )
        await self._publisher.publish(
            self._settings.topic_analysis_completed,
            str(media_id),
            completed_envelope,
        )
        return saved

    async def compare_media(self, source_media_id: UUID, target_media_id: UUID) -> CompareImagesResponse:
        meta_a = await self._with_retries(
            lambda: self._media_client.get_download_metadata(source_media_id),
            operation_name=f"grpc.get_download_metadata({source_media_id})",
        )
        meta_b = await self._with_retries(
            lambda: self._media_client.get_download_metadata(target_media_id),
            operation_name=f"grpc.get_download_metadata({target_media_id})",
        )
        bytes_a = await self._with_retries(
            lambda: self._media_client.stream_image_bytes(meta_a.signed_download_url),
            operation_name=f"http.stream_image_bytes({source_media_id})",
        )
        bytes_b = await self._with_retries(
            lambda: self._media_client.stream_image_bytes(meta_b.signed_download_url),
            operation_name=f"http.stream_image_bytes({target_media_id})",
        )
        try:
            score, same_location, breakdown, summary = compare_image_bytes(bytes_a, bytes_b)
            return CompareImagesResponse(
                sourceMediaId=source_media_id,
                targetMediaId=target_media_id,
                similarityScore=score,
                sameLocationLikely=same_location,
                breakdown=breakdown,
                summary=summary,
            )
        finally:
            del bytes_a, bytes_b

    async def _with_retries(self, fn: Callable[[], Awaitable[_T]], *, operation_name: str) -> _T:
        attempts = max(1, self._settings.max_retries)
        for attempt in range(1, attempts + 1):
            try:
                return await fn()
            except LocatorError:
                raise
            except (MediaFetchError, VisionProviderError) as exc:
                if not exc.retryable or attempt >= attempts:
                    if isinstance(exc, MediaFetchError):
                        raise LocatorError(status=exc.status_code, error_code="VISION_MEDIA_FETCH_FAILED", message=str(exc)) from exc
                    raise LocatorError.bad_gateway("VISION_PROVIDER_FAILED", str(exc)) from exc
                delay = self._settings.retry_backoff_seconds * (2 ** (attempt - 1))
                logger.warning("Retrying %s (attempt %s/%s) after %.2fs: %s", operation_name, attempt, attempts, delay, exc)
                await asyncio.sleep(delay)
        raise RuntimeError(f"Unreachable retry state in {operation_name}")
