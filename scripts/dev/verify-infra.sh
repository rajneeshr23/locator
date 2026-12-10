#!/usr/bin/env bash
set -euo pipefail

echo "Checking Locator Docker Compose infrastructure..."
docker compose ps

for container in locator-postgres locator-redis locator-kafka locator-kong; do
  status="$(docker inspect --format '{{.State.Health.Status}}' "${container}" 2>/dev/null || echo "missing")"
  if [ "${status}" != "healthy" ]; then
    echo "[FAIL] ${container} -> ${status}" >&2
    exit 1
  fi
  echo "[OK] ${container} -> ${status}"
done

curl -fsS http://127.0.0.1:9000/minio/health/live >/dev/null
echo "[OK] locator-minio -> /minio/health/live"

init_state="$(docker inspect --format '{{.State.Status}}:{{.State.ExitCode}}' locator-minio-init 2>/dev/null || echo "missing")"
if [ "${init_state}" != "exited:0" ]; then
  echo "[FAIL] locator-minio-init -> ${init_state}" >&2
  exit 1
fi
echo "[OK] locator-minio-init -> ${init_state}"

curl -fsS http://127.0.0.1:8001/status >/dev/null
echo "[OK] Kong Admin /status reachable"
