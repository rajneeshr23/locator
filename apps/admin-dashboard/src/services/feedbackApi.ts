import {
  AuthResponse,
  FeedbackAuditEntry,
  FeedbackReport,
  FeedbackReviewStatus,
  PageResponse,
  ReviewDecisionPayload,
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
};
