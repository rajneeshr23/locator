import logging

import grpc

from locator_common import LocatorError, get_correlation_id, set_correlation_id
from locator_common.correlation import _correlation_id_ctx
from translation_ai.grpc_stubs import translation_service_pb2, translation_service_pb2_grpc
from translation_ai.service import TranslationApplicationService

logger = logging.getLogger(__name__)


class TranslationGrpcServicer(translation_service_pb2_grpc.TranslationServiceServicer):
    """Implements locator.translation.v1.TranslationService for internal microservice calls."""

    def __init__(self, translation_service: TranslationApplicationService) -> None:
        self._translation_service = translation_service

    async def TranslateText(
        self,
        request: translation_service_pb2.TranslateTextRequest,
        context: grpc.aio.ServicerContext,
    ) -> translation_service_pb2.TranslateTextResponse:
        corr_token = None
        try:
            incoming_corr = request.correlation_id.strip() if request.correlation_id else ""
            if incoming_corr:
                corr_token = set_correlation_id(incoming_corr)
            source = request.source_language if request.HasField("source_language") else None
            result = await self._translation_service.translate_text(
                text=request.text,
                source_language=source,
                target_language=request.target_language,
                preserve_entities=list(request.preserve_entities),
            )
            return translation_service_pb2.TranslateTextResponse(
                original_text=result.originalText,
                translated_text=result.translatedText,
                detected_source_language=result.detectedSourceLanguage,
                target_language=result.targetLanguage,
                provider=result.provider,
                preserved_entities=result.preservedEntities,
            )
        except LocatorError as exc:
            status_code = grpc.StatusCode.INVALID_ARGUMENT
            if exc.status == 504:
                status_code = grpc.StatusCode.DEADLINE_EXCEEDED
            elif exc.status == 503:
                status_code = grpc.StatusCode.UNAVAILABLE
            await context.abort(status_code, exc.message)
        except Exception as exc:
            logger.exception("Unexpected error handling TranslateText gRPC request")
            await context.abort(grpc.StatusCode.INTERNAL, str(exc))
            raise
        finally:
            if corr_token is not None:
                _correlation_id_ctx.reset(corr_token)


class TranslationGrpcServer:
    def __init__(self, port: int, translation_service: TranslationApplicationService) -> None:
        self._port = port
        self._translation_service = translation_service
        self._server: grpc.aio.Server | None = None
        self.bound_port: int | None = None

    async def start(self) -> None:
        server = grpc.aio.server()
        translation_service_pb2_grpc.add_TranslationServiceServicer_to_server(
            TranslationGrpcServicer(self._translation_service),
            server,
        )
        bound = server.add_insecure_port(f"0.0.0.0:{self._port}")
        if bound == 0:
            raise RuntimeError(f"Failed to bind TranslationService gRPC server to port {self._port}")
        self.bound_port = bound
        await server.start()
        self._server = server
        logger.info("Started TranslationService gRPC server on port %s", bound)

    async def stop(self) -> None:
        if self._server is not None:
            await self._server.stop(grace=2)
            self._server = None
