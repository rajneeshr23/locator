from datetime import datetime, timezone
import json
from uuid import uuid4

from fastapi.testclient import TestClient
import httpx
import pytest

from vision_ai.clients.media_grpc_client import MediaDownloadMetadata, MediaFetchError
from vision_ai.config import VisionSettings
from vision_ai.cv.analyzer import compare_image_bytes, decode_image_in_memory, extract_cv_features
from vision_ai.main import create_app
from vision_ai.ocr.engine import LightweightSignboardOcrEngine
from vision_ai.pipeline.processor import InMemoryEventPublisher, VisionPipelineService
from vision_ai.providers.vision_provider import (
    MockVisionProvider,
    OpenAiCompatibleVisionProvider,
    VisionProviderError,
)
from vision_ai.repository import InMemoryVisionRepository

from tests.conftest import (
    build_schema_validator,
    make_dark_blank_png,
    make_signboard_png,
    mint_access_token,
)


class StubMediaClient:
    def __init__(self, images_by_id: dict[str, bytes], *, fail_attempts: int = 0, always_fail: bool = False) -> None:
        self._images = images_by_id
        self._fail_attempts = fail_attempts
        self._always_fail = always_fail
        self.grpc_calls = 0

    async def get_download_metadata(self, media_id, requester_id=None) -> MediaDownloadMetadata:
        self.grpc_calls += 1
        if self._always_fail or self.grpc_calls <= self._fail_attempts:
            raise MediaFetchError("Simulated transient gRPC outage", retryable=True)
        return MediaDownloadMetadata(
            media_id=media_id,
            storage_key=f"media/entrance/2026/12/{media_id}.png",
            content_type="image/png",
            signed_download_url=f"http://minio.local/signed/{media_id}",
            expires_at_iso=datetime.now(timezone.utc).isoformat(),
            description="Gate 2 beside Tower B security cabin",
        )

    async def stream_image_bytes(self, signed_download_url: str) -> bytes:
        media_id = signed_download_url.rsplit("/", 1)[-1]
        return self._images[media_id]


def test_opencv_features_and_quality_warning():
    img_bytes = make_signboard_png(blue_tint=True)
    bgr = decode_image_in_memory(img_bytes)
    features = extract_cv_features(bgr)
    assert features.widthPx == 320
    assert features.heightPx == 200
    assert features.dominantColorName == "blue"
    assert features.hasSignboardRegion is True
    assert features.qualityWarning is None

    dark_bgr = decode_image_in_memory(make_dark_blank_png())
    dark_features = extract_cv_features(dark_bgr)
    assert dark_features.dominantColorName == "dark"
    assert dark_features.qualityWarning is not None


def test_visual_similarity_comparison():
    gate_blue = make_signboard_png(blue_tint=True)
    gate_green = make_signboard_png(blue_tint=False)
    dark_blank = make_dark_blank_png()

    same_score, same_likely, same_breakdown, _ = compare_image_bytes(gate_blue, gate_blue)
    assert same_score >= 0.98
    assert same_likely is True
    assert same_breakdown.dhashSimilarity == 1.0

    diff_score, diff_likely, _, _ = compare_image_bytes(gate_blue, dark_blank)
    assert diff_score < 0.72
    assert diff_likely is False

    tinted_score, _, _, _ = compare_image_bytes(gate_blue, gate_green)
    assert tinted_score < same_score


async def test_ocr_and_mock_provider_structured_output():
    img_bytes = make_signboard_png(blue_tint=True)
    bgr = decode_image_in_memory(img_bytes)
    features = extract_cv_features(bgr)
    ocr = LightweightSignboardOcrEngine().extract_text(bgr, hint="Gate 2 beside Tower B lobby")

    assert "GATE 2" in ocr.gateOrTowerTokens
    assert "TOWER B" in ocr.gateOrTowerTokens

    output = await MockVisionProvider().analyze(
        image_bytes=img_bytes,
        content_type="image/png",
        category="ENTRANCE",
        cv_features=features,
        ocr_result=ocr,
        description_hint="Blue security gatehouse",
    )
    assert output.provider == "mock"
    assert "GATE 2" in output.detectedText
    assert any(clue.cueType == "GATE_NUMBER" for clue in output.navigationClues)
    assert 0.0 <= output.confidence <= 1.0


