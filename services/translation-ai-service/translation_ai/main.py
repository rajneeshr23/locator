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
from translation_ai.config import TranslationSettings, get_settings
from translation_ai.grpc_server import TranslationGrpcServer
from translation_ai.providers import TranslationProvider, build_translation_provider
from translation_ai.routes import router as translation_router
from translation_ai.service import TranslationApplicationService

logging.basicConfig(
    level=logging.INFO,
    stream=sys.stdout,
    format='{"timestamp":"%(asctime)s","level":"%(levelname)s","logger":"%(name)s","message":"%(message)s"}',
)


def create_app(
    *,
    settings: TranslationSettings | None = None,
    provider: TranslationProvider | None = None,
) -> FastAPI:
    resolved_settings = settings or get_settings()
    resolved_provider = provider or build_translation_provider(resolved_settings)
    translation_service = TranslationApplicationService(
        settings=resolved_settings,
        provider=resolved_provider,
    )
    grpc_server: TranslationGrpcServer | None = (
        TranslationGrpcServer(resolved_settings.translation_grpc_port, translation_service)
        if resolved_settings.translation_grpc_enabled
        else None
    )

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        if grpc_server is not None:
            await grpc_server.start()
            _app.state.grpc_port = grpc_server.bound_port
        try:
            yield
        finally:
            if grpc_server is not None:
                await grpc_server.stop()

    app = FastAPI(
        title="Locator Translation AI Service",
        version="0.1.0",
        description="Multilingual entity-preserving translation, Indian language detection, delivery templates, and in-memory speech processing.",
        lifespan=lifespan,
    )
    app.state.settings = resolved_settings
    app.state.translation_service = translation_service
    app.state.grpc_server = grpc_server
    app.state.grpc_port = resolved_settings.translation_grpc_port

    metrics_registry = MetricsRegistry(resolved_settings.service_name)
    app.add_middleware(PrometheusMetricsMiddleware, registry=metrics_registry)
    app.add_middleware(CorrelationIdMiddleware)
    register_exception_handlers(app)
    app.include_router(translation_router)
    app.include_router(build_metrics_router(metrics_registry))

    @app.get("/health", tags=["Health"])
    async def health(request: Request) -> dict[str, object]:
        cfg: TranslationSettings = request.app.state.settings
        return {
            "status": "UP",
            "service": cfg.service_name,
            "provider": resolved_provider.name,
            "supportedLanguages": list(cfg.supported_languages()),
            "grpcEnabled": cfg.translation_grpc_enabled,
            "grpcPort": request.app.state.grpc_port,
        }

    @app.get("/health/live", tags=["Health"])
    async def liveness() -> dict[str, str]:
        return {"status": "UP"}

    @app.get("/health/ready", tags=["Health"])
    async def readiness(request: Request) -> dict[str, object]:
        cfg: TranslationSettings = request.app.state.settings
        if cfg.translation_grpc_enabled and request.app.state.grpc_server is None:
            raise HTTPException(status_code=503, detail="gRPC server not initialized")
        return {"status": "UP", "service": cfg.service_name}

    return app


app = create_app()
