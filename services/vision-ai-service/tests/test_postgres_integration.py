from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import threading
from uuid import uuid4

import grpc
import httpx
import pytest
from testcontainers.postgres import PostgresContainer

from vision_ai.config import VisionSettings
from vision_ai.grpc_stubs import media_service_pb2, media_service_pb2_grpc
from vision_ai.main import create_app
from vision_ai.ocr.engine import LightweightSignboardOcrEngine
from vision_ai.pipeline.processor import InMemoryEventPublisher, VisionPipelineService
from vision_ai.providers.vision_provider import MockVisionProvider
from vision_ai.repository import PostgresVisionRepository

from tests.conftest import make_dark_blank_png, make_signboard_png, mint_access_token


class _InMemoryBlobHandler(BaseHTTPRequestHandler):
    blobs: dict[str, bytes] = {}

    def do_GET(self) -> None:
        key = self.path.lstrip("/")
        data = self.blobs.get(key)
        if data is None:
            self.send_response(404)
            self.end_headers()
            return
        self.send_response(200)
        self.send_header("Content-Type", "image/png")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, format: str, *args) -> None:
        return


class _LocalMediaGrpcServicer(media_service_pb2_grpc.MediaQueryServiceServicer):
    def __init__(self, base_http_url: str) -> None:
        self._base_http_url = base_http_url

    async def GetMediaDownloadUrl(self, request, context):
        return media_service_pb2.MediaDownloadDto(
            media_id=request.media_id,
            storage_key=f"media/entrance/2026/12/{request.media_id}.png",
            content_type="image/png",
            signed_download_url=f"{self._base_http_url}/{request.media_id}",
            expires_at_iso=datetime.now(timezone.utc).isoformat(),
            description="Gate 2 near Tower B security kiosk",
        )


@pytest.fixture
def media_grpc_and_http_fixture():
    media_a = uuid4()
    media_b = uuid4()
    _InMemoryBlobHandler.blobs = {
        str(media_a): make_signboard_png(blue_tint=True),
        str(media_b): make_dark_blank_png(),
    }
    httpd = ThreadingHTTPServer(("127.0.0.1", 0), _InMemoryBlobHandler)
    http_port = httpd.server_address[1]
    http_thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    http_thread.start()
    try:
        yield f"http://127.0.0.1:{http_port}", media_a, media_b
    finally:
        httpd.shutdown()
        httpd.server_close()


async def test_postgres_grpc_and_rest_integration(rsa_keypair, media_grpc_and_http_fixture):
    base_http_url, media_a, media_b = media_grpc_and_http_fixture
    private_pem, public_pem = rsa_keypair
    dest_id = uuid4()
    event_id = uuid4()

    grpc_server = grpc.aio.server()
    media_service_pb2_grpc.add_MediaQueryServiceServicer_to_server(
        _LocalMediaGrpcServicer(base_http_url),
        grpc_server,
    )
    grpc_port = grpc_server.add_insecure_port("127.0.0.1:0")
    await grpc_server.start()

    try:
        with PostgresContainer("postgres:16-alpine") as pg:
            dsn = pg.get_connection_url().replace("postgresql+psycopg2://", "postgresql://")
            settings = VisionSettings(
                VISION_DATABASE_URL=dsn,
                VISION_DB_ENABLED=True,
                VISION_KAFKA_ENABLED=False,
                MEDIA_GRPC_TARGET=f"127.0.0.1:{grpc_port}",
                JWT_PUBLIC_KEY_PEM=public_pem,
            )
            repository = PostgresVisionRepository(dsn)
            await repository.initialize()
            try:
                publisher = InMemoryEventPublisher()
                app = create_app(
                    settings=settings,
                    repository=repository,
                    publisher=publisher,
                )
                pipeline: VisionPipelineService = app.state.pipeline

                event_payload = {
                    "eventId": str(event_id),
                    "eventType": "ReferenceImageUploaded",
                    "eventVersion": 1,
                    "occurredAt": datetime.now(timezone.utc).isoformat(),
                    "aggregateId": str(media_a),
                    "correlationId": str(uuid4()),
                    "payload": {
                        "imageId": str(media_a),
                        "ownerId": str(uuid4()),
                        "destinationId": str(dest_id),
                        "entranceId": str(uuid4()),
                        "handoverPointId": None,
                        "storageKey": f"media/entrance/2026/12/{media_a}.png",
                        "contentType": "image/png",
                        "uploadedAt": datetime.now(timezone.utc).isoformat(),
                    },
                }

                first = await pipeline.handle_reference_image_uploaded(event_payload)
                assert first is not None
                assert first.status == "COMPLETED"
                assert "GATE 2" in first.detectedText
                assert await repository.is_event_processed(event_id) is True

                # Duplicate Kafka delivery hits PostgreSQL processed_events idempotency
                second = await pipeline.handle_reference_image_uploaded(event_payload)
                assert second is not None
                assert second.id == first.id
                assert len(publisher.published) == 2

                token = mint_access_token(private_pem)
                async with httpx.AsyncClient(
                    transport=httpx.ASGITransport(app=app),
                    base_url="http://test",
                ) as client:
                    fetched = await client.get(
                        f"/api/v1/vision/analyses/{media_a}",
                        headers={"Authorization": f"Bearer {token}"},
                    )
                    assert fetched.status_code == 200
                    assert fetched.json()["mediaId"] == str(media_a)

                    by_dest = await client.get(
                        f"/api/v1/vision/analyses/by-destination/{dest_id}",
                        headers={"Authorization": f"Bearer {token}"},
                    )
                    assert by_dest.status_code == 200
                    assert len(by_dest.json()) == 1

                    compared = await client.post(
                        "/api/v1/vision/compare",
                        headers={"Authorization": f"Bearer {token}"},
                        json={"sourceMediaId": str(media_a), "targetMediaId": str(media_b)},
                    )
                    assert compared.status_code == 200
                    assert compared.json()["sameLocationLikely"] is False
            finally:
                await repository.close()
    finally:
        await grpc_server.stop(0)
