from contextvars import ContextVar, Token
from uuid import uuid4

from starlette.middleware.base import BaseHTTPMiddleware, RequestResponseEndpoint
from starlette.requests import Request
from starlette.responses import Response

CORRELATION_ID_HEADER = "X-Correlation-Id"

_correlation_id_ctx: ContextVar[str | None] = ContextVar("correlation_id", default=None)


def get_correlation_id() -> str | None:
    return _correlation_id_ctx.get()


def get_or_generate_correlation_id() -> str:
    current = _correlation_id_ctx.get()
    return current if current else str(uuid4())


def set_correlation_id(correlation_id: str) -> Token[str | None]:
    return _correlation_id_ctx.set(correlation_id)


def _resolve_header(raw: str | None) -> str:
    if raw is None:
        return str(uuid4())
    trimmed = raw.strip()
    if not trimmed or len(trimmed) > 128:
        return str(uuid4())
    return trimmed


class CorrelationIdMiddleware(BaseHTTPMiddleware):
    """Propagates X-Correlation-Id through ContextVar and HTTP responses."""

    async def dispatch(self, request: Request, call_next: RequestResponseEndpoint) -> Response:
        correlation_id = _resolve_header(request.headers.get(CORRELATION_ID_HEADER))
        token = _correlation_id_ctx.set(correlation_id)
        try:
            response = await call_next(request)
            response.headers[CORRELATION_ID_HEADER] = correlation_id
            return response
        finally:
            _correlation_id_ctx.reset(token)
