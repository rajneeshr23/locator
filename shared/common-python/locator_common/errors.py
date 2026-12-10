from datetime import datetime, timezone
import logging
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from locator_common.correlation import get_or_generate_correlation_id

logger = logging.getLogger(__name__)


class FieldErrorDetail(BaseModel):
    field: str
    message: str
    rejectedValue: Any = None


class ErrorResponse(BaseModel):
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    status: int
    errorCode: str
    message: str
    correlationId: str
    path: str
    fieldErrors: list[FieldErrorDetail] = Field(default_factory=list)


class LocatorError(Exception):
    """Base domain/integration error mapped to a standardized ErrorResponse."""

    def __init__(self, status: int, error_code: str, message: str) -> None:
        super().__init__(message)
        self.status = status
        self.error_code = error_code
        self.message = message

    @classmethod
    def not_found(cls, error_code: str, message: str) -> "LocatorError":
        return cls(status=404, error_code=error_code, message=message)

    @classmethod
    def bad_request(cls, error_code: str, message: str) -> "LocatorError":
        return cls(status=400, error_code=error_code, message=message)

    @classmethod
    def conflict(cls, error_code: str, message: str) -> "LocatorError":
        return cls(status=409, error_code=error_code, message=message)

    @classmethod
    def bad_gateway(cls, error_code: str, message: str) -> "LocatorError":
        return cls(status=502, error_code=error_code, message=message)


def register_exception_handlers(app: FastAPI) -> None:
    """Registers Locator standard error handlers on a FastAPI application."""

    @app.exception_handler(LocatorError)
    async def handle_locator_error(request: Request, exc: LocatorError) -> JSONResponse:
        body = ErrorResponse(
            status=exc.status,
            errorCode=exc.error_code,
            message=exc.message,
            correlationId=get_or_generate_correlation_id(),
            path=request.url.path,
        )
        return JSONResponse(status_code=exc.status, content=body.model_dump(mode="json"))

    @app.exception_handler(RequestValidationError)
    async def handle_validation_error(request: Request, exc: RequestValidationError) -> JSONResponse:
        field_errors = [
            FieldErrorDetail(
                field=".".join(str(part) for part in err.get("loc", ())),
                message=err.get("msg", "Invalid value"),
                rejectedValue=err.get("input"),
            )
            for err in exc.errors()
        ]
        body = ErrorResponse(
            status=400,
            errorCode="VALIDATION_ERROR",
            message="Request validation failed",
            correlationId=get_or_generate_correlation_id(),
            path=request.url.path,
            fieldErrors=field_errors,
        )
        return JSONResponse(status_code=400, content=body.model_dump(mode="json"))

    @app.exception_handler(Exception)
    async def handle_unexpected_error(request: Request, exc: Exception) -> JSONResponse:
        correlation_id = get_or_generate_correlation_id()
        logger.exception("Unhandled exception for path=%s correlationId=%s", request.url.path, correlation_id)
        body = ErrorResponse(
            status=500,
            errorCode="INTERNAL_ERROR",
            message="An unexpected error occurred",
            correlationId=correlation_id,
            path=request.url.path,
        )
        return JSONResponse(status_code=500, content=body.model_dump(mode="json"))
