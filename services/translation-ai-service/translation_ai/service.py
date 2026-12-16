import asyncio
import logging

from locator_common import LocatorError
from translation_ai.config import TranslationSettings
from translation_ai.entity_preserver import EntityPreserver
from translation_ai.language import detect_script_and_language, validate_supported_language
from translation_ai.models import (
    DetectLanguageResponse,
    SpeechToTextResponse,
    SpeechTranslateResponse,
    TemplatesResponse,
    TextToSpeechResponse,
    TextTranslationResponse,
)
from translation_ai.providers import (
    ProviderTransientError,
    ProviderUnavailableError,
    TranslationProvider,
    encode_audio_base64,
)
from translation_ai.templates import list_localized_templates

logger = logging.getLogger(__name__)


class TranslationApplicationService:
    """Orchestrates language detection, entity masking/restoration, retries, and in-memory voice handling."""

    def __init__(
        self,
        settings: TranslationSettings,
        provider: TranslationProvider,
        preserver: EntityPreserver | None = None,
    ) -> None:
        self._settings = settings
        self._provider = provider
        self._preserver = preserver or EntityPreserver()

    def detect_language(self, text: str) -> DetectLanguageResponse:
        detection = detect_script_and_language(text)
        supported = detection.language in self._settings.supported_languages()
        return DetectLanguageResponse(
            language=detection.language,
            confidence=detection.confidence,
            script=detection.script,
            codeSwitching=detection.code_switching,
            dialectHint=detection.dialect_hint,
            supported=supported,
        )

    async def translate_text(
        self,
        *,
        text: str,
        source_language: str | None,
        target_language: str,
        preserve_entities: list[str] | None = None,
    ) -> TextTranslationResponse:
        supported = self._settings.supported_languages()
        validated_target = validate_supported_language(target_language, supported)

        detection = detect_script_and_language(text)
        if source_language and source_language.strip():
            validated_source = validate_supported_language(source_language, supported)
        else:
            validated_source = detection.language if detection.language in supported else "en"

        protected = self._preserver.mask(text, preserve_entities)

        if validated_source == validated_target and not detection.code_switching:
            return TextTranslationResponse(
                originalText=text,
                translatedText=text,
                detectedSourceLanguage=validated_source,
                targetLanguage=validated_target,
                provider=self._provider.name,
                preservedEntities=protected.protected_entities,
                codeSwitchingDetected=False,
            )

        masked_translated = await self._call_with_retries(
            lambda: self._provider.translate_masked_text(
                protected.masked_text,
                validated_source,
                validated_target,
            )
        )
        restored = self._preserver.restore_and_verify(masked_translated, protected, strict=True)

        return TextTranslationResponse(
            originalText=text,
            translatedText=restored,
            detectedSourceLanguage=validated_source,
            targetLanguage=validated_target,
            provider=self._provider.name,
            preservedEntities=protected.protected_entities,
            codeSwitchingDetected=detection.code_switching,
        )

    async def speech_to_text(
        self,
        *,
        audio_bytes: bytes,
        content_type: str,
        source_language: str | None,
    ) -> SpeechToTextResponse:
        supported = self._settings.supported_languages()
        validated_source = (
            validate_supported_language(source_language, supported)
            if source_language and source_language.strip()
            else None
        )
        if len(audio_bytes) > self._settings.max_audio_bytes:
            raise LocatorError.bad_request(
                "AUDIO_TOO_LARGE",
                f"Audio payload exceeds maximum allowed size of {self._settings.max_audio_bytes} bytes",
            )
        try:
            transcript_res = await asyncio.wait_for(
                self._provider.speech_to_text(audio_bytes, content_type, validated_source),
                timeout=self._settings.translation_ai_timeout_seconds,
            )
            return SpeechToTextResponse(
                transcript=transcript_res.transcript,
                detectedLanguage=transcript_res.detected_language,
                confidence=transcript_res.confidence,
                provider=transcript_res.provider,
                textFallbackRequired=False,
            )
        except (TimeoutError, asyncio.TimeoutError):
            logger.warning("Speech-to-text timed out; signaling text fallback")
            return SpeechToTextResponse(
                provider=self._provider.name,
                textFallbackRequired=True,
                fallbackReason="Voice transcription timed out; please send a text message instead.",
            )
        except (ProviderUnavailableError, ProviderTransientError) as exc:
            logger.warning("Speech-to-text unavailable (%s); signaling text fallback", exc)
            return SpeechToTextResponse(
                provider=self._provider.name,
                textFallbackRequired=True,
                fallbackReason=str(exc) or "Voice transcription unavailable; use text input fallback.",
            )

    async def speech_translate(
        self,
        *,
        audio_bytes: bytes,
        content_type: str,
        source_language: str | None,
        target_language: str,
        preserve_entities: list[str] | None = None,
    ) -> SpeechTranslateResponse:
        supported = self._settings.supported_languages()
        validated_target = validate_supported_language(target_language, supported)
        stt = await self.speech_to_text(
            audio_bytes=audio_bytes,
            content_type=content_type,
            source_language=source_language,
        )
        if stt.textFallbackRequired or not stt.transcript:
            return SpeechTranslateResponse(
                targetLanguage=validated_target,
                provider=stt.provider,
                textFallbackRequired=True,
                fallbackReason=stt.fallbackReason or "Unable to transcribe audio; please type message as text.",
            )

        try:
            translated = await self.translate_text(
                text=stt.transcript,
                source_language=stt.detectedLanguage,
                target_language=validated_target,
                preserve_entities=preserve_entities,
            )
            return SpeechTranslateResponse(
                originalText=translated.originalText,
                translatedText=translated.translatedText,
                detectedSourceLanguage=translated.detectedSourceLanguage,
                targetLanguage=translated.targetLanguage,
                provider=translated.provider,
                preservedEntities=translated.preservedEntities,
                textFallbackRequired=False,
            )
        except LocatorError as exc:
            if exc.status in {503, 504}:
                return SpeechTranslateResponse(
                    originalText=stt.transcript,
                    detectedSourceLanguage=stt.detectedLanguage,
                    targetLanguage=validated_target,
                    provider=self._provider.name,
                    textFallbackRequired=True,
                    fallbackReason=exc.message,
                )
            raise

    async def text_to_speech(
        self,
        *,
        text: str,
        language: str,
        voice_gender: str | None = None,
    ) -> TextToSpeechResponse:
        validated_lang = validate_supported_language(language, self._settings.supported_languages())
        try:
            tts_res = await asyncio.wait_for(
                self._provider.text_to_speech(text, validated_lang, voice_gender),
                timeout=self._settings.translation_ai_timeout_seconds,
            )
            encoded = encode_audio_base64(tts_res.audio_bytes)
            return TextToSpeechResponse(
                language=validated_lang,
                mimeType=tts_res.mime_type,
                audioBase64=encoded,
                durationMs=tts_res.duration_ms,
                provider=tts_res.provider,
                textFallbackRequired=False,
            )
        except (TimeoutError, asyncio.TimeoutError):
            return TextToSpeechResponse(
                language=validated_lang,
                provider=self._provider.name,
                textFallbackRequired=True,
                fallbackReason="Voice playback generation timed out; display translated text on screen.",
            )
        except (ProviderUnavailableError, ProviderTransientError) as exc:
            return TextToSpeechResponse(
                language=validated_lang,
                provider=self._provider.name,
                textFallbackRequired=True,
                fallbackReason=str(exc) or "Voice playback unavailable; display translated text on screen.",
            )

    def list_templates(
        self,
        *,
        language: str,
        context_vars: dict[str, str] | None = None,
    ) -> TemplatesResponse:
        supported = self._settings.supported_languages()
        validated_lang = validate_supported_language(language, supported)
        items = list_localized_templates(validated_lang, supported, context_vars)
        return TemplatesResponse(
            language=validated_lang,
            supportedLanguages=list(supported),
            templates=items,
        )

    async def _call_with_retries(self, fn):
        attempts = max(1, self._settings.max_retries + 1)
        last_exc: Exception | None = None
        for attempt in range(attempts):
            try:
                return await asyncio.wait_for(
                    fn(),
                    timeout=self._settings.translation_ai_timeout_seconds,
                )
            except (TimeoutError, asyncio.TimeoutError) as exc:
                last_exc = ProviderTransientError("Translation request timed out", is_timeout=True)
                if attempt + 1 < attempts:
                    await asyncio.sleep(self._settings.retry_backoff_seconds * (attempt + 1))
                else:
                    raise LocatorError(
                        status=504,
                        error_code="TRANSLATION_TIMEOUT",
                        message="Translation provider timed out",
                    ) from exc
            except ProviderTransientError as exc:
                last_exc = exc
                if attempt + 1 < attempts:
                    await asyncio.sleep(self._settings.retry_backoff_seconds * (attempt + 1))
                else:
                    status = 504 if exc.is_timeout else 503
                    code = "TRANSLATION_TIMEOUT" if exc.is_timeout else "TRANSLATION_PROVIDER_UNAVAILABLE"
                    raise LocatorError(status=status, error_code=code, message=str(exc)) from exc
            except ProviderUnavailableError as exc:
                raise LocatorError(
                    status=503,
                    error_code="TRANSLATION_PROVIDER_UNAVAILABLE",
                    message=str(exc),
                ) from exc

        raise LocatorError(
            status=503,
            error_code="TRANSLATION_PROVIDER_UNAVAILABLE",
            message=str(last_exc or "Translation failed"),
        )
