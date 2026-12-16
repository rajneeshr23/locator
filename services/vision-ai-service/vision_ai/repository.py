import asyncio
from datetime import datetime, timezone
import json
from pathlib import Path
from typing import Protocol
from uuid import UUID, uuid4

from psycopg.rows import dict_row
from psycopg_pool import ConnectionPool

from vision_ai.models import ImageAnalysisResponse, NavigationClue, OpenCvFeatures

MIGRATIONS_DIR = Path(__file__).resolve().parents[1] / "migrations"


class VisionRepositoryProtocol(Protocol):
    async def initialize(self) -> None: ...
    async def close(self) -> None: ...
    async def is_event_processed(self, event_id: UUID) -> bool: ...
    async def save_analysis(
        self,
        *,
        media_id: UUID,
        destination_id: UUID | None,
        entrance_id: UUID | None,
        handover_point_id: UUID | None,
        storage_key: str | None,
        provider: str,
        status: str,
        landmarks: list[str],
        detected_text: list[str],
        navigation_clues: list[NavigationClue],
        cv_metrics: OpenCvFeatures | dict,
        description: str | None,
        suggested_instruction: str | None,
        confidence: float | None,
        error_reason: str | None,
        completed_at: datetime | None,
        processed_event_id: UUID | None = None,
        processed_event_type: str | None = None,
    ) -> ImageAnalysisResponse: ...
    async def get_by_media_id(self, media_id: UUID) -> ImageAnalysisResponse | None: ...
    async def list_by_destination(self, destination_id: UUID) -> list[ImageAnalysisResponse]: ...
    async def record_dlq_event(
        self,
        *,
        event_id: UUID | None,
        image_id: UUID | None,
        topic: str,
        raw_event: dict,
        error_reason: str,
        retry_count: int,
    ) -> None: ...
    async def health_check(self) -> bool: ...


