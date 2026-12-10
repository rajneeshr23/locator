import json
from pathlib import Path
from uuid import uuid4

from jsonschema import Draft202012Validator, ValidationError
from openapi_spec_validator import validate
import pytest
from referencing import Registry, Resource
import yaml

REPO_ROOT = Path(__file__).resolve().parents[3]
API_CONTRACTS_DIR = REPO_ROOT / "shared" / "api-contracts"
EVENT_SCHEMAS_DIR = REPO_ROOT / "shared" / "event-schemas"

OPENAPI_FILES = sorted(API_CONTRACTS_DIR.glob("*.yaml"))

EVENT_SAMPLES: dict[str, tuple[str, dict]] = {
    "destination-created.v1.schema.json": (
        "DestinationCreated",
        {
            "destinationId": str(uuid4()),
            "customerId": str(uuid4()),
            "buildingId": str(uuid4()),
            "preferredEntranceId": str(uuid4()),
            "preferredHandoverPointId": None,
            "latitude": 12.9716,
            "longitude": 77.5946,
            "createdAt": "2026-12-10T12:00:00Z",
        },
    ),
    "entrance-selected.v1.schema.json": (
        "EntranceSelected",
        {
            "destinationId": str(uuid4()),
            "entranceId": str(uuid4()),
            "buildingId": str(uuid4()),
            "selectedByUserId": str(uuid4()),
            "selectedAt": "2026-12-10T12:00:00Z",
        },
    ),
    "reference-image-uploaded.v1.schema.json": (
        "ReferenceImageUploaded",
        {
            "imageId": str(uuid4()),
            "ownerId": str(uuid4()),
            "destinationId": str(uuid4()),
            "entranceId": str(uuid4()),
            "handoverPointId": None,
            "storageKey": "destinations/123/gate2.jpg",
            "contentType": "image/jpeg",
            "uploadedAt": "2026-12-10T12:00:00Z",
        },
    ),
    "image-analysis-requested.v1.schema.json": (
        "ImageAnalysisRequested",
        {
            "imageId": str(uuid4()),
            "destinationId": str(uuid4()),
            "entranceId": str(uuid4()),
            "storageKey": "destinations/123/gate2.jpg",
            "signedDownloadUrl": "http://localhost:9000/locator-media/gate2.jpg",
            "requestedAt": "2026-12-10T12:00:00Z",
        },
    ),
    "image-analysis-completed.v1.schema.json": (
        "ImageAnalysisCompleted",
        {
            "imageId": str(uuid4()),
            "destinationId": str(uuid4()),
            "entranceId": str(uuid4()),
            "provider": "mock",
            "status": "COMPLETED",
            "landmarks": ["Blue signboard", "Security cabin"],
            "detectedText": ["Green Residency", "Gate 2"],
            "description": "Blue signboard beside gated entrance.",
            "suggestedInstruction": "Look for Green Residency Gate 2.",
            "confidence": 0.91,
            "errorReason": None,
            "completedAt": "2026-12-10T12:00:05Z",
        },
    ),
    "delivery-assigned.v1.schema.json": (
        "DeliveryAssigned",
        {
            "deliveryId": str(uuid4()),
            "customerId": str(uuid4()),
            "deliveryPartnerId": str(uuid4()),
            "destinationId": str(uuid4()),
            "selectedHandoverPointId": str(uuid4()),
            "assignedAt": "2026-12-10T12:01:00Z",
        },
    ),
    "delivery-partner-location-updated.v1.schema.json": (
        "DeliveryPartnerLocationUpdated",
        {
            "deliveryId": str(uuid4()),
            "deliveryPartnerId": str(uuid4()),
            "latitude": 12.9718,
            "longitude": 77.5949,
            "accuracyMeters": 8.5,
            "confidenceScore": 0.88,
            "speedMps": 5.2,
            "bearingDegrees": 145.0,
            "source": "FUSED",
            "recordedAt": "2026-12-10T12:02:00Z",
        },
    ),
    "route-generated.v1.schema.json": (
        "RouteGenerated",
        {
            "routeId": str(uuid4()),
            "deliveryId": str(uuid4()),
            "targetEntranceId": str(uuid4()),
            "targetHandoverPointId": str(uuid4()),
            "provider": "mock",
            "distanceMeters": 1420.5,
            "durationSeconds": 360,
            "generatedAt": "2026-12-10T12:01:30Z",
        },
    ),
    "handover-point-recommended.v1.schema.json": (
        "HandoverPointRecommended",
        {
            "destinationId": str(uuid4()),
            "deliveryId": str(uuid4()),
            "recommendedHandoverPointId": str(uuid4()),
            "score": 0.95,
            "candidateCount": 3,
            "customerPreferenceOverridden": False,
            "overrideReason": None,
            "recommendedAt": "2026-12-10T12:01:20Z",
        },
    ),
    "handover-point-selected.v1.schema.json": (
        "HandoverPointSelected",
        {
            "deliveryId": str(uuid4()),
            "destinationId": str(uuid4()),
            "handoverPointId": str(uuid4()),
            "selectedByUserId": str(uuid4()),
            "overrideCustomerPreference": False,
            "selectedAt": "2026-12-10T12:01:25Z",
        },
    ),
    "incorrect-entrance-reported.v1.schema.json": (
        "IncorrectEntranceReported",
        {
            "reportId": str(uuid4()),
            "reporterId": str(uuid4()),
            "deliveryId": str(uuid4()),
            "buildingId": str(uuid4()),
            "entranceId": str(uuid4()),
            "reportType": "INCORRECT_ENTRANCE",
            "status": "PENDING_REVIEW",
            "reportedAt": "2026-12-10T12:05:00Z",
        },
    ),
    "handover-completed.v1.schema.json": (
        "HandoverCompleted",
        {
            "deliveryId": str(uuid4()),
            "destinationId": str(uuid4()),
            "deliveryPartnerId": str(uuid4()),
            "handoverPointId": str(uuid4()),
            "confirmedManually": True,
            "completedAt": "2026-12-10T12:10:00Z",
        },
    ),
}


