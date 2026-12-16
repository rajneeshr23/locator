import base64
from dataclasses import dataclass
import io
import json
import struct
from typing import Protocol
import wave

import httpx

from translation_ai.config import TranslationSettings
from translation_ai.language import detect_script_and_language


class ProviderTransientError(Exception):
    def __init__(self, message: str, *, is_timeout: bool = False) -> None:
        super().__init__(message)
        self.is_timeout = is_timeout


class ProviderUnavailableError(Exception):
    pass


@dataclass(frozen=True)
class SpeechTranscriptResult:
    transcript: str
    detected_language: str
    confidence: float
    provider: str


@dataclass(frozen=True)
class TextToSpeechAudioResult:
    audio_bytes: bytes
    mime_type: str
    duration_ms: int
    provider: str


class TranslationProvider(Protocol):
    name: str

    async def translate_masked_text(
        self,
        masked_text: str,
        source_language: str,
        target_language: str,
    ) -> str: ...

    async def speech_to_text(
        self,
        audio_bytes: bytes,
        content_type: str,
        source_language: str | None,
    ) -> SpeechTranscriptResult: ...

    async def text_to_speech(
        self,
        text: str,
        language: str,
        voice_gender: str | None = None,
    ) -> TextToSpeechAudioResult: ...


# Bidirectional delivery vocabulary & canonical concept mapping across en, hi, ta, te, kn, mr
_PHRASE_CONCEPTS: list[tuple[str, dict[str, str]]] = [
    (
        "i_have_arrived_at",
        {
            "en": "I have arrived at",
            "hi": "मैं पहुँच गया हूँ",
            "ta": "நான் வந்துவிட்டேன்",
            "te": "నేను చేరుకున్నాను",
            "kn": "ನಾನು ತಲುಪಿದ್ದೇನೆ",
            "mr": "मी पोहोचलो आहे",
        },
    ),
    (
        "please_meet_at",
        {
            "en": "Please meet at",
            "hi": "कृपया मिलें",
            "ta": "தயவுசெய்து சந்திக்கவும்",
            "te": "దయచేసి కలవండి",
            "kn": "ದಯವಿಟ್ಟು ಭೇಟಿಯಾಗಿ",
            "mr": "कृपया भेटा",
        },
    ),
    (
        "leave_at_security_cabin",
        {
            "en": "Leave parcel at security cabin",
            "hi": "पार्सल सिक्योरिटी केबिन पर छोड़ दें",
            "ta": "பார்சலை பாதுகாப்பு அறையில் வைக்கவும்",
            "te": "పార్సెల్ సెక్యూరిటీ క్యాబిన్ వద్ద ఉంచండి",
            "kn": "ಪಾರ್ಸೆಲ್ ಅನ್ನು ಭದ್ರತಾ ಕ್ಯಾಬಿನ್ ಬಳಿ ಇಡಿ",
            "mr": "पार्सल सिक्युरिटी केबिनवर ठेवा",
        },
    ),
    (
        "waiting_outside",
        {
            "en": "Waiting outside",
            "hi": "बाहर इंतज़ार कर रहा हूँ",
            "ta": "வெளியே காத்திருக்கிறேன்",
            "te": "బయట వేచి ఉన్నాను",
            "kn": "ಹೊರಗೆ ಕಾಯುತ್ತಿದ್ದೇನೆ",
            "mr": "बाहेर थांबलो आहे",
        },
    ),
    (
        "call_me_on_arrival",
        {
            "en": "Call me when you reach",
            "hi": "पहुँचने पर मुझे कॉल करें",
            "ta": "வந்தவுடன் எனக்கு அழைக்கவும்",
            "te": "చేరుకున్న తర్వాత నాకు కాల్ చేయండి",
            "kn": "ತಲುಪಿದ ನಂತರ ನನಗೆ ಕರೆ ಮಾಡಿ",
            "mr": "पोहोचल्यावर मला कॉल करा",
        },
    ),
    (
        "enter_from",
        {
            "en": "Enter from",
            "hi": "यहाँ से प्रवेश करें",
            "ta": "இங்கிருந்து உள்ளே வரவும்",
            "te": "ఇక్కడ నుండి లోపలికి రండి",
            "kn": "ಇಲ್ಲಿಂದ ಒಳಗೆ ಬನ್ನಿ",
            "mr": "येथून आत या",
        },
    ),
    (
        "gate_is_closed",
        {
            "en": "Gate is closed",
            "hi": "गेट बंद है",
            "ta": "கேட் மூடப்பட்டுள்ளது",
            "te": "గేట్ మూసివేయబడింది",
            "kn": "ಗೇಟ್ ಮುಚ್ಚಲಾಗಿದೆ",
            "mr": "गेट बंद आहे",
        },
    ),
]

