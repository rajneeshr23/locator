from contextlib import asynccontextmanager
import logging
import sys

from fastapi import FastAPI, HTTPException, Request

from locator_common import (
    CorrelationIdMiddleware,
    MetricsRegistry,
    PrometheusMetricsMiddleware,
    build_metrics_router,
    register_exception_handlers,
)
from vision_ai.api.routes import router as vision_router
from vision_ai.clients.media_grpc_client import MediaQueryClient
from vision_ai.config import VisionSettings, get_settings
from vision_ai.ocr.engine import OcrEngine, build_ocr_engine
from vision_ai.pipeline.kafka_worker import AioKafkaEventPublisher, KafkaPipelineWorker
from vision_ai.pipeline.processor import (
    EventPublisherProtocol,
    MediaClientProtocol,
    NoOpEventPublisher,
    VisionPipelineService,
)
from vision_ai.providers.vision_provider import VisionProvider, build_vision_provider
from vision_ai.repository import (
    InMemoryVisionRepository,
    PostgresVisionRepository,
    VisionRepositoryProtocol,
)

logging.basicConfig(
    level=logging.INFO,
    stream=sys.stdout,
    format='{"timestamp":"%(asctime)s","level":"%(levelname)s","logger":"%(name)s","message":"%(message)s"}',
)


def create_app(
    *,
    settings: VisionSettings | None = None,
    repository: VisionRepositoryProtocol | None = None,
    media_client: MediaClientProtocol | None = None,
    ocr_engine: OcrEngine | None = None,
    vision_provider: VisionProvider | None = None,
    publisher: EventPublisherProtocol | None = None,
) -> FastAPI:
    resolved_settings = settings or get_settings()
    resolved_ocr = ocr_engine or build_ocr_engine(resolved_settings)
    resolved_provider = vision_provider or build_vision_provider(resolved_settings)
    resolved_media_client = media_client or MediaQueryClient(resolved_settings)

    if repository is not None:
        resolved_repository: VisionRepositoryProtocol = repository
    elif resolved_settings.db_enabled:
        resolved_repository = PostgresVisionRepository(resolved_settings.resolved_database_dsn())
    else:
        resolved_repository = InMemoryVisionRepository()

    kafka_publisher: AioKafkaEventPublisher | None = None
    kafka_worker: KafkaPipelineWorker | None = None

    if publisher is not None:
        resolved_publisher: EventPublisherProtocol = publisher
    elif resolved_settings.kafka_enabled:
        kafka_publisher = AioKafkaEventPublisher(resolved_settings.kafka_bootstrap_servers)
        resolved_publisher = kafka_publisher
    else:
        resolved_publisher = NoOpEventPublisher()

    pipeline = VisionPipelineService(
        settings=resolved_settings,
        repository=resolved_repository,
        media_client=resolved_media_client,
        ocr_engine=resolved_ocr,
        vision_provider=resolved_provider,
        publisher=resolved_publisher,
    )

    if resolved_settings.kafka_enabled and publisher is None:
        kafka_worker = KafkaPipelineWorker(settings=resolved_settings, pipeline=pipeline)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        await resolved_repository.initialize()
        if kafka_publisher is not None:
            await kafka_publisher.start()
        if kafka_worker is not None:
            await kafka_worker.start()
        try:
            yield
        finally:
            if kafka_worker is not None:
                await kafka_worker.stop()
            if kafka_publisher is not None:
                await kafka_publisher.stop()
            await resolved_repository.close()

    app = FastAPI(
        title="Locator Vision AI Service",
        version="0.1.0",
        description="Entrance/landmark visual analysis, OCR signboard extraction, and photo similarity service.",
        lifespan=lifespan,
    )
    app.state.settings = resolved_settings
    app.state.repository = resolved_repository
    app.state.pipeline = pipeline

    metrics_registry = MetricsRegistry(resolved_settings.service_name)
    app.add_middleware(PrometheusMetricsMiddleware, registry=metrics_registry)
    app.add_middleware(CorrelationIdMiddleware)
    register_exception_handlers(app)
    app.include_router(vision_router)
    app.include_router(build_metrics_router(metrics_registry))

    @app.get("/health", tags=["Operations"])
    async def health(request: Request) -> dict:
        db_ok = await request.app.state.repository.health_check()
        return {
            "status": "UP" if db_ok else "DEGRADED",
            "service": resolved_settings.service_name,
            "provider": resolved_provider.provider_name,
            "database": "UP" if db_ok else "DOWN",
        }

    @app.get("/health/live", tags=["Operations"])
    async def liveness() -> dict[str, str]:
        return {"status": "UP"}

    @app.get("/health/ready", tags=["Operations"])
    async def readiness(request: Request) -> dict[str, str]:
        db_ok = await request.app.state.repository.health_check()
        if not db_ok:
            raise HTTPException(status_code=503, detail="Database readiness check failed")
        return {"status": "UP"}

    return app