class PostgresVisionRepository:
    def __init__(self, dsn: str) -> None:
        self._pool = ConnectionPool(conninfo=dsn, min_size=1, max_size=5, open=False)

    async def initialize(self) -> None:
        await asyncio.to_thread(self._initialize_sync)

    def _initialize_sync(self) -> None:
        self._pool.open(wait=True)
        migration_files = sorted(MIGRATIONS_DIR.glob("*.sql"))
        with self._pool.connection() as conn:
            for sql_file in migration_files:
                conn.execute(sql_file.read_text(encoding="utf-8"))
            conn.commit()

    async def close(self) -> None:
        await asyncio.to_thread(self._pool.close)

    async def health_check(self) -> bool:
        return await asyncio.to_thread(self._health_check_sync)

    def _health_check_sync(self) -> bool:
        with self._pool.connection() as conn:
            with conn.cursor() as cur:
                cur.execute("SELECT 1")
                row = cur.fetchone()
                return row is not None and row[0] == 1

    async def is_event_processed(self, event_id: UUID) -> bool:
        return await asyncio.to_thread(self._is_event_processed_sync, event_id)

    def _is_event_processed_sync(self, event_id: UUID) -> bool:
        with self._pool.connection() as conn:
            with conn.cursor() as cur:
                cur.execute(
                    "SELECT 1 FROM processed_events WHERE event_id = %s",
                    (event_id,),
                )
                return cur.fetchone() is not None

    async def save_analysis(
        self,
        *,
        media_id: UUID,
        destination_id: UUID | None,
        entrance_id: UUID | None,
        handover_point_id: UUID | None,
        storage_key: str | None,
        provider: str,
        status: str,
        landmarks: list[str],
        detected_text: list[str],
        navigation_clues: list[NavigationClue],
        cv_metrics: OpenCvFeatures | dict,
        description: str | None,
        suggested_instruction: str | None,
        confidence: float | None,
        error_reason: str | None,
        completed_at: datetime | None,
        processed_event_id: UUID | None = None,
        processed_event_type: str | None = None,
    ) -> ImageAnalysisResponse:
        return await asyncio.to_thread(
            self._save_analysis_sync,
            media_id=media_id,
            destination_id=destination_id,
            entrance_id=entrance_id,
            handover_point_id=handover_point_id,
            storage_key=storage_key,
            provider=provider,
            status=status,
            landmarks=landmarks,
            detected_text=detected_text,
            navigation_clues=navigation_clues,
            cv_metrics=cv_metrics,
            description=description,
            suggested_instruction=suggested_instruction,
            confidence=confidence,
            error_reason=error_reason,
            completed_at=completed_at,
            processed_event_id=processed_event_id,
            processed_event_type=processed_event_type,
        )

    def _save_analysis_sync(
        self,
        *,
        media_id: UUID,
        destination_id: UUID | None,
        entrance_id: UUID | None,
        handover_point_id: UUID | None,
        storage_key: str | None,
        provider: str,
        status: str,
        landmarks: list[str],
        detected_text: list[str],
        navigation_clues: list[NavigationClue],
        cv_metrics: OpenCvFeatures | dict,
        description: str | None,
        suggested_instruction: str | None,
        confidence: float | None,
        error_reason: str | None,
        completed_at: datetime | None,
        processed_event_id: UUID | None = None,
        processed_event_type: str | None = None,
    ) -> ImageAnalysisResponse:
        now = datetime.now(timezone.utc)
        record_id = uuid4()
        metrics_json = cv_metrics.model_dump() if isinstance(cv_metrics, OpenCvFeatures) else cv_metrics
        clues_json = [clue.model_dump() for clue in navigation_clues]

        with self._pool.connection() as conn:
            with conn.transaction():
                with conn.cursor(row_factory=dict_row) as cur:
                    cur.execute(
                        """
                        INSERT INTO image_analyses (
                            id, media_id, destination_id, entrance_id, handover_point_id, storage_key,
                            provider, status, landmarks, detected_text, navigation_clues, cv_metrics,
                            description, suggested_instruction, confidence, error_reason,
                            created_at, updated_at, completed_at
                        )
                        VALUES (
                            %s, %s, %s, %s, %s, %s,
                            %s, %s, %s::jsonb, %s::jsonb, %s::jsonb, %s::jsonb,
                            %s, %s, %s, %s,
                            %s, %s, %s
                        )
                        ON CONFLICT (media_id) DO UPDATE SET
                            destination_id = COALESCE(EXCLUDED.destination_id, image_analyses.destination_id),
                            entrance_id = COALESCE(EXCLUDED.entrance_id, image_analyses.entrance_id),
                            handover_point_id = COALESCE(EXCLUDED.handover_point_id, image_analyses.handover_point_id),
                            storage_key = COALESCE(EXCLUDED.storage_key, image_analyses.storage_key),
                            provider = EXCLUDED.provider,
                            status = EXCLUDED.status,
                            landmarks = EXCLUDED.landmarks,
                            detected_text = EXCLUDED.detected_text,
                            navigation_clues = EXCLUDED.navigation_clues,
                            cv_metrics = EXCLUDED.cv_metrics,
                            description = EXCLUDED.description,
                            suggested_instruction = EXCLUDED.suggested_instruction,
                            confidence = EXCLUDED.confidence,
                            error_reason = EXCLUDED.error_reason,
                            updated_at = EXCLUDED.updated_at,
                            completed_at = EXCLUDED.completed_at
                        RETURNING *
                        """,
                        (
                            record_id,
                            media_id,
                            destination_id,
                            entrance_id,
                            handover_point_id,
                            storage_key,
                            provider,
                            status,
                            json.dumps(landmarks),
                            json.dumps(detected_text),
                            json.dumps(clues_json),
                            json.dumps(metrics_json),
                            description,
                            suggested_instruction,
                            confidence,
                            error_reason,
                            now,
                            now,
                            completed_at,
                        ),
                    )
                    row = cur.fetchone()
                    if processed_event_id is not None:
                        cur.execute(
                            """
                            INSERT INTO processed_events (event_id, event_type, aggregate_id, processed_at)
                            VALUES (%s, %s, %s, %s)
                            ON CONFLICT (event_id) DO NOTHING
                            """,
                            (
                                processed_event_id,
                                processed_event_type or "ReferenceImageUploaded",
                                media_id,
                                now,
                            ),
                        )
        assert row is not None
        return _row_to_response(row)

    async def get_by_media_id(self, media_id: UUID) -> ImageAnalysisResponse | None:
        return await asyncio.to_thread(self._get_by_media_id_sync, media_id)

    def _get_by_media_id_sync(self, media_id: UUID) -> ImageAnalysisResponse | None:
        with self._pool.connection() as conn:
            with conn.cursor(row_factory=dict_row) as cur:
                cur.execute("SELECT * FROM image_analyses WHERE media_id = %s", (media_id,))
                row = cur.fetchone()
                return _row_to_response(row) if row else None

    async def list_by_destination(self, destination_id: UUID) -> list[ImageAnalysisResponse]:
        return await asyncio.to_thread(self._list_by_destination_sync, destination_id)

    def _list_by_destination_sync(self, destination_id: UUID) -> list[ImageAnalysisResponse]:
        with self._pool.connection() as conn:
            with conn.cursor(row_factory=dict_row) as cur:
                cur.execute(
                    "SELECT * FROM image_analyses WHERE destination_id = %s ORDER BY updated_at DESC",
                    (destination_id,),
                )
                rows = cur.fetchall()
                return [_row_to_response(row) for row in rows]

    async def record_dlq_event(
        self,
        *,
        event_id: UUID | None,
        image_id: UUID | None,
        topic: str,
        raw_event: dict,
        error_reason: str,
        retry_count: int,
    ) -> None:
        await asyncio.to_thread(
            self._record_dlq_event_sync,
            event_id=event_id,
            image_id=image_id,
            topic=topic,
            raw_event=raw_event,
            error_reason=error_reason,
            retry_count=retry_count,
        )

    def _record_dlq_event_sync(
        self,
        *,
        event_id: UUID | None,
        image_id: UUID | None,
        topic: str,
        raw_event: dict,
        error_reason: str,
        retry_count: int,
    ) -> None:
        now = datetime.now(timezone.utc)
        with self._pool.connection() as conn:
            with conn.cursor() as cur:
                cur.execute(
                    """
                    INSERT INTO vision_dlq_events (id, event_id, image_id, topic, raw_event, error_reason, retry_count, created_at)
                    VALUES (%s, %s, %s, %s, %s::jsonb, %s, %s, %s)
                    """,
                    (uuid4(), event_id, image_id, topic, json.dumps(raw_event), error_reason, retry_count, now),
                )
            conn.commit()


