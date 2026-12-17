import {
  AuthResponse,
  DeliveryRecord,
  FeedbackAuditEntry,
  FeedbackReport,
  FeedbackReviewStatus,
  GeospatialBuilding,
  GeospatialBuildingDetails,
  GeospatialEntityType,
  LiveDeliveryTelemetry,
  PageResponse,
  ReviewDecisionPayload,
  ServiceHealthItem,
  VerificationStatus,
} from '../types/feedback';

const DEFAULT_API_BASE_URL = 'http://localhost:8000/api/v1';

export function getApiBaseUrl(): string {
  const viteEnv = (import.meta as { env?: Record<string, string | undefined> }).env;
  return (viteEnv?.VITE_LOCATOR_API_BASE_URL || DEFAULT_API_BASE_URL).replace(/\/+$/, '');
}

async function requestJson<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null,
): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    'X-Correlation-Id': crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}`,
    ...((options.headers as Record<string, string>) ?? {}),
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(`${getApiBaseUrl()}${path}`, {
    ...options,
    headers,
  });

  if (!response.ok) {
    let errorMessage = `Request failed with HTTP ${response.status}`;
    try {
      const errBody = await response.json();
      if (errBody?.message) {
        errorMessage = errBody.message;
      }
    } catch {
      // Ignore parse error on non-JSON failure responses
    }
    throw new Error(errorMessage);
  }
  return (await response.json()) as T;
}

export const feedbackAdminApi = {
  async loginAdmin(email: string, password: string): Promise<AuthResponse> {
    const auth = await requestJson<AuthResponse>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    });
    if (auth.user?.role !== 'ADMIN') {
      throw new Error('Access denied: ADMIN role is required for moderation dashboard.');
    }
    return auth;
  },

  fetchModerationQueue(
    token: string,
    params: { status?: FeedbackReviewStatus | 'ALL'; eligibleOnly?: boolean; page?: number; size?: number },
  ): Promise<PageResponse<FeedbackReport>> {
    const search = new URLSearchParams({
      page: String(params.page ?? 0),
      size: String(params.size ?? 25),
      eligibleOnly: String(Boolean(params.eligibleOnly)),
    });
    if (params.status && params.status !== 'ALL') {
      search.set('status', params.status);
    }
    return requestJson<PageResponse<FeedbackReport>>(`/feedback/admin/queue?${search.toString()}`, {}, token);
  },

  fetchReportDetail(token: string, reportId: string): Promise<FeedbackReport> {
    return requestJson<FeedbackReport>(`/feedback/reports/${reportId}`, {}, token);
  },

  submitReview(
    token: string,
    reportId: string,
    payload: ReviewDecisionPayload,
  ): Promise<FeedbackReport> {
    return requestJson<FeedbackReport>(
      `/feedback/admin/reports/${reportId}/review`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
      token,
    );
  },

  fetchAuditHistory(
    token: string,
    params: { reportId?: string; page?: number; size?: number } = {},
  ): Promise<PageResponse<FeedbackAuditEntry>> {
    const search = new URLSearchParams({
      page: String(params.page ?? 0),
      size: String(params.size ?? 50),
    });
    if (params.reportId?.trim()) {
      search.set('reportId', params.reportId.trim());
    }
    return requestJson<PageResponse<FeedbackAuditEntry>>(
      `/feedback/admin/audit-history?${search.toString()}`,
      {},
      token,
    );
  },

  fetchBuildings(token: string, query = ''): Promise<PageResponse<GeospatialBuilding>> {
    const search = new URLSearchParams({ page: '0', size: '30' });
    if (query.trim()) {
      search.set('query', query.trim());
    }
    return requestJson<PageResponse<GeospatialBuilding>>(
      `/geospatial/buildings?${search.toString()}`,
      {},
      token,
    );
  },

  fetchBuildingDetails(token: string, buildingId: string): Promise<GeospatialBuildingDetails> {
    return requestJson<GeospatialBuildingDetails>(`/geospatial/buildings/${buildingId}/details`, {}, token);
  },

  verifyGeospatialEntity(
    token: string,
    payload: {
      entityType: GeospatialEntityType;
      entityId: string;
      status: VerificationStatus;
      reason: string;
    },
  ): Promise<unknown> {
    return requestJson(
      '/geospatial/verifications',
      {
        method: 'PATCH',
        body: JSON.stringify(payload),
      },
      token,
    );
  },

  fetchDeliveries(token: string): Promise<PageResponse<DeliveryRecord>> {
    return requestJson<PageResponse<DeliveryRecord>>('/deliveries?page=0&size=30', {}, token);
  },

  fetchLiveTelemetry(token: string, deliveryId: string): Promise<LiveDeliveryTelemetry> {
    return requestJson<LiveDeliveryTelemetry>(`/locations/deliveries/${deliveryId}/live`, {}, token);
  },

  async checkAllServicesHealth(): Promise<ServiceHealthItem[]> {
    const catalog: Array<{ id: string; label: string; port: number }> = [
      { id: 'identity', label: 'Identity Service', port: 8081 },
      { id: 'destination', label: 'Destination Service', port: 8082 },
      { id: 'delivery', label: 'Delivery Service', port: 8083 },
      { id: 'geospatial', label: 'Geospatial Service', port: 8084 },
      { id: 'media', label: 'Media Service', port: 8085 },
      { id: 'vision', label: 'Vision AI Service', port: 8086 },
      { id: 'location', label: 'Location Service', port: 8087 },
      { id: 'navigation', label: 'Navigation Service', port: 8088 },
      { id: 'handover', label: 'Handover Service', port: 8089 },
      { id: 'communication', label: 'Communication Service', port: 8090 },
      { id: 'translation', label: 'Translation AI Service', port: 8091 },
      { id: 'feedback', label: 'Feedback Service', port: 8092 },
    ];
    const base = getApiBaseUrl();
    return Promise.all(
      catalog.map(async (svc): Promise<ServiceHealthItem> => {
        try {
          const resp = await fetch(`${base}/health/${svc.id}`);
          if (!resp.ok) {
            return { ...svc, status: 'DOWN', detail: `HTTP ${resp.status}` };
          }
          const body = (await resp.json()) as { status?: string; provider?: string };
          const reported = String(body.status ?? 'UP').toUpperCase();
          return {
            ...svc,
            status: reported === 'UP' ? 'UP' : 'DOWN',
            detail: body.provider ? `status=${reported} (${body.provider})` : `status=${reported}`,
          };
        } catch {
          return { ...svc, status: 'DOWN', detail: 'Unreachable' };
        }
      }),
    );
  },
};
