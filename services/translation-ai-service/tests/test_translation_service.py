import asyncio
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import uuid4

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from fastapi.testclient import TestClient
import grpc
import jwt
import pytest

from locator_common import LocatorError
from translation_ai.config import TranslationSettings
from translation_ai.entity_preserver import EntityPreserver
from translation_ai.grpc_server import TranslationGrpcServer
from translation_ai.grpc_stubs import translation_service_pb2, translation_service_pb2_grpc
from translation_ai.main import create_app
from translation_ai.providers import (
    MockTranslationProvider,
    ProviderTransientError,
    ProviderUnavailableError,
)
from translation_ai.service import TranslationApplicationService


@pytest.fixture(scope="module")
def rsa_keys() -> tuple[str, str]:
    private_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    private_pem = private_key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    ).decode("utf-8")
    public_pem = private_key.public_key().public_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    ).decode("utf-8")
    return private_pem, public_pem


def make_access_token(private_pem: str, *, role: str = "DELIVERY_PARTNER", expired: bool = False) -> str:
    now = datetime.now(timezone.utc)
    exp = now - timedelta(minutes=5) if expired else now + timedelta(minutes=15)
    return jwt.encode(
        {
            "sub": str(uuid4()),
            "iss": "locator-identity",
            "role": role,
            "token_type": "access",
            "iat": int(now.timestamp()),
            "exp": int(exp.timestamp()),
        },
        private_pem,
        algorithm="RS256",
    )


def build_settings(public_pem: str, **overrides) -> TranslationSettings:
    params = {
        "TRANSLATION_AI_PROVIDER": "mock",
        "TRANSLATION_GRPC_ENABLED": False,
        "TRANSLATION_AI_TIMEOUT_SECONDS": 2.0,
        "TRANSLATION_RETRY_BACKOFF_SECONDS": 0.01,
        "JWT_ISSUER": "locator-identity",
        "JWT_PUBLIC_KEY_PEM": public_pem,
    }
    params.update(overrides)
    return TranslationSettings(**params)


def test_entity_preserver_protects_structural_and_numeric_entities():
    preserver = EntityPreserver()
    text = (
        "Please meet at Gate 3 near Green Residency Tower B Flat 402, "
        "2nd floor, 50m from Majestic Central with OTP 4821."
    )
    protected = preserver.mask(text)
    for expected in [
        "Gate 3",
        "Green Residency",
        "Tower B",
        "Flat 402",
        "2nd floor",
        "50m",
        "Majestic Central",
        "OTP 4821",
    ]:
        assert expected in protected.protected_entities
        assert expected not in protected.masked_text

    restored = preserver.restore_and_verify(protected.masked_text, protected)
    assert restored == text


def test_rest_requires_valid_rs256_jwt_and_rejects_expired_tokens(rsa_keys):
    private_pem, public_pem = rsa_keys
    app = create_app(settings=build_settings(public_pem))
    with TestClient(app) as client:
        assert client.get("/health").status_code == 200
        assert client.post("/api/v1/translations/detect", json={"text": "Gate 3"}).status_code == 401

        expired = make_access_token(private_pem, expired=True)
        resp_expired = client.post(
            "/api/v1/translations/detect",
            headers={"Authorization": f"Bearer {expired}"},
            json={"text": "Gate 3"},
        )
        assert resp_expired.status_code == 401

        valid = make_access_token(private_pem)
        resp_ok = client.post(
            "/api/v1/translations/detect",
            headers={"Authorization": f"Bearer {valid}"},
            json={"text": "मैं Gate 3 पर हूँ"},
        )
        assert resp_ok.status_code == 200
        assert resp_ok.json()["language"] == "hi"


@pytest.mark.parametrize(
    ("source_lang", "target_lang", "text"),
    [
        ("en", "hi", "I have arrived at Gate 3 Green Residency Flat 402 OTP 4821"),
        ("hi", "en", "मैं पहुँच गया हूँ Gate 3 Green Residency Tower B"),
        ("hi", "ta", "कृपया मिलें Gate 3 Majestic Central 50m"),
        ("ta", "hi", "நான் வந்துவிட்டேன் Gate 3 Tower B Flat 402"),
        ("te", "en", "నేను చేరుకున్నాను Gate 3 Green Residency"),
        ("en", "te", "Please meet at Gate 3 2nd floor Tower B"),
        ("kn", "hi", "ನಾನು ತಲುಪಿದ್ದೇನೆ Gate 3 Majestic Central"),
        ("hi", "kn", "पार्सल सिक्योरिटी केबिन पर छोड़ दें Gate 3 Flat 402"),
        ("mr", "en", "मी पोहोचलो आहे Gate 3 Green Residency 50m"),
        ("en", "mr", "Gate is closed at Tower B OTP 4821"),
    ],
)
def test_translation_pairs_strictly_preserve_entities(rsa_keys, source_lang, target_lang, text):
    private_pem, public_pem = rsa_keys
    token = make_access_token(private_pem)
    app = create_app(settings=build_settings(public_pem))
    with TestClient(app) as client:
        resp = client.post(
            "/api/v1/translations/text",
            headers={"Authorization": f"Bearer {token}"},
            json={
                "text": text,
                "sourceLanguage": source_lang,
                "targetLanguage": target_lang,
            },
        )
        assert resp.status_code == 200
        data = resp.json()
        assert data["detectedSourceLanguage"] == source_lang
        assert data["targetLanguage"] == target_lang
        for entity in data["preservedEntities"]:
            assert entity in data["translatedText"]


