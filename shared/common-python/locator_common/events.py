from datetime import datetime, timezone
from typing import Generic, TypeVar
from uuid import NAMESPACE_URL, UUID, uuid4, uuid5

from pydantic import BaseModel, Field

from locator_common.correlation import get_or_generate_correlation_id

T = TypeVar("T")


def _coerce_uuid(raw: str) -> UUID:
    candidate = raw.strip()
    if "#" in candidate:
        prefix = candidate.split("#", 1)[0]
        try:
            return UUID(prefix)
        except ValueError:
            pass
    try:
        return UUID(candidate)
    except ValueError:
        return uuid5(NAMESPACE_URL, candidate)


class EventEnvelope(BaseModel, Generic[T]):
    """Versioned Kafka event envelope matching shared/event-schemas/common/event-envelope.v1.schema.json."""

    eventId: UUID
    eventType: str = Field(min_length=1)
    eventVersion: int = Field(ge=1)
    occurredAt: datetime
    aggregateId: UUID
    correlationId: UUID
    payload: T

    @classmethod
    def create(
        cls,
        *,
        event_type: str,
        event_version: int,
        aggregate_id: UUID,
        payload: T,
        correlation_id: UUID | None = None,
    ) -> "EventEnvelope[T]":
        resolved_corr = correlation_id or _coerce_uuid(get_or_generate_correlation_id())
        return cls(
            eventId=uuid4(),
            eventType=event_type,
            eventVersion=event_version,
            occurredAt=datetime.now(timezone.utc),
            aggregateId=aggregate_id,
            correlationId=resolved_corr,
            payload=payload,
        )