class InMemoryVisionRepository:
    """Lightweight fallback repository for tests or standalone API mode without PostgreSQL."""

    def __init__(self) -> None:
        self._records: dict[UUID, ImageAnalysisResponse] = {}
        self._processed_events: set[UUID] = set()
        self.dlq_events: list[dict] = []

    async def initialize(self) -> None:
        return None

    async def close(self) -> None:
        return None

    async def health_check(self) -> bool:
        return True

    async def is_event_processed(self, event_id: UUID) -> bool:
        return event_id in self._processed_events

    async def save_analysis(
        self,
        *,
        media_id: UUID,
        destination_id: UUID | None,
        entrance_id: UUID | None,
        handover_point_id: UUID | None,
        storage_key: str | None,
        provider: str,
        status: str,
        landmarks: list[str],
        detected_text: list[str],
        navigation_clues: list[NavigationClue],
        cv_metrics: OpenCvFeatures | dict,
        description: str | None,
        suggested_instruction: str | None,
        confidence: float | None,
        error_reason: str | None,
        completed_at: datetime | None,
        processed_event_id: UUID | None = None,
        processed_event_type: str | None = None,
    ) -> ImageAnalysisResponse:
        now = datetime.now(timezone.utc)
        existing = self._records.get(media_id)
        record = ImageAnalysisResponse(
            id=existing.id if existing else uuid4(),
            mediaId=media_id,
            destinationId=destination_id if destination_id is not None else (existing.destinationId if existing else None),
            entranceId=entrance_id if entrance_id is not None else (existing.entranceId if existing else None),
            handoverPointId=handover_point_id if handover_point_id is not None else (existing.handoverPointId if existing else None),
            storageKey=storage_key or (existing.storageKey if existing else None),
            provider=provider,
            status=status,  # type: ignore[arg-type]
            landmarks=landmarks,
            detectedText=detected_text,
            navigationClues=navigation_clues,
            cvMetrics=cv_metrics,
            description=description,
            suggestedInstruction=suggested_instruction,
            confidence=confidence,
            errorReason=error_reason,
            createdAt=existing.createdAt if existing else now,
            updatedAt=now,
            completedAt=completed_at,
        )
        self._records[media_id] = record
        if processed_event_id is not None:
            self._processed_events.add(processed_event_id)
        return record

    async def get_by_media_id(self, media_id: UUID) -> ImageAnalysisResponse | None:
        return self._records.get(media_id)

    async def list_by_destination(self, destination_id: UUID) -> list[ImageAnalysisResponse]:
        items = [r for r in self._records.values() if r.destinationId == destination_id]
        items.sort(key=lambda item: item.updatedAt, reverse=True)
        return items

    async def record_dlq_event(
        self,
        *,
        event_id: UUID | None,
        image_id: UUID | None,
        topic: str,
        raw_event: dict,
        error_reason: str,
        retry_count: int,
    ) -> None:
        self.dlq_events.append(
            {
                "event_id": event_id,
                "image_id": image_id,
                "topic": topic,
                "raw_event": raw_event,
                "error_reason": error_reason,
                "retry_count": retry_count,
            }
        )


def _row_to_response(row: dict) -> ImageAnalysisResponse:
    return ImageAnalysisResponse(
        id=row["id"],
        mediaId=row["media_id"],
        destinationId=row["destination_id"],
        entranceId=row["entrance_id"],
        handoverPointId=row["handover_point_id"],
        storageKey=row["storage_key"],
        provider=row["provider"],
        status=row["status"],
        landmarks=row["landmarks"] or [],
        detectedText=row["detected_text"] or [],
        navigationClues=[NavigationClue.model_validate(item) for item in (row["navigation_clues"] or [])],
        cvMetrics=row["cv_metrics"] or {},
        description=row["description"],
        suggestedInstruction=row["suggested_instruction"],
        confidence=row["confidence"],
        errorReason=row["error_reason"],
        createdAt=row["created_at"],
        updatedAt=row["updated_at"],
        completedAt=row["completed_at"],
    )
