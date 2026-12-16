from pydantic import BaseModel, Field


class DetectLanguageRequest(BaseModel):
    text: str = Field(min_length=1, max_length=2000)


class DetectLanguageResponse(BaseModel):
    language: str
    confidence: float = Field(ge=0.0, le=1.0)
    script: str
    codeSwitching: bool = False
    dialectHint: str | None = None
    supported: bool = True


class TextTranslationRequest(BaseModel):
    text: str = Field(min_length=1, max_length=2000)
    sourceLanguage: str | None = None
    targetLanguage: str = Field(min_length=2, max_length=16)
    preserveEntities: list[str] = Field(default_factory=list)


class TextTranslationResponse(BaseModel):
    originalText: str
    translatedText: str
    detectedSourceLanguage: str
    targetLanguage: str
    provider: str
    preservedEntities: list[str] = Field(default_factory=list)
    codeSwitchingDetected: bool = False


class SpeechToTextResponse(BaseModel):
    transcript: str | None = None
    detectedLanguage: str | None = None
    confidence: float = Field(default=0.0, ge=0.0, le=1.0)
    provider: str
    textFallbackRequired: bool = False
    fallbackReason: str | None = None


class SpeechTranslateResponse(BaseModel):
    originalText: str | None = None
    translatedText: str | None = None
    detectedSourceLanguage: str | None = None
    targetLanguage: str
    provider: str
    preservedEntities: list[str] = Field(default_factory=list)
    textFallbackRequired: bool = False
    fallbackReason: str | None = None


class TextToSpeechRequest(BaseModel):
    text: str = Field(min_length=1, max_length=1000)
    language: str = Field(min_length=2, max_length=16)
    voiceGender: str | None = None


class TextToSpeechResponse(BaseModel):
    language: str
    mimeType: str | None = None
    audioBase64: str | None = None
    durationMs: int = 0
    provider: str
    textFallbackRequired: bool = False
    fallbackReason: str | None = None


class DeliveryTemplateItem(BaseModel):
    key: str
    category: str
    language: str
    template: str
    renderedText: str | None = None
    placeholders: list[str] = Field(default_factory=list)
    supportedLanguages: list[str] = Field(default_factory=list)


class TemplatesResponse(BaseModel):
    language: str
    supportedLanguages: list[str]
    templates: list[DeliveryTemplateItem]