def test_hinglish_and_tanglish_code_switching_detection_and_translation(rsa_keys):
    private_pem, public_pem = rsa_keys
    token = make_access_token(private_pem)
    app = create_app(settings=build_settings(public_pem))
    with TestClient(app) as client:
        hinglish_detect = client.post(
            "/api/v1/translations/detect",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "Bhaiya Gate 3 pe aaya hu Tower B"},
        )
        assert hinglish_detect.status_code == 200
        assert hinglish_detect.json()["language"] == "hi"
        assert hinglish_detect.json()["codeSwitching"] is True
        assert hinglish_detect.json()["dialectHint"] == "hinglish"

        hinglish_translate = client.post(
            "/api/v1/translations/text",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "Bhaiya Gate 3 pe aaya hu Flat 402", "targetLanguage": "en"},
        )
        assert hinglish_translate.status_code == 200
        h_body = hinglish_translate.json()
        assert h_body["codeSwitchingDetected"] is True
        assert "Gate 3" in h_body["translatedText"]
        assert "Flat 402" in h_body["translatedText"]

        tanglish_detect = client.post(
            "/api/v1/translations/detect",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "Gate 3 kitta vanthuten annachi iruken"},
        )
        assert tanglish_detect.status_code == 200
        assert tanglish_detect.json()["language"] == "ta"
        assert tanglish_detect.json()["codeSwitching"] is True
        assert tanglish_detect.json()["dialectHint"] == "tanglish"


def test_unsupported_language_and_localized_templates(rsa_keys):
    private_pem, public_pem = rsa_keys
    token = make_access_token(private_pem)
    app = create_app(settings=build_settings(public_pem))
    with TestClient(app) as client:
        bad = client.post(
            "/api/v1/translations/text",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "Hello", "targetLanguage": "fr"},
        )
        assert bad.status_code == 400
        assert bad.json()["errorCode"] == "UNSUPPORTED_LANGUAGE"

        tmpl = client.get(
            "/api/v1/translations/templates",
            headers={"Authorization": f"Bearer {token}"},
            params={"language": "hi", "landmark": "Green Residency", "gate_number": "Gate 3"},
        )
        assert tmpl.status_code == 200
        payload = tmpl.json()
        assert payload["language"] == "hi"
        by_key = {item["key"]: item for item in payload["templates"]}
        assert "Green Residency" in by_key["arrived_at_landmark"]["renderedText"]
        assert "Gate 3" in by_key["security_cabin_handover"]["renderedText"]


def test_in_memory_speech_endpoints_and_structured_fallback_on_timeout_or_outage(rsa_keys, tmp_path: Path):
    private_pem, public_pem = rsa_keys
    token = make_access_token(private_pem)

    # Normal mock mode: works purely in-memory
    app = create_app(settings=build_settings(public_pem))
    with TestClient(app) as client:
        stt = client.post(
            "/api/v1/translations/speech-to-text",
            headers={"Authorization": f"Bearer {token}"},
            files={"audio": ("clip.wav", b"MOCK_SPEECH:hi:Please meet at Gate 3 Flat 402", "audio/wav")},
        )
        assert stt.status_code == 200
        assert stt.json()["textFallbackRequired"] is False
        assert "Gate 3" in stt.json()["transcript"]

        st_trans = client.post(
            "/api/v1/translations/speech-translate",
            headers={"Authorization": f"Bearer {token}"},
            files={"audio": ("clip.wav", b"MOCK_SPEECH:en:I have arrived at Gate 3 Green Residency", "audio/wav")},
            data={"targetLanguage": "hi"},
        )
        assert st_trans.status_code == 200
        assert st_trans.json()["textFallbackRequired"] is False
        assert "Gate 3" in st_trans.json()["translatedText"]
        assert "Green Residency" in st_trans.json()["translatedText"]

        tts = client.post(
            "/api/v1/translations/text-to-speech",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "Gate 3", "language": "en"},
        )
        assert tts.status_code == 200
        assert tts.json()["textFallbackRequired"] is False
        assert tts.json()["mimeType"] == "audio/wav"
        assert len(tts.json()["audioBase64"]) > 20
        assert list(tmp_path.iterdir()) == []

    # Outage / timeout provider -> structured textFallbackRequired signal
    class FailingVoiceProvider(MockTranslationProvider):
        async def speech_to_text(self, audio_bytes: bytes, content_type: str, source_language: str | None):
            await asyncio.sleep(0.25)
            raise ProviderUnavailableError("offline")

        async def text_to_speech(self, text: str, language: str, voice_gender: str | None = None):
            raise ProviderUnavailableError("tts offline")

    degraded_app = create_app(
        settings=build_settings(public_pem, TRANSLATION_AI_TIMEOUT_SECONDS=0.05),
        provider=FailingVoiceProvider(),
    )
    with TestClient(degraded_app) as client:
        st_timeout = client.post(
            "/api/v1/translations/speech-translate",
            headers={"Authorization": f"Bearer {token}"},
            files={"audio": ("clip.wav", b"RIFF0000WAVE", "audio/wav")},
            data={"targetLanguage": "hi"},
        )
        assert st_timeout.status_code == 200
        assert st_timeout.json()["textFallbackRequired"] is True
        assert "timed out" in st_timeout.json()["fallbackReason"].lower()

        tts_outage = client.post(
            "/api/v1/translations/text-to-speech",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "Gate 3", "language": "hi"},
        )
        assert tts_outage.status_code == 200
        assert tts_outage.json()["textFallbackRequired"] is True