def _build_schema_registry() -> Registry:
    envelope_path = EVENT_SCHEMAS_DIR / "common" / "event-envelope.v1.schema.json"
    envelope_schema = json.loads(envelope_path.read_text(encoding="utf-8"))
    resource = Resource.from_contents(envelope_schema)
    return (
        Registry()
        .with_resource(envelope_schema["$id"], resource)
        .with_resource("./common/event-envelope.v1.schema.json", resource)
    )


@pytest.mark.parametrize("spec_path", OPENAPI_FILES, ids=lambda p: p.name)
def test_openapi_specs_are_valid_3_1(spec_path: Path) -> None:
    spec_data = yaml.safe_load(spec_path.read_text(encoding="utf-8"))
    validate(spec_data, base_uri=spec_path.as_uri())


def test_all_12_event_schemas_exist_and_validate() -> None:
    registry = _build_schema_registry()
    schema_files = sorted(EVENT_SCHEMAS_DIR.glob("*.schema.json"))
    assert len(schema_files) == 12

    for schema_file in schema_files:
        assert schema_file.name in EVENT_SAMPLES
        schema = json.loads(schema_file.read_text(encoding="utf-8"))
        event_type, payload = EVENT_SAMPLES[schema_file.name]

        validator = Draft202012Validator(
            schema,
            registry=registry,
            format_checker=Draft202012Validator.FORMAT_CHECKER,
        )

        valid_event = {
            "eventId": str(uuid4()),
            "eventType": event_type,
            "eventVersion": 1,
            "occurredAt": "2026-12-10T12:00:00Z",
            "aggregateId": str(uuid4()),
            "correlationId": str(uuid4()),
            "payload": payload,
        }
        validator.validate(valid_event)

        invalid_event = dict(valid_event)
        invalid_event["eventVersion"] = 0
        with pytest.raises(ValidationError):
            validator.validate(invalid_event)
