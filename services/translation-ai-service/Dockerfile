FROM python:3.12-slim

WORKDIR /workspace

RUN pip install --no-cache-dir uv==0.6.14 \
    && groupadd --system locator && useradd --system --gid locator locator

COPY shared/common-python /workspace/shared/common-python
COPY services/translation-ai-service /workspace/services/translation-ai-service

WORKDIR /workspace/services/translation-ai-service
RUN uv sync --no-dev --frozen || uv sync --no-dev

USER locator
ENV TRANSLATION_SERVICE_PORT=8091
ENV TRANSLATION_GRPC_PORT=9091
EXPOSE 8091 9091

HEALTHCHECK --interval=15s --timeout=5s --retries=5 --start-period=20s \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8091/health', timeout=3)"

CMD ["uv", "run", "--no-sync", "uvicorn", "translation_ai.main:create_app", "--factory", "--host", "0.0.0.0", "--port", "8091"]
