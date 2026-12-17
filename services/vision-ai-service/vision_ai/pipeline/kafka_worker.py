import asyncio
import json
import logging

from aiokafka import AIOKafkaConsumer, AIOKafkaProducer

from locator_common import EventEnvelope
from vision_ai.config import VisionSettings
from vision_ai.pipeline.processor import VisionPipelineService

logger = logging.getLogger(__name__)


class AioKafkaEventPublisher:
    def __init__(self, bootstrap_servers: str) -> None:
        self._bootstrap_servers = bootstrap_servers
        self._producer: AIOKafkaProducer | None = None

    async def start(self) -> None:
        if self._producer is None:
            self._producer = AIOKafkaProducer(bootstrap_servers=self._bootstrap_servers)
            await self._producer.start()

    async def stop(self) -> None:
        if self._producer is not None:
            await self._producer.stop()
            self._producer = None

    async def publish(self, topic: str, key: str, envelope: EventEnvelope) -> None:
        if self._producer is None:
            raise RuntimeError("Kafka producer has not been started")
        payload_bytes = envelope.model_dump_json().encode("utf-8")
        await self._producer.send_and_wait(topic, value=payload_bytes, key=key.encode("utf-8"))


class KafkaPipelineWorker:
    def __init__(self, *, settings: VisionSettings, pipeline: VisionPipelineService) -> None:
        self._settings = settings
        self._pipeline = pipeline
        self._consumer: AIOKafkaConsumer | None = None
        self._task: asyncio.Task[None] | None = None
        self._stopped = asyncio.Event()

    async def start(self) -> None:
        if self._consumer is not None:
            return
        self._stopped.clear()
        self._consumer = AIOKafkaConsumer(
            self._settings.topic_reference_uploaded,
            bootstrap_servers=self._settings.kafka_bootstrap_servers,
            group_id=self._settings.kafka_group_id,
            enable_auto_commit=False,
            auto_offset_reset="earliest",
        )
        await self._consumer.start()
        self._task = asyncio.create_task(self._consume_loop(), name="vision-kafka-consumer")

    async def stop(self) -> None:
        self._stopped.set()
        if self._task is not None:
            self._task.cancel()
            try:
                await self._task
            except asyncio.CancelledError:
                pass
            self._task = None
        if self._consumer is not None:
            await self._consumer.stop()
            self._consumer = None

    async def _consume_loop(self) -> None:
        assert self._consumer is not None
        while not self._stopped.is_set():
            try:
                batch = await self._consumer.getmany(timeout_ms=500, max_records=10)
                for _tp, messages in batch.items():
                    for msg in messages:
                        await self._process_message(msg.value)
                        await self._consumer.commit()
            except asyncio.CancelledError:
                break
            except Exception as exc:
                logger.exception("Kafka consumer loop error: %s", exc)
                await asyncio.sleep(1.0)

    async def _process_message(self, raw_bytes: bytes | None) -> None:
        if not raw_bytes:
            return
        try:
            payload = json.loads(raw_bytes.decode("utf-8"))
        except Exception as exc:
            logger.error("Discarding unparseable Kafka message: %s", exc)
            return
        try:
            await self._pipeline.handle_reference_image_uploaded(payload)
        except Exception as exc:
            logger.error("Discarding invalid ReferenceImageUploaded message: %s", exc)