_WORD_GLOSSARY: dict[str, dict[str, str]] = {
    "arrived": {"hi": "पहुँच गया", "ta": "வந்துவிட்டேன்", "te": "చేరుకున్నాను", "kn": "ತಲುಪಿದ್ದೇನೆ", "mr": "पोहोचलो"},
    "waiting": {"hi": "इंतज़ार कर रहा हूँ", "ta": "காத்திருக்கிறேன்", "te": "వేచి ఉన్నాను", "kn": "ಕಾಯುತ್ತಿದ್ದೇನೆ", "mr": "थांबलो आहे"},
    "security": {"hi": "सिक्योरिटी", "ta": "பாதுகாப்பு", "te": "సెక్యూరిటీ", "kn": "ಭದ್ರತಾ", "mr": "सिक्युरिटी"},
    "parcel": {"hi": "पार्सल", "ta": "பார்சல்", "te": "పార్సెల్", "kn": "ಪಾರ್ಸೆಲ್", "mr": "पार्सल"},
    "please": {"hi": "कृपया", "ta": "தயவுசெய்து", "te": "దయచేసి", "kn": "ದಯವಿಟ್ಟು", "mr": "कृपया"},
    "meet": {"hi": "मिलें", "ta": "சந்திக்கவும்", "te": "కలవండి", "kn": "ಭೇಟಿಯಾಗಿ", "mr": "भेटा"},
    "entrance": {"hi": "प्रवेश द्वार", "ta": "நுழைவாயில்", "te": "ప్రవేశ ద్వారం", "kn": "ಪ್ರವೇಶ ದ್ವಾರ", "mr": "प्रवेशद्वार"},
    "deliver": {"hi": "डिलीवर करें", "ta": "டெலிவரி செய்யவும்", "te": "డెలివరీ చేయండి", "kn": "ಡೆಲಿವರಿ ಮಾಡಿ", "mr": "डिलिव्हर करा"},
    "aaya": {"en": "arrived", "hi": "पहुँच गया", "ta": "வந்துவிட்டேன்", "te": "చేరుకున్నాను", "kn": "ತಲುಪಿದ್ದೇನೆ", "mr": "पोहोचलो"},
    "pahunch": {"en": "arrived", "hi": "पहुँच गया", "ta": "வந்துவிட்டேன்", "te": "చేరుకున్నాను", "kn": "ತಲುಪಿದ್ದೇನೆ", "mr": "पोहोचलो"},
    "ruko": {"en": "wait", "hi": "रुकें", "ta": "காத்திருங்கள்", "te": "ఆగండి", "kn": "ನಿಲ್ಲಿಸಿ", "mr": "थांबा"},
    "vanthuten": {"en": "arrived", "hi": "पहुँच गया", "ta": "வந்துவிட்டேன்", "te": "చేరుకున్నాను", "kn": "ತಲುಪಿದ್ದೇನೆ", "mr": "पोहोचलो"},
    "kitta": {"en": "near", "hi": "पास", "ta": "அருகில்", "te": "వద్ద", "kn": "ಹತ್ತಿರ", "mr": "जवळ"},
    "iruken": {"en": "am waiting", "hi": "रुका हूँ", "ta": "காத்திருக்கிறேன்", "te": "వేచి ఉన్నాను", "kn": "ಕಾಯುತ್ತಿದ್ದೇನೆ", "mr": "थांबलो आहे"},
}

