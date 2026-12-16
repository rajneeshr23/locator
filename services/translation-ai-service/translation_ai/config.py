from functools import lru_cache
from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class TranslationSettings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    service_name: str = "translation-ai-service"
    translation_service_port: int = Field(default=8091, alias="TRANSLATION_SERVICE_PORT")
    translation_grpc_port: int = Field(default=9091, alias="TRANSLATION_GRPC_PORT")
    translation_grpc_enabled: bool = Field(default=True, alias="TRANSLATION_GRPC_ENABLED")

    supported_languages_raw: str = Field(
        default="en,hi,ta,te,kn,mr",
        alias="SUPPORTED_LANGUAGES",
    )

    translation_ai_provider: str = Field(default="mock", alias="TRANSLATION_AI_PROVIDER")
    translation_ai_api_key: str = Field(default="", alias="TRANSLATION_AI_API_KEY")
    translation_ai_model: str = Field(default="gpt-4o-mini", alias="TRANSLATION_AI_MODEL")
    translation_ai_endpoint: str = Field(
        default="https://api.openai.com/v1/chat/completions",
        alias="TRANSLATION_AI_ENDPOINT",
    )
    translation_ai_timeout_seconds: float = Field(default=10.0, alias="TRANSLATION_AI_TIMEOUT_SECONDS")

    max_retries: int = Field(default=2, alias="TRANSLATION_MAX_RETRIES")
    retry_backoff_seconds: float = Field(default=0.2, alias="TRANSLATION_RETRY_BACKOFF_SECONDS")
    max_audio_bytes: int = Field(default=5_242_880, alias="TRANSLATION_MAX_AUDIO_BYTES")

    jwt_issuer: str = Field(default="locator-identity", alias="JWT_ISSUER")
    jwt_public_key_pem: str = Field(default="", alias="JWT_PUBLIC_KEY_PEM")
    jwt_jwks_uri: str = Field(default="http://localhost:8081/.well-known/jwks.json", alias="JWT_JWKS_URI")

    def supported_languages(self) -> tuple[str, ...]:
        parsed = tuple(
            lang.strip().lower()
            for lang in self.supported_languages_raw.split(",")
            if lang.strip()
        )
        return parsed or ("en", "hi", "ta", "te", "kn", "mr")


@lru_cache(maxsize=1)
def get_settings() -> TranslationSettings:
    return TranslationSettings()