async def test_openai_provider_retries_503_and_validates_pydantic(monkeypatch):
    settings = VisionSettings(
        VISION_DB_ENABLED=False,
        VISION_AI_PROVIDER="openai",
        VISION_AI_API_KEY="test-key-never-logged",
    )
    provider = OpenAiCompatibleVisionProvider(settings)

    valid_json = json.dumps(
        {
            "landmarks": ["North Gatehouse"],
            "detectedText": ["GATE 2"],
            "description": "Blue north entrance gate with security cabin.",
            "suggestedInstruction": "Stop at Gate 2 security cabin on the left.",
            "navigationClues": [
                {
                    "cueType": "GATE_NUMBER",
                    "label": "GATE 2",
                    "confidence": 0.94,
                    "detail": "White signboard above barrier",
                }
            ],
            "confidence": 0.91,
        }
    )

    calls = {"count": 0}

    class FakeAsyncClient:
        def __init__(self, *args, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            return False

        async def post(self, url, headers=None, json=None):
            calls["count"] += 1
            if calls["count"] == 1:
                return httpx.Response(503, text="Upstream busy")
            return httpx.Response(
                200,
                json={"choices": [{"message": {"content": valid_json}}]},
            )

    monkeypatch.setattr("vision_ai.providers.vision_provider.httpx.AsyncClient", FakeAsyncClient)

    img_bytes = make_signboard_png()
    bgr = decode_image_in_memory(img_bytes)
    cv_features = extract_cv_features(bgr)
    ocr = LightweightSignboardOcrEngine().extract_text(bgr, hint="Gate 2")

    with pytest.raises(VisionProviderError) as err:
        await provider.analyze(
            image_bytes=img_bytes,
            content_type="image/png",
            category="ENTRANCE",
            cv_features=cv_features,
            ocr_result=ocr,
        )
    assert err.value.retryable is True

    parsed = await provider.analyze(
        image_bytes=img_bytes,
        content_type="image/png",
        category="ENTRANCE",
        cv_features=cv_features,
        ocr_result=ocr,
    )
    assert parsed.provider == "openai"
    assert parsed.detectedText == ["GATE 2"]


async def test_kafka_pipeline_emits_schema_valid_events_and_is_idempotent():
    media_id = uuid4()
    dest_id = uuid4()
    entrance_id = uuid4()
    event_id = uuid4()
    corr_id = uuid4()

    settings = VisionSettings(VISION_DB_ENABLED=False, VISION_MAX_RETRIES=2, VISION_RETRY_BACKOFF_SECONDS=0.01)
    repo = InMemoryVisionRepository()
    publisher = InMemoryEventPublisher()
    media_client = StubMediaClient({str(media_id): make_signboard_png()}, fail_attempts=1)

    pipeline = VisionPipelineService(
        settings=settings,
        repository=repo,
        media_client=media_client,
        ocr_engine=LightweightSignboardOcrEngine(),
        vision_provider=MockVisionProvider(),
        publisher=publisher,
    )

    incoming = {
        "eventId": str(event_id),
        "eventType": "ReferenceImageUploaded",
        "eventVersion": 1,
        "occurredAt": datetime.now(timezone.utc).isoformat(),
        "aggregateId": str(media_id),
        "correlationId": str(corr_id),
        "payload": {
            "imageId": str(media_id),
            "ownerId": str(uuid4()),
            "destinationId": str(dest_id),
            "entranceId": str(entrance_id),
            "handoverPointId": None,
            "storageKey": f"media/entrance/2026/12/{media_id}.png",
            "contentType": "image/png",
            "uploadedAt": datetime.now(timezone.utc).isoformat(),
        },
    }

    build_schema_validator("reference-image-uploaded.v1.schema.json").validate(incoming)

    result = await pipeline.handle_reference_image_uploaded(incoming)
    assert result is not None
    assert result.status == "COMPLETED"
    assert result.mediaId == media_id
    assert media_client.grpc_calls == 2  # 1 transient failure + 1 retry success
    assert len(publisher.published) == 2

    req_topic, _, req_env = publisher.published[0]
    comp_topic, _, comp_env = publisher.published[1]
    assert req_topic == "locator.vision.analysis-requested.v1"
    assert comp_topic == "locator.vision.analysis-completed.v1"

    build_schema_validator("image-analysis-requested.v1.schema.json").validate(
        json.loads(req_env.model_dump_json())
    )
    build_schema_validator("image-analysis-completed.v1.schema.json").validate(
        json.loads(comp_env.model_dump_json())
    )

    # Replay same eventId: idempotency guard skips processing and publishes zero extra events
    duplicate = await pipeline.handle_reference_image_uploaded(incoming)
    assert duplicate is not None
    assert duplicate.id == result.id
    assert len(publisher.published) == 2
    assert media_client.grpc_calls == 2


async def test_retry_exhaustion_records_dlq_and_publishes_failed_event():
    media_id = uuid4()
    event_id = uuid4()
    settings = VisionSettings(VISION_DB_ENABLED=False, VISION_MAX_RETRIES=2, VISION_RETRY_BACKOFF_SECONDS=0.01)
    repo = InMemoryVisionRepository()
    publisher = InMemoryEventPublisher()
    media_client = StubMediaClient({}, always_fail=True)

    pipeline = VisionPipelineService(
        settings=settings,
        repository=repo,
        media_client=media_client,
        ocr_engine=LightweightSignboardOcrEngine(),
        vision_provider=MockVisionProvider(),
        publisher=publisher,
    )

    incoming = {
        "eventId": str(event_id),
        "eventType": "ReferenceImageUploaded",
        "eventVersion": 1,
        "occurredAt": datetime.now(timezone.utc).isoformat(),
        "aggregateId": str(media_id),
        "correlationId": str(uuid4()),
        "payload": {
            "imageId": str(media_id),
            "ownerId": str(uuid4()),
            "destinationId": str(uuid4()),
            "entranceId": None,
            "handoverPointId": None,
            "storageKey": f"media/entrance/2026/12/{media_id}.png",
            "contentType": "image/png",
            "uploadedAt": datetime.now(timezone.utc).isoformat(),
        },
    }

    failed = await pipeline.handle_reference_image_uploaded(incoming)
    assert failed is not None
    assert failed.status == "FAILED"
    assert media_client.grpc_calls == 2
    assert len(repo.dlq_events) == 1
    assert publisher.published[-1][2].payload.status == "FAILED"


def test_rest_api_jwt_protection_analyze_compare_and_queries(rsa_keypair):
    private_pem, public_pem = rsa_keypair
    media_a = uuid4()
    media_b = uuid4()
    dest_id = uuid4()

    settings = VisionSettings(
        VISION_DB_ENABLED=False,
        VISION_KAFKA_ENABLED=False,
        JWT_PUBLIC_KEY_PEM=public_pem,
    )
    stub_client = StubMediaClient(
        {
            str(media_a): make_signboard_png(blue_tint=True),
            str(media_b): make_dark_blank_png(),
        }
    )
    app = create_app(
        settings=settings,
        repository=InMemoryVisionRepository(),
        media_client=stub_client,
    )
    token = mint_access_token(private_pem)
    refresh_token = mint_access_token(private_pem, token_type="refresh")

    with TestClient(app) as client:
        assert client.get("/health").status_code == 200
        assert client.post("/api/v1/vision/analyze", json={"mediaId": str(media_a)}).status_code == 401
        assert (
            client.post(
                "/api/v1/vision/analyze",
                headers={"Authorization": f"Bearer {refresh_token}"},
                json={"mediaId": str(media_a)},
            ).status_code
            == 401
        )

        analyze_res = client.post(
            "/api/v1/vision/analyze",
            headers={"Authorization": f"Bearer {token}"},
            json={
                "mediaId": str(media_a),
                "destinationId": str(dest_id),
                "category": "ENTRANCE",
                "descriptionHint": "Blue Gate 2 near Tower B",
            },
        )
        assert analyze_res.status_code == 200
        body = analyze_res.json()
        assert body["status"] == "COMPLETED"
        assert body["provider"] == "mock"
        assert "GATE 2" in body["detectedText"]

        by_media = client.get(
            f"/api/v1/vision/analyses/{media_a}",
            headers={"Authorization": f"Bearer {token}"},
        )
        assert by_media.status_code == 200
        assert by_media.json()["mediaId"] == str(media_a)

        by_dest = client.get(
            f"/api/v1/vision/analyses/by-destination/{dest_id}",
            headers={"Authorization": f"Bearer {token}"},
        )
        assert by_dest.status_code == 200
        assert len(by_dest.json()) == 1

        compare_res = client.post(
            "/api/v1/vision/compare",
            headers={"Authorization": f"Bearer {token}"},
            json={"sourceMediaId": str(media_a), "targetMediaId": str(media_b)},
        )
        assert compare_res.status_code == 200
        comp_body = compare_res.json()
        assert 0.0 <= comp_body["similarityScore"] <= 1.0
        assert comp_body["sameLocationLikely"] is False


def test_escaped_pem_newlines_and_non_uuid_correlation_id_header(rsa_keypair):
    private_pem, public_pem = rsa_keypair
    media_id = uuid4()
    dest_id = uuid4()
    settings = VisionSettings(
        VISION_DB_ENABLED=False,
        VISION_KAFKA_ENABLED=False,
        JWT_PUBLIC_KEY_PEM=public_pem.replace("\n", "\\n"),
    )
    app = create_app(
        settings=settings,
        repository=InMemoryVisionRepository(),
        media_client=StubMediaClient({str(media_id): make_signboard_png(blue_tint=True)}),
    )
    token = mint_access_token(private_pem)
    with TestClient(app) as client:
        res = client.post(
            "/api/v1/vision/analyze",
            headers={
                "Authorization": f"Bearer {token}",
                "X-Correlation-Id": f"{uuid4()}#42",
            },
            json={
                "mediaId": str(media_id),
                "destinationId": str(dest_id),
                "category": "ENTRANCE",
                "descriptionHint": "Gate 2 beside Tower B",
            },
        )
        assert res.status_code == 200
        assert res.json()["status"] == "COMPLETED"
