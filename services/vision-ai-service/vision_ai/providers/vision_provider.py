from abc import ABC, abstractmethod
import base64
import json

import httpx
from pydantic import ValidationError

from vision_ai.config import VisionSettings
from vision_ai.models import (
    MediaCategory,
    NavigationClue,
    OcrExtractionResult,
    OpenCvFeatures,
    VisionProviderOutput,
)


class VisionProviderError(Exception):
    def __init__(self, message: str, *, retryable: bool) -> None:
        super().__init__(message)
        self.retryable = retryable


class VisionProvider(ABC):
    provider_name: str

    @abstractmethod
    async def analyze(
        self,
        *,
        image_bytes: bytes,
        content_type: str,
        category: MediaCategory,
        cv_features: OpenCvFeatures,
        ocr_result: OcrExtractionResult,
        description_hint: str | None = None,
    ) -> VisionProviderOutput:
        raise NotImplementedError


class MockVisionProvider(VisionProvider):
    """Deterministic offline provider using OpenCV cues and OCR tokens."""

    provider_name = "mock"

    async def analyze(
        self,
        *,
        image_bytes: bytes,
        content_type: str,
        category: MediaCategory,
        cv_features: OpenCvFeatures,
        ocr_result: OcrExtractionResult,
        description_hint: str | None = None,
    ) -> VisionProviderOutput:
        detected_text = list(
            dict.fromkeys([*ocr_result.gateOrTowerTokens, *ocr_result.detectedLines])
        )
        clues: list[NavigationClue] = []
        landmarks: list[str] = []

        for token in ocr_result.gateOrTowerTokens:
            upper = token.upper()
            cue_type = "GATE_NUMBER" if "GATE" in upper or "ENTRANCE" in upper else "TOWER_MARKER"
            clues.append(
                NavigationClue(
                    cueType=cue_type,
                    label=token,
                    confidence=0.92,
                    detail="Extracted from visible signboard/entrance text cues",
                )
            )
            landmarks.append(token)

        if cv_features.hasSignboardRegion:
            landmarks.append(f"{cv_features.dominantColorName} signboard")
            clues.append(
                NavigationClue(
                    cueType="SIGNBOARD",
                    label=f"Visible {cv_features.dominantColorName} signage panel",
                    confidence=0.86,
                    detail=f"{cv_features.signboardCandidateCount} high-contrast signboard region(s) detected",
                )
            )

        category_landmark = {
            "ENTRANCE": "Entry gatehouse facade",
            "HANDOVER_POINT": "Marked parcel handover bay",
            "LANDMARK": "Approach landmark structure",
            "DELIVERY_PROOF": "Handover point backdrop",
        }[category]
        landmarks.append(category_landmark)

        if category == "HANDOVER_POINT":
            clues.append(
                NavigationClue(
                    cueType="HANDOVER_SPOT",
                    label="Security cabin or lobby handover point",
                    confidence=0.85,
                    detail="Designated parcel drop zone near primary approach",
                )
            )
        else:
            clues.append(
                NavigationClue(
                    cueType="ACCESS_PATH",
                    label="Clear pedestrian/two-wheeler gate approach",
                    confidence=0.81 if cv_features.edgeDensity >= 0.02 else 0.72,
                    detail=f"Edge density {cv_features.edgeDensity:.3f} with {cv_features.dominantColorName} exterior tones",
                )
            )

        token_phrase = f" marked {', '.join(ocr_result.gateOrTowerTokens[:2])}" if ocr_result.gateOrTowerTokens else ""
        hint_phrase = f" ({description_hint.strip()})" if description_hint and description_hint.strip() else ""
        description = (
            f"{category.replace('_', ' ').title()} reference view{token_phrase} featuring "
            f"{cv_features.dominantColorName} structural tones and "
            f"{'visible signboard panels' if cv_features.hasSignboardRegion else 'an open access facade'}"
            f"{hint_phrase}."
        )
        suggested_instruction = (
            f"Approach the {cv_features.dominantColorName} {category.lower().replace('_', ' ')}"
            f"{token_phrase} shown in the reference photo"
            f"{' and wait at the handover zone.' if category == 'HANDOVER_POINT' else ' for access confirmation.'}"
        )

        base_confidence = 0.88 if ocr_result.gateOrTowerTokens or cv_features.hasSignboardRegion else 0.76
        if cv_features.qualityWarning:
            base_confidence = max(0.52, base_confidence - 0.14)

        return VisionProviderOutput.model_validate(
            {
                "provider": self.provider_name,
                "landmarks": list(dict.fromkeys(landmarks)),
                "detectedText": detected_text,
                "description": description[:600],
                "suggestedInstruction": suggested_instruction[:400],
                "navigationClues": [c.model_dump() for c in clues],
                "confidence": round(base_confidence, 3),
            }
        )


