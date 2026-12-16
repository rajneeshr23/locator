from fastapi import APIRouter, Depends, File, Form, Query, Request, UploadFile

from translation_ai.models import (
    DetectLanguageRequest,
    DetectLanguageResponse,
    SpeechToTextResponse,
    SpeechTranslateResponse,
    TemplatesResponse,
    TextToSpeechRequest,
    TextToSpeechResponse,
    TextTranslationRequest,
    TextTranslationResponse,
)
from translation_ai.security import AuthenticatedUser, get_current_user
from translation_ai.service import TranslationApplicationService

router = APIRouter(prefix="/api/v1/translations", tags=["Translation AI"])


def _get_service(request: Request) -> TranslationApplicationService:
    return request.app.state.translation_service


@router.post("/detect", response_model=DetectLanguageResponse)
async def detect_language(
    body: DetectLanguageRequest,
    _user: AuthenticatedUser = Depends(get_current_user),
    service: TranslationApplicationService = Depends(_get_service),
) -> DetectLanguageResponse:
    return service.detect_language(body.text)


@router.post("/text", response_model=TextTranslationResponse)
async def translate_text(
    body: TextTranslationRequest,
    _user: AuthenticatedUser = Depends(get_current_user),
    service: TranslationApplicationService = Depends(_get_service),
) -> TextTranslationResponse:
    return await service.translate_text(
        text=body.text,
        source_language=body.sourceLanguage,
        target_language=body.targetLanguage,
        preserve_entities=body.preserveEntities,
    )


@router.post("/speech-to-text", response_model=SpeechToTextResponse)
async def speech_to_text(
    audio: UploadFile = File(...),
    sourceLanguage: str | None = Form(default=None),
    _user: AuthenticatedUser = Depends(get_current_user),
    service: TranslationApplicationService = Depends(_get_service),
) -> SpeechToTextResponse:
    try:
        audio_bytes = await audio.read()
        content_type = audio.content_type or "audio/wav"
        return await service.speech_to_text(
            audio_bytes=audio_bytes,
            content_type=content_type,
            source_language=sourceLanguage,
        )
    finally:
        await audio.close()


@router.post("/speech-translate", response_model=SpeechTranslateResponse)
async def speech_translate(
    audio: UploadFile = File(...),
    targetLanguage: str = Form(...),
    sourceLanguage: str | None = Form(default=None),
    preserveEntities: list[str] = Form(default_factory=list),
    _user: AuthenticatedUser = Depends(get_current_user),
    service: TranslationApplicationService = Depends(_get_service),
) -> SpeechTranslateResponse:
    try:
        audio_bytes = await audio.read()
        content_type = audio.content_type or "audio/wav"
        return await service.speech_translate(
            audio_bytes=audio_bytes,
            content_type=content_type,
            source_language=sourceLanguage,
            target_language=targetLanguage,
            preserve_entities=preserveEntities,
        )
    finally:
        await audio.close()


@router.post("/text-to-speech", response_model=TextToSpeechResponse)
async def text_to_speech(
    body: TextToSpeechRequest,
    _user: AuthenticatedUser = Depends(get_current_user),
    service: TranslationApplicationService = Depends(_get_service),
) -> TextToSpeechResponse:
    return await service.text_to_speech(
        text=body.text,
        language=body.language,
        voice_gender=body.voiceGender,
    )


@router.get("/templates", response_model=TemplatesResponse)
async def get_templates(
    language: str = Query(default="en"),
    landmark: str | None = Query(default=None),
    entrance_name: str | None = Query(default=None),
    gate_number: str | None = Query(default=None),
    flat_number: str | None = Query(default=None),
    _user: AuthenticatedUser = Depends(get_current_user),
    service: TranslationApplicationService = Depends(_get_service),
) -> TemplatesResponse:
    ctx = {
        key: val
        for key, val in {
            "landmark": landmark,
            "entrance_name": entrance_name,
            "gate_number": gate_number,
            "flat_number": flat_number,
        }.items()
        if val
    }
    return service.list_templates(language=language, context_vars=ctx or None)
