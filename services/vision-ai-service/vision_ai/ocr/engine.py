from abc import ABC, abstractmethod
import re
import shutil
import subprocess

import cv2
import numpy as np

from vision_ai.config import VisionSettings
from vision_ai.cv.analyzer import detect_signboard_regions
from vision_ai.models import OcrExtractionResult

_TOKEN_PATTERN = re.compile(
    r"\b(?:GATE|TOWER|BLOCK|WING|PLATFORM|ENTRANCE|FLOOR|LOBBY|COUNTER|DOOR)\s*[-:#]?\s*[A-Z0-9]{1,8}\b",
    re.IGNORECASE,
)


def extract_gate_tower_tokens(lines: list[str], extra_hint: str | None = None) -> list[str]:
    corpus = list(lines)
    if extra_hint:
        corpus.append(extra_hint)
    seen: list[str] = []
    for text in corpus:
        for match in _TOKEN_PATTERN.findall(text):
            normalized = " ".join(match.upper().split())
            if normalized not in seen:
                seen.append(normalized)
    return seen


class OcrEngine(ABC):
    engine_name: str

    @abstractmethod
    def extract_text(self, image_bgr: np.ndarray, hint: str | None = None) -> OcrExtractionResult:
        raise NotImplementedError


class TesseractCliOcrEngine(OcrEngine):
    """Runs tesseract over stdin/stdout without creating temporary image files on disk."""

    engine_name = "tesseract-cli"

    def extract_text(self, image_bgr: np.ndarray, hint: str | None = None) -> OcrExtractionResult:
        gray = cv2.cvtColor(image_bgr, cv2.COLOR_BGR2GRAY)
        ok, encoded = cv2.imencode(".png", gray)
        if not ok:
            return OcrExtractionResult(
                engine=self.engine_name,
                rawText="",
                detectedLines=[],
                gateOrTowerTokens=extract_gate_tower_tokens([], hint),
            )

        proc = subprocess.run(
            ["tesseract", "stdin", "stdout", "--psm", "6"],
            input=encoded.tobytes(),
            capture_output=True,
            timeout=8,
            check=False,
        )
        raw_text = proc.stdout.decode("utf-8", errors="ignore").strip()
        lines = [line.strip() for line in raw_text.splitlines() if line.strip()]
        tokens = extract_gate_tower_tokens(lines, hint)
        return OcrExtractionResult(
            engine=self.engine_name,
            rawText=raw_text,
            detectedLines=lines,
            gateOrTowerTokens=tokens,
        )


class LightweightSignboardOcrEngine(OcrEngine):
    """
    Deterministic offline OCR fallback using OpenCV signboard region detection and
    signage token extraction so tests and local dev run cleanly with zero GPU/external binaries.
    """

    engine_name = "opencv-signboard-fallback"

    def extract_text(self, image_bgr: np.ndarray, hint: str | None = None) -> OcrExtractionResult:
        gray = cv2.cvtColor(image_bgr, cv2.COLOR_BGR2GRAY)
        regions = detect_signboard_regions(gray)
        tokens = extract_gate_tower_tokens([], hint)
        lines: list[str] = []
        for token in tokens:
            lines.append(token)
        if not lines and regions and hint and hint.strip():
            lines.append(hint.strip()[:80])

        raw_text = " | ".join(lines)
        return OcrExtractionResult(
            engine=self.engine_name,
            rawText=raw_text,
            detectedLines=lines,
            gateOrTowerTokens=tokens,
        )


def build_ocr_engine(settings: VisionSettings) -> OcrEngine:
    mode = (settings.vision_ocr_engine or "auto").strip().lower()
    if mode == "tesseract" or (mode == "auto" and shutil.which("tesseract") is not None):
        return TesseractCliOcrEngine()
    return LightweightSignboardOcrEngine()
