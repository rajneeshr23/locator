from dataclasses import dataclass
from uuid import UUID

import grpc
import httpx

from locator_common import LocatorError
from vision_ai.config import VisionSettings
from vision_ai.grpc_stubs import media_service_pb2, media_service_pb2_grpc


class MediaFetchError(Exception):
    def __init__(self, message: str, *, retryable: bool, status_code: int = 502) -> None:
        super().__init__(message)
        self.retryable = retryable
        self.status_code = status_code


@dataclass(frozen=True)
class MediaDownloadMetadata:
    media_id: UUID
    storage_key: str
    content_type: str
    signed_download_url: str
    expires_at_iso: str
    description: str | None = None


class MediaQueryClient:
    """Async client resolving signed download URLs via MediaQueryService gRPC and streaming image bytes in memory."""

    def __init__(self, settings: VisionSettings) -> None:
        self._settings = settings

    async def get_download_metadata(self, media_id: UUID, requester_id: UUID | None = None) -> MediaDownloadMetadata:
        request = media_service_pb2.GetMediaRequest(
            media_id=str(media_id),
            requester_id=str(requester_id or media_id),
        )
        try:
            async with grpc.aio.insecure_channel(self._settings.media_grpc_target) as channel:
                stub = media_service_pb2_grpc.MediaQueryServiceStub(channel)
                response = await stub.GetMediaDownloadUrl(
                    request,
                    timeout=self._settings.grpc_timeout_seconds,
                )
        except grpc.aio.AioRpcError as exc:
            code = exc.code()
            if code in {grpc.StatusCode.UNAVAILABLE, grpc.StatusCode.DEADLINE_EXCEEDED, grpc.StatusCode.RESOURCE_EXHAUSTED}:
                raise MediaFetchError(
                    f"Transient gRPC error resolving media {media_id}: {code.name}",
                    retryable=True,
                    status_code=502,
                ) from exc
            if code == grpc.StatusCode.NOT_FOUND:
                raise LocatorError.not_found("VISION_MEDIA_NOT_FOUND", f"Media item not found: {media_id}") from exc
            if code == grpc.StatusCode.FAILED_PRECONDITION:
                raise LocatorError.bad_request("VISION_MEDIA_NOT_CONFIRMED", exc.details() or "Media is not confirmed") from exc
            if code == grpc.StatusCode.PERMISSION_DENIED:
                raise LocatorError(status=403, error_code="VISION_FORBIDDEN", message=exc.details() or "Forbidden") from exc
            raise MediaFetchError(
                f"gRPC error resolving media {media_id}: {code.name} {exc.details()}",
                retryable=False,
                status_code=502,
            ) from exc

        return MediaDownloadMetadata(
            media_id=UUID(response.media_id),
            storage_key=response.storage_key,
            content_type=response.content_type,
            signed_download_url=response.signed_download_url,
            expires_at_iso=response.expires_at_iso,
            description=response.description if response.HasField("description") else None,
        )

    async def stream_image_bytes(self, signed_download_url: str) -> bytes:
        max_bytes = self._settings.max_image_bytes
        buffer = bytearray()
        try:
            async with httpx.AsyncClient(timeout=self._settings.http_timeout_seconds) as client:
                async with client.stream("GET", signed_download_url) as response:
                    if response.status_code >= 500 or response.status_code in {408, 429}:
                        raise MediaFetchError(
                            f"Transient object storage HTTP error: {response.status_code}",
                            retryable=True,
                            status_code=502,
                        )
                    if response.status_code >= 400:
                        raise MediaFetchError(
                            f"Object storage returned HTTP {response.status_code}",
                            retryable=False,
                            status_code=502,
                        )
                    async for chunk in response.aiter_bytes(chunk_size=65_536):
                        buffer.extend(chunk)
                        if len(buffer) > max_bytes:
                            raise MediaFetchError(
                                f"Downloaded image exceeds max limit of {max_bytes} bytes",
                                retryable=False,
                                status_code=400,
                            )
            return bytes(buffer)
        except (httpx.TimeoutException, httpx.TransportError) as exc:
            raise MediaFetchError(f"Transient HTTP streaming error: {exc}", retryable=True, status_code=502) from exc
        finally:
            buffer.clear()
