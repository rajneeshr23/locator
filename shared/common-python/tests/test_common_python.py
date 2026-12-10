from uuid import UUID, uuid4

from fastapi import FastAPI
from fastapi.testclient import TestClient
from pydantic import BaseModel

from locator_common import (
    CORRELATION_ID_HEADER,
    CorrelationIdMiddleware,
    EventEnvelope,
    LocatorError,
    PageResponse,
    get_correlation_id,
    register_exception_handlers,
    set_correlation_id,
)


def _create_test_app() -> FastAPI:
    app = FastAPI()
    app.add_middleware(CorrelationIdMiddleware)
    register_exception_handlers(app)

    class SampleBody(BaseModel):
        name: str

    @app.get("/ping")
    async def ping() -> dict[str, str | None]:
        return {"correlationId": get_correlation_id()}

    @app.get("/missing")
    async def missing() -> None:
        raise LocatorError.not_found("IMAGE_NOT_FOUND", "Reference image not found")

    @app.post("/validate")
    async def validate_body(body: SampleBody) -> dict[str, str]:
        return {"name": body.name}

    return app


def test_correlation_middleware_preserves_and_generates_header() -> None:
    client = TestClient(_create_test_app())
    incoming = str(uuid4())

    resp_preserved = client.get("/ping", headers={CORRELATION_ID_HEADER: incoming})
    assert resp_preserved.status_code == 200
    assert resp_preserved.headers[CORRELATION_ID_HEADER] == incoming
    assert resp_preserved.json()["correlationId"] == incoming

    resp_generated = client.get("/ping")
    assert resp_generated.status_code == 200
    generated = resp_generated.headers[CORRELATION_ID_HEADER]
    assert UUID(generated)


def test_standard_error_response_and_validation_errors() -> None:
    client = TestClient(_create_test_app())
    corr = str(uuid4())

    not_found = client.get("/missing", headers={CORRELATION_ID_HEADER: corr})
    assert not_found.status_code == 404
    body = not_found.json()
    assert body["errorCode"] == "IMAGE_NOT_FOUND"
    assert body["correlationId"] == corr
    assert body["path"] == "/missing"

    invalid = client.post("/validate", json={}, headers={CORRELATION_ID_HEADER: corr})
    assert invalid.status_code == 400
    err_body = invalid.json()
    assert err_body["errorCode"] == "VALIDATION_ERROR"
    assert err_body["correlationId"] == corr
    assert len(err_body["fieldErrors"]) == 1


def test_event_envelope_and_page_response() -> None:
    corr_uuid = uuid4()
    token = set_correlation_id(str(corr_uuid))
    try:
        agg_id = uuid4()
        envelope = EventEnvelope.create(
            event_type="ImageAnalysisCompleted",
            event_version=1,
            aggregate_id=agg_id,
            payload={"imageId": str(agg_id), "status": "COMPLETED"},
        )
        dumped = envelope.model_dump(mode="json")
        assert dumped["eventType"] == "ImageAnalysisCompleted"
        assert dumped["correlationId"] == str(corr_uuid)
        assert dumped["aggregateId"] == str(agg_id)
    finally:
        from locator_common.correlation import _correlation_id_ctx
        _correlation_id_ctx.reset(token)

    page = PageResponse.create(["x", "y"], page=0, size=2, total_elements=5)
    assert page.pagination.totalPages == 3
    assert page.pagination.hasNext is True
    assert page.pagination.hasPrevious is False