@pytest.mark.asyncio
async def test_delayed_provider_retries_and_timeout_handling(rsa_keys):
    _, public_pem = rsa_keys

    class FlakyThenSuccessProvider(MockTranslationProvider):
        def __init__(self) -> None:
            self.calls = 0

        async def translate_masked_text(self, masked_text: str, source_language: str, target_language: str) -> str:
            self.calls += 1
            if self.calls == 1:
                raise ProviderTransientError("temporary upstream blip")
            return await super().translate_masked_text(masked_text, source_language, target_language)

    settings = build_settings(public_pem, TRANSLATION_MAX_RETRIES=2, TRANSLATION_AI_TIMEOUT_SECONDS=0.1)
    svc = TranslationApplicationService(settings=settings, provider=FlakyThenSuccessProvider())
    ok = await svc.translate_text(
        text="I have arrived at Gate 3",
        source_language="en",
        target_language="hi",
    )
    assert "Gate 3" in ok.translatedText

    class AlwaysSlowProvider(MockTranslationProvider):
        async def translate_masked_text(self, masked_text: str, source_language: str, target_language: str) -> str:
            await asyncio.sleep(0.25)
            return masked_text

    slow_svc = TranslationApplicationService(
        settings=build_settings(public_pem, TRANSLATION_MAX_RETRIES=1, TRANSLATION_AI_TIMEOUT_SECONDS=0.05),
        provider=AlwaysSlowProvider(),
    )
    with pytest.raises(LocatorError) as exc_info:
        await slow_svc.translate_text(text="Gate 3", source_language="en", target_language="hi")
    assert exc_info.value.status == 504


@pytest.mark.asyncio
async def test_grpc_translation_service_preserves_entities_end_to_end(rsa_keys):
    _, public_pem = rsa_keys
    settings = build_settings(public_pem, TRANSLATION_GRPC_ENABLED=True, TRANSLATION_GRPC_PORT=0)
    svc = TranslationApplicationService(settings=settings, provider=MockTranslationProvider())
    server = TranslationGrpcServer(0, svc)
    await server.start()
    try:
        assert server.bound_port is not None
        async with grpc.aio.insecure_channel(f"127.0.0.1:{server.bound_port}") as channel:
            stub = translation_service_pb2_grpc.TranslationServiceStub(channel)
            resp = await stub.TranslateText(
                translation_service_pb2.TranslateTextRequest(
                    text="Please meet at Gate 3 Tower B Flat 402",
                    source_language="en",
                    target_language="hi",
                    correlation_id=str(uuid4()),
                )
            )
            assert "Gate 3" in resp.translated_text
            assert "Tower B" in resp.translated_text
            assert "Flat 402" in resp.translated_text
            assert resp.target_language == "hi"
            assert resp.provider == "mock"
    finally:
        await server.stop()


def test_escaped_pem_newlines_lowercase_entities_and_indic_suffix_restoration(rsa_keys):
    private_pem, public_pem = rsa_keys
    escaped_pem = public_pem.replace("\n", "\\n")
    token = make_access_token(private_pem)
    app = create_app(settings=build_settings(escaped_pem))
    with TestClient(app) as client:
        resp = client.post(
            "/api/v1/translations/text",
            headers={"Authorization": f"Bearer {token}"},
            json={"text": "meet at gate 3 flat 402", "sourceLanguage": "en", "targetLanguage": "hi"},
        )
        assert resp.status_code == 200
        body = resp.json()
        assert "gate 3" in body["translatedText"]
        assert "flat 402" in body["translatedText"]

    preserver = EntityPreserver()
    protected = preserver.mask("कृपया Gate 3 मिलें")
    restored = preserver.restore_and_verify("__LOC_ENT_0__में मिलें", protected)
    assert "Gate 3" in restored
