# Locator Kubernetes / Kustomize Manifests

Production-style Kubernetes manifests for all 12 Locator microservices, `admin-dashboard`, and DB-less Kong Gateway under the `locator` namespace.

## Manifest Layout
- `namespace.yaml`: `locator` namespace definition.
- `configmap.yaml`: Non-sensitive service endpoints, database names, provider flags, and feature settings.
- `secret.template.yaml`: Template for `locator-secrets` (RSA keys, DB passwords, Redis/MinIO credentials, external AI/Mapbox keys). **Do not commit real secrets.**
- `services.yaml`: Deployments and ClusterIP Services with non-root `securityContext`, resource requests/limits, `readinessProbe`, and `livenessProbe` for all 12 microservices, `admin-dashboard`, and `kong-gateway`.
- `networkpolicy.yaml`: Restricts `/actuator/prometheus` and `/metrics` scrapes to monitoring Prometheus pods alongside Kong/Ingress and internal peer traffic.
- `ingress.yaml`: HTTP & WebSocket ingress routing `/api/v1` and `/ws/communications` via Kong and `/` to `admin-dashboard`.

## Backing Stateful Dependencies (Production Guidance)
Stateful backing stores are intentionally decoupled from stateless app manifests:
- **PostgreSQL 16 + PostGIS 3.4**: Use managed Cloud SQL / RDS PostgreSQL or CloudNativePG with per-service logical databases (`locator_*`) matching `infrastructure/postgres/01-init-databases.sh`.
- **Apache Kafka**: Use MSK / Confluent / Strimzi KRaft cluster with replication factor >= 3 and pre-created `locator.*.v1` topics.
- **Redis 7.4+**: Use managed Redis or Sentinel/Cluster with `--requirepass` and TLS.
- **Object Storage**: Use S3 / GCS / distributed MinIO with bucket lifecycle policies and TLS.

## Offline Validation & Dry-Run

```bash
# Offline manifest render & validation
kubectl kustomize infrastructure/k8s

# Create Kong declarative ConfigMap and secrets from external manager first, then dry-run:
kubectl create configmap kong-declarative-config --from-file=infrastructure/kong/kong.yml -n locator --dry-run=client -o yaml
kubectl apply -k infrastructure/k8s --dry-run=client
```
