# Locator Deployment & Observability Guide

## 1. Local Observability Stack (`observability` Compose Profile)

Metrics (`Prometheus` + alerting rules), centralized log aggregation (`Loki` + `Promtail`), and dashboards (`Grafana`) are isolated behind the optional `observability` profile so baseline local development remains lightweight on an 8 GB RAM host.

```powershell
# Start core backing infrastructure + observability stack:
docker compose --profile observability up -d

# Endpoints:
# - Prometheus: http://localhost:9090 (alerts loaded from /etc/prometheus/alert-rules.yml)
# - Grafana:    http://localhost:3001 (default user: admin / locator_grafana_local)
# - Loki:       http://localhost:3100/ready
```

Provisioned artifacts:
- `infrastructure/observability/prometheus/prometheus.yml` (scrapes Java `/actuator/prometheus` and Python `/metrics`)
- `infrastructure/observability/alert-rules.yml` (`LocatorServiceDown`, `LocatorHighHttp5xxRate`, `LocatorElevatedP95Latency`, `LocatorKafkaProducerErrors`, `LocatorOutboxBacklogStalled`)
- `infrastructure/observability/loki/loki-config.yml` & `promtail/promtail-config.yml`
- `infrastructure/observability/grafana/provisioning/datasources/datasources.yml`
- `infrastructure/observability/grafana/dashboards/locator-overview.json`

## 2. Service Probes & Retention

- **Spring Boot services (`8081..8085, 8087..8090, 8092`)**:
  - Health summary: `GET /actuator/health`
  - Liveness probe: `GET /actuator/health/liveness`
  - Readiness probe: `GET /actuator/health/readiness`
  - Prometheus metrics: `GET /actuator/prometheus`
- **Python FastAPI services (`8086, 8091`)**:
  - Health summary: `GET /health`
  - Liveness probe: `GET /health/live`
  - Readiness probe: `GET /health/ready`
  - Prometheus metrics: `GET /metrics`
- **Data Retention & Ownership Controls**:
  - `location-service` runs a scheduled bounded-batch purge over `location_samples` governed by `LOCATION_RETENTION_DAYS` (`30` days default) and `LOCATION_RETENTION_ENABLED` (`true`).
  - Customer read ownership (`LOCATION_ENFORCE_CUSTOMER_OWNERSHIP=true`, `NAVIGATION_ENFORCE_CUSTOMER_OWNERSHIP=true`) and `DELIVERY_SERVICE_BASE_URL` are enabled in Docker Compose (`services` profile) and Kubernetes ConfigMap.

## 3. Load Testing (`k6`)

See [scripts/load-tests/README.md](../scripts/load-tests/README.md) for safe 8 GB RAM host settings and JWT export instructions across:
- `scripts/load-tests/location-ingestion.js`
- `scripts/load-tests/handover-recommendations.js`
- `scripts/load-tests/navigation-routes.js`
- `scripts/load-tests/media-upload-url.js`

## 4. Kubernetes Deployment (Kustomize)

Manifests live in `infrastructure/k8s/` (stateless workloads, `NetworkPolicy`, and Kong Ingress; managed PostgreSQL/PostGIS, Kafka, Redis, and S3/MinIO externalized):

```bash
# Offline manifest render & validation
kubectl kustomize infrastructure/k8s

# Create Kong declarative ConfigMap and secrets from external manager first, then dry-run:
kubectl create configmap kong-declarative-config --from-file=infrastructure/kong/kong.yml -n locator --dry-run=client -o yaml
kubectl apply -k infrastructure/k8s --dry-run=client
```

## 5. Release Readiness Checklist

Before promoting a release to staging or production:

1. **Provision Secrets (`locator-secrets`)**: Generate fresh RS256 keys (`JWT_PRIVATE_KEY_PEM`, `JWT_PUBLIC_KEY_PEM`), database passwords for all 11 `locator_*` PostgreSQL schemas, `REDIS_PASSWORD`, `MINIO_ROOT_USER`/`MINIO_ROOT_PASSWORD`, and optional AI API keys from [secret.template.yaml](../infrastructure/k8s/secret.template.yaml) into your cluster secret manager (never commit plaintext secrets).
2. **Provision Kong ConfigMap (`kong-declarative-config`)**: Inject the matching RS256 public key into `infrastructure/kong/kong.yml`, validate with `kong config parse`, and create/update `kong-declarative-config` in namespace `locator`.
3. **Configure Mapbox Tokens & Providers**: Set `MAPBOX_ACCESS_TOKEN` on `navigation-service`, `MAPBOX_DOWNLOADS_TOKEN` and `MAPBOX_ACCESS_TOKEN` in mobile `.env` builds, and switch `NAVIGATION_PROVIDER=mapbox` / `VISION_AI_PROVIDER` / `TRANSLATION_AI_PROVIDER` when real upstream API keys are enabled.
4. **Verify Health, Readiness & Metrics**: Confirm all pods pass `/actuator/health/readiness` (`/health/ready`), `/actuator/health/liveness` (`/health/live`), Prometheus scrapes `/actuator/prometheus` and `/metrics`, `alert-rules.yml` loads with zero syntax errors, and `networkpolicy.yaml` restricts metric ports to monitoring pods.
5. **Run Staging Verification & `k6` Load Tests**: Execute `scripts/testing/verify-full-locator-flow.ps1` against the gateway, then run `k6 run` across `location-ingestion.js`, `handover-recommendations.js`, `navigation-routes.js`, and `media-upload-url.js` confirming `p(95)` latency and `<2%` error rate thresholds.