class OpenAiCompatibleVisionProvider(VisionProvider):
    """Calls an OpenAI-compatible multimodal chat completions endpoint without facial recognition."""

    provider_name = "openai"

    def __init__(self, settings: VisionSettings) -> None:
        self._settings = settings
        if not settings.vision_ai_api_key.strip():
            raise VisionProviderError(
                "VISION_AI_API_KEY must be set when VISION_AI_PROVIDER is configured for live inference",
                retryable=False,
            )

    async def analyze(
        self,
        *,
        image_bytes: bytes,
        content_type: str,
        category: MediaCategory,
        cv_features: OpenCvFeatures,
        ocr_result: OcrExtractionResult,
        description_hint: str | None = None,
    ) -> VisionProviderOutput:
        b64_image = base64.b64encode(image_bytes).decode("ascii")
        system_prompt = (
            "You analyze last-mile delivery photographs (building entrances, signboards, landmarks, handover zones). "
            "NEVER perform facial recognition or identify individuals or license plates. "
            "Return strict JSON matching keys: provider, landmarks (list[str]), detectedText (list[str]), "
            "description (str), suggestedInstruction (str), navigationClues (list[{cueType, label, confidence, detail}]), "
            "confidence (float 0..1). Valid cueType values: SIGNBOARD, GATE_NUMBER, TOWER_MARKER, LANDMARK, ACCESS_PATH, HANDOVER_SPOT."
        )
        user_context = (
            f"Category={category}; OCR lines={ocr_result.detectedLines}; "
            f"OpenCV={cv_features.model_dump_json()}; Hint={description_hint or 'none'}"
        )
        payload = {
            "model": self._settings.vision_ai_model,
            "temperature": 0.1,
            "response_format": {"type": "json_object"},
            "messages": [
                {"role": "system", "content": system_prompt},
                {
                    "role": "user",
                    "content": [
                        {"type": "text", "text": user_context},
                        {
                            "type": "image_url",
                            "image_url": {"url": f"data:{content_type};base64,{b64_image}"},
                        },
                    ],
                },
            ],
        }
        headers = {
            "Authorization": f"Bearer {self._settings.vision_ai_api_key}",
            "Content-Type": "application/json",
        }

        try:
            async with httpx.AsyncClient(timeout=self._settings.vision_ai_timeout_seconds) as client:
                response = await client.post(self._settings.vision_ai_endpoint, headers=headers, json=payload)
        except (httpx.TimeoutException, httpx.TransportError) as exc:
            raise VisionProviderError(f"Transient Vision API transport failure: {exc}", retryable=True) from exc

        if response.status_code in {408, 429} or response.status_code >= 500:
            raise VisionProviderError(
                f"Vision API temporary error (HTTP {response.status_code})",
                retryable=True,
            )
        if response.status_code >= 400:
            raise VisionProviderError(
                f"Vision API rejected request (HTTP {response.status_code})",
                retryable=False,
            )

        try:
            raw_body = response.json()
            content = raw_body["choices"][0]["message"]["content"]
            parsed = json.loads(content) if isinstance(content, str) else content
            parsed["provider"] = self.provider_name
            return VisionProviderOutput.model_validate(parsed)
        except (KeyError, IndexError, TypeError, json.JSONDecodeError, ValidationError) as exc:
            raise VisionProviderError(f"Vision API output failed Pydantic validation: {exc}", retryable=False) from exc


def build_vision_provider(settings: VisionSettings) -> VisionProvider:
    mode = (settings.vision_ai_provider or "mock").strip().lower()
    if mode in {"", "mock"}:
        return MockVisionProvider()
    if mode in {"openai", "http", "openai-compatible"}:
        return OpenAiCompatibleVisionProvider(settings)
    raise ValueError(f"Unsupported VISION_AI_PROVIDER: {settings.vision_ai_provider}")
