from functools import lru_cache
from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class VisionSettings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    service_name: str = "vision-ai-service"
    vision_service_port: int = Field(default=8086, alias="VISION_SERVICE_PORT")

    postgres_host: str = Field(default="localhost", alias="POSTGRES_HOST")
    postgres_port: int = Field(default=5432, alias="POSTGRES_PORT")
    vision_db_name: str = Field(default="locator_vision", alias="VISION_DB_NAME")
    vision_db_user: str = Field(default="vision_user", alias="VISION_DB_USER")
    vision_db_password: str = Field(default="", alias="VISION_DB_PASSWORD")
    vision_database_url: str | None = Field(default=None, alias="VISION_DATABASE_URL")
    db_enabled: bool = Field(default=True, alias="VISION_DB_ENABLED")

    kafka_bootstrap_servers: str = Field(default="localhost:9092", alias="KAFKA_BOOTSTRAP_SERVERS")
    kafka_group_id: str = Field(default="vision-ai-service", alias="VISION_KAFKA_GROUP_ID")
    kafka_enabled: bool = Field(default=False, alias="VISION_KAFKA_ENABLED")
    topic_reference_uploaded: str = Field(
        default="locator.media.reference-uploaded.v1",
        alias="VISION_TOPIC_REFERENCE_UPLOADED",
    )
    topic_analysis_requested: str = Field(
        default="locator.vision.analysis-requested.v1",
        alias="VISION_TOPIC_ANALYSIS_REQUESTED",
    )
    topic_analysis_completed: str = Field(
        default="locator.vision.analysis-completed.v1",
        alias="VISION_TOPIC_ANALYSIS_COMPLETED",
    )

    media_grpc_target: str = Field(default="localhost:9085", alias="MEDIA_GRPC_TARGET")
    grpc_timeout_seconds: float = Field(default=5.0, alias="VISION_GRPC_TIMEOUT_SECONDS")
    http_timeout_seconds: float = Field(default=15.0, alias="VISION_HTTP_TIMEOUT_SECONDS")
    max_image_bytes: int = Field(default=10_485_760, alias="MEDIA_MAX_FILE_SIZE_BYTES")

    vision_ai_provider: str = Field(default="mock", alias="VISION_AI_PROVIDER")
    vision_ai_api_key: str = Field(default="", alias="VISION_AI_API_KEY")
    vision_ai_model: str = Field(default="gpt-4o-mini", alias="VISION_AI_MODEL")
    vision_ai_endpoint: str = Field(
        default="https://api.openai.com/v1/chat/completions",
        alias="VISION_AI_ENDPOINT",
    )
    vision_ai_timeout_seconds: float = Field(default=20.0, alias="VISION_AI_TIMEOUT_SECONDS")
    vision_ocr_engine: str = Field(default="auto", alias="VISION_OCR_ENGINE")

    max_retries: int = Field(default=3, alias="VISION_MAX_RETRIES")
    retry_backoff_seconds: float = Field(default=0.35, alias="VISION_RETRY_BACKOFF_SECONDS")

    jwt_issuer: str = Field(default="locator-identity", alias="JWT_ISSUER")
    jwt_public_key_pem: str = Field(default="", alias="JWT_PUBLIC_KEY_PEM")
    jwt_jwks_uri: str = Field(default="http://localhost:8081/.well-known/jwks.json", alias="JWT_JWKS_URI")

    def resolved_database_dsn(self) -> str:
        if self.vision_database_url:
            return self.vision_database_url
        if not self.vision_db_password:
            raise ValueError("Set VISION_DB_PASSWORD or VISION_DATABASE_URL when database is enabled")
        return (
            f"postgresql://{self.vision_db_user}:{self.vision_db_password}"
            f"@{self.postgres_host}:{self.postgres_port}/{self.vision_db_name}"
        )


@lru_cache(maxsize=1)
def get_settings() -> VisionSettings:
    return VisionSettings()
