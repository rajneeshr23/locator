from collections import defaultdict
import os
import time
from typing import Callable

from fastapi import APIRouter, Request, Response
from starlette.middleware.base import BaseHTTPMiddleware, RequestResponseEndpoint

_START_TIME = time.monotonic()


class MetricsRegistry:
    """In-process thread/async-safe Prometheus 0.0.4 metrics registry without external dependencies."""

    def __init__(self, service_name: str) -> None:
        self.service_name = service_name
        self._request_counts: dict[tuple[str, str, int], int] = defaultdict(int)
        self._request_duration_sum: dict[tuple[str, str], float] = defaultdict(float)
        self._request_duration_count: dict[tuple[str, str], int] = defaultdict(int)

    def observe_http(self, method: str, path: str, status_code: int, duration_seconds: float) -> None:
        self._request_counts[(method, path, status_code)] += 1
        self._request_duration_sum[(method, path)] += max(0.0, duration_seconds)
        self._request_duration_count[(method, path)] += 1

    def render_prometheus(self) -> str:
        uptime = max(0.0, time.monotonic() - _START_TIME)
        lines: list[str] = [
            "# HELP process_uptime_seconds Seconds since service module load",
            "# TYPE process_uptime_seconds gauge",
            f'process_uptime_seconds{{application="{self.service_name}"}} {uptime:.3f}',
            "# HELP http_server_requests_total Total HTTP requests served",
            "# TYPE http_server_requests_total counter",
        ]
        for (method, path, status), count in sorted(self._request_counts.items()):
            lines.append(
                f'http_server_requests_total{{application="{self.service_name}",method="{method}",uri="{path}",status="{status}"}} {count}'
            )
        lines.extend([
            "# HELP http_server_requests_seconds_sum Total HTTP request duration in seconds",
            "# TYPE http_server_requests_seconds_sum counter",
        ])
        for (method, path), total_sec in sorted(self._request_duration_sum.items()):
            lines.append(
                f'http_server_requests_seconds_sum{{application="{self.service_name}",method="{method}",uri="{path}"}} {total_sec:.6f}'
            )
        lines.extend([
            "# HELP http_server_requests_seconds_count Total HTTP requests timed",
            "# TYPE http_server_requests_seconds_count counter",
        ])
        for (method, path), count in sorted(self._request_duration_count.items()):
            lines.append(
                f'http_server_requests_seconds_count{{application="{self.service_name}",method="{method}",uri="{path}"}} {count}'
            )
        lines.append(f'locator_service_up{{application="{self.service_name}",pid="{os.getpid()}"}} 1')
        return "\n".join(lines) + "\n"


class PrometheusMetricsMiddleware(BaseHTTPMiddleware):
    def __init__(self, app, registry: MetricsRegistry) -> None:
        super().__init__(app)
        self._registry = registry

    async def dispatch(self, request: Request, call_next: RequestResponseEndpoint) -> Response:
        start = time.perf_counter()
        response = await call_next(request)
        route = request.scope.get("route")
        path = getattr(route, "path", request.url.path)
        if path != "/metrics":
            self._registry.observe_http(request.method, path, response.status_code, time.perf_counter() - start)
        return response


def build_metrics_router(registry: MetricsRegistry) -> APIRouter:
    router = APIRouter(tags=["Operations"])

    @router.get("/metrics", include_in_schema=False)
    async def prometheus_metrics() -> Response:
        return Response(content=registry.render_prometheus(), media_type="text/plain; version=0.0.4; charset=utf-8")

    return router