_LANGUAGE_PREFIX = {
    "en": "[EN]",
    "hi": "[HI]",
    "ta": "[TA]",
    "te": "[TE]",
    "kn": "[KN]",
    "mr": "[MR]",
}


class MockTranslationProvider:
    """Deterministic local adapter preserving placeholder tokens across en/hi/ta/te/kn/mr."""

    name = "mock"

    async def translate_masked_text(
        self,
        masked_text: str,
        source_language: str,
        target_language: str,
    ) -> str:
        if source_language == target_language:
            return masked_text

        working = masked_text
        replaced_any = False

        for _concept, forms in _PHRASE_CONCEPTS:
            src_phrase = forms.get(source_language)
            tgt_phrase = forms.get(target_language)
            if src_phrase and tgt_phrase and src_phrase.lower() in working.lower():
                # Case-insensitive replacement keeping surrounding tokens
                idx = working.lower().find(src_phrase.lower())
                working = working[:idx] + tgt_phrase + working[idx + len(src_phrase) :]
                replaced_any = True

        if not replaced_any:
            # Handle Hinglish/Tanglish or general word-level delivery terms while leaving placeholders untouched
            parts = working.split(" ")
            translated_parts: list[str] = []
            for part in parts:
                if part.startswith("__LOC_ENT_") and part.endswith("__"):
                    translated_parts.append(part)
                    continue
                stripped = part.strip(".,!?:;").lower()
                suffix = part[len(part.rstrip(".,!?:;")) :]
                glossary_entry = _WORD_GLOSSARY.get(stripped)
                if glossary_entry and target_language in glossary_entry:
                    translated_parts.append(glossary_entry[target_language] + suffix)
                    replaced_any = True
                else:
                    translated_parts.append(part)
            working = " ".join(translated_parts)

        if not replaced_any:
            prefix = _LANGUAGE_PREFIX.get(target_language, f"[{target_language.upper()}]")
            return f"{prefix} {working}"
        return working

    async def speech_to_text(
        self,
        audio_bytes: bytes,
        content_type: str,
        source_language: str | None,
    ) -> SpeechTranscriptResult:
        if not audio_bytes:
            raise ProviderUnavailableError("Audio buffer is empty")

        # Support structured test payloads like MOCK_SPEECH:hi:मैं Gate 3 पर पहुँच गया हूँ
        decoded = ""
        try:
            text_probe = audio_bytes.decode("utf-8")
            if text_probe.startswith("MOCK_SPEECH:"):
                _, lang, spoken = text_probe.split(":", 2)
                return SpeechTranscriptResult(
                    transcript=spoken.strip(),
                    detected_language=source_language or lang.strip().lower(),
                    confidence=0.93,
                    provider=self.name,
                )
            decoded = text_probe
        except UnicodeDecodeError:
            decoded = ""

        default_lang = source_language or "en"
        if decoded and not audio_bytes.startswith(b"RIFF"):
            detected = detect_script_and_language(decoded)
            return SpeechTranscriptResult(
                transcript=decoded.strip(),
                detected_language=source_language or detected.language,
                confidence=0.91,
                provider=self.name,
            )

        sample_transcripts = {
            "en": "Please meet at Gate 3 near Green Residency, 50m ahead.",
            "hi": "कृपया Gate 3 Green Residency के पास मिलें, 50m आगे।",
            "ta": "தயவுசெய்து Gate 3 Green Residency அருகே சந்திக்கவும்.",
            "te": "దయచేసి Gate 3 Green Residency వద్ద కలవండి.",
            "kn": "ದಯವಿಟ್ಟು Gate 3 Green Residency ಬಳಿ ಭೇಟಿಯಾಗಿ.",
            "mr": "कृपया Gate 3 Green Residency येथे भेटा.",
        }
        transcript = sample_transcripts.get(default_lang, sample_transcripts["en"])
        return SpeechTranscriptResult(
            transcript=transcript,
            detected_language=default_lang,
            confidence=0.89,
            provider=self.name,
        )

    async def text_to_speech(
        self,
        text: str,
        language: str,
        voice_gender: str | None = None,
    ) -> TextToSpeechAudioResult:
        # Synthesize minimal valid in-memory WAV PCM stream (8kHz mono, zero disk IO)
        sample_rate = 8000
        duration_ms = min(2000, max(250, len(text) * 20))
        num_samples = int(sample_rate * (duration_ms / 1000.0))
        buf = io.BytesIO()
        with wave.open(buf, "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(sample_rate)
            pcm = struct.pack("<" + "h" * min(num_samples, 800), *([0] * min(num_samples, 800)))
            wf.writeframes(pcm)
        wav_bytes = buf.getvalue()
        buf.close()
        return TextToSpeechAudioResult(
            audio_bytes=wav_bytes,
            mime_type="audio/wav",
            duration_ms=duration_ms,
            provider=self.name,
        )


class HttpTranslationProvider:
    """OpenAI-compatible / external AI translation adapter configured purely via environment variables."""

    name = "openai"

    def __init__(self, settings: TranslationSettings) -> None:
        self._settings = settings

    async def translate_masked_text(
        self,
        masked_text: str,
        source_language: str,
        target_language: str,
    ) -> str:
        api_key = self._settings.translation_ai_api_key.strip()
        if not api_key:
            raise ProviderUnavailableError("TRANSLATION_AI_API_KEY is not configured for remote translation provider")

        system_prompt = (
            f"Translate the delivery navigation message from '{source_language}' to '{target_language}'. "
            "Preserve ALL tokens matching __LOC_ENT_<number>__ verbatim with zero edits or omissions. "
            'Return strict JSON: {"translatedText":"..."}.'
        )
        payload = {
            "model": self._settings.translation_ai_model,
            "temperature": 0.1,
            "response_format": {"type": "json_object"},
            "messages": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": masked_text},
            ],
        }
        headers = {
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
        }
        try:
            async with httpx.AsyncClient(timeout=self._settings.translation_ai_timeout_seconds) as client:
                response = await client.post(self._settings.translation_ai_endpoint, json=payload, headers=headers)
        except httpx.TimeoutException as exc:
            raise ProviderTransientError("Remote translation provider timed out", is_timeout=True) from exc
        except httpx.HTTPError as exc:
            raise ProviderTransientError(f"Remote translation HTTP failure: {exc}") from exc

        if response.status_code in {408, 429} or response.status_code >= 500:
            raise ProviderTransientError(
                f"Remote translation transient status {response.status_code}",
                is_timeout=(response.status_code == 408),
            )
        if response.status_code >= 400:
            raise ProviderUnavailableError(f"Remote translation rejected request with {response.status_code}")

        body = response.json()
        content = body["choices"][0]["message"]["content"]
        parsed = json.loads(content)
        translated = str(parsed.get("translatedText") or "").strip()
        if not translated:
            raise ProviderTransientError("Remote translation returned empty translatedText")
        return translated

    async def speech_to_text(
        self,
        audio_bytes: bytes,
        content_type: str,
        source_language: str | None,
    ) -> SpeechTranscriptResult:
        if not self._settings.translation_ai_api_key.strip():
            raise ProviderUnavailableError("Speech-to-text requires TRANSLATION_AI_API_KEY when provider is remote")
        raise ProviderUnavailableError("Remote speech-to-text endpoint is not enabled in this environment")

    async def text_to_speech(
        self,
        text: str,
        language: str,
        voice_gender: str | None = None,
    ) -> TextToSpeechAudioResult:
        if not self._settings.translation_ai_api_key.strip():
            raise ProviderUnavailableError("Text-to-speech requires TRANSLATION_AI_API_KEY when provider is remote")
        raise ProviderUnavailableError("Remote text-to-speech endpoint is not enabled in this environment")


def build_translation_provider(settings: TranslationSettings) -> TranslationProvider:
    provider = settings.translation_ai_provider.strip().lower()
    if provider == "mock":
        return MockTranslationProvider()
    if provider in {"openai", "http", "remote"}:
        return HttpTranslationProvider(settings)
    raise ValueError(f"Unsupported TRANSLATION_AI_PROVIDER '{settings.translation_ai_provider}'")


def encode_audio_base64(audio_bytes: bytes) -> str:
    return base64.b64encode(audio_bytes).decode("ascii")
