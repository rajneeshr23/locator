FROM python:3.12-slim

WORKDIR /workspace

RUN apt-get update && apt-get install -y --no-install-recommends \
    libglib2.0-0 \
    && rm -rf /var/lib/apt/lists/* \
    && pip install --no-cache-dir uv==0.6.14 \
    && groupadd --system locator && useradd --system --gid locator locator

COPY shared/common-python /workspace/shared/common-python
COPY services/vision-ai-service /workspace/services/vision-ai-service

WORKDIR /workspace/services/vision-ai-service
RUN uv sync --no-dev --frozen || uv sync --no-dev

USER locator
ENV VISION_SERVICE_PORT=8086
EXPOSE 8086

HEALTHCHECK --interval=15s --timeout=5s --retries=5 --start-period=20s \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8086/health', timeout=3)"

CMD ["uv", "run", "--no-sync", "uvicorn", "vision_ai.main:create_app", "--factory", "--host", "0.0.0.0", "--port", "8086"]
