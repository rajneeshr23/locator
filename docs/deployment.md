# Locator Deployment & Observability Guide

## 1. Local Observability Stack (`observability` Compose Profile)

Metrics (`Prometheus`), centralized log aggregation (`Loki` + `Promtail`), and dashboards (`Grafana`) are isolated behind the optional `observability` profile so baseline local development remains lightweight on an 8 GB RAM host.

```powershell
# Start core backing infrastructure + observability stack:
docker compose --profile observability up -d

# Endpoints:
# - Prometheus: http://localhost:9090
# - Grafana:    http://localhost:3001 (default user: admin / locator_grafana_local)
# - Loki:       http://localhost:3100/ready
```

Provisioned artifacts:
- `infrastructure/observability/prometheus/prometheus.yml` (scrapes Java `/actuator/prometheus` and Python `/metrics`)
- `infrastructure/observability/loki/loki-config.yml` & `promtail/promtail-config.yml`
- `infrastructure/observability/grafana/provisioning/datasources/datasources.yml`
- `infrastructure/observability/grafana/dashboards/locator-overview.json`

## 2. Service Probes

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

## 3. Load Testing (`k6`)

See [scripts/load-tests/README.md](../scripts/load-tests/README.md) for safe 8 GB RAM host settings and JWT export instructions across:
- `scripts/load-tests/location-ingestion.js`
- `scripts/load-tests/handover-recommendations.js`
- `scripts/load-tests/navigation-routes.js`
- `scripts/load-tests/media-upload-url.js`

## 4. Kubernetes Deployment (Kustomize)

Manifests live in `infrastructure/k8s/` (stateless workloads + Kong Ingress; managed PostgreSQL/PostGIS, Kafka, Redis, and S3/MinIO externalized):

```bash
# Offline manifest render & validation
kubectl kustomize infrastructure/k8s

# Create secrets from secret.template.yaml in your secret manager first, then dry-run:
kubectl apply -k infrastructure/k8s --dry-run=client
```
