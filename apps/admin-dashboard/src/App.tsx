import React, { useState } from 'react';
import { QueryClient, QueryClientProvider, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AuditHistoryTable } from './components/AuditHistoryTable';
import { GeospatialExplorerView } from './components/GeospatialExplorerView';
import { LiveDeliveriesTelemetryView } from './components/LiveDeliveriesTelemetryView';
import { ReportDiffDrawer } from './components/ReportDiffDrawer';
import { SystemHealthOverview } from './components/SystemHealthOverview';
import { feedbackAdminApi } from './services/feedbackApi';
import {
  AdminUser,
  FeedbackReport,
  FeedbackReviewStatus,
  GeospatialEntityType,
  ReviewDecisionPayload,
  VerificationStatus,
} from './types/feedback';

export function createDashboardQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        staleTime: 15_000,
      },
    },
  });
}

type DashboardTab = 'QUEUE' | 'GEOSPATIAL' | 'TELEMETRY' | 'AUDIT' | 'HEALTH';

export const DashboardShell: React.FC = () => {
  const queryClient = useQueryClient();
  const [token, setToken] = useState<string | null>(null);
  const [adminUser, setAdminUser] = useState<AdminUser | null>(null);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loginError, setLoginError] = useState<string | null>(null);
  const [loggingIn, setLoggingIn] = useState(false);

  const [activeTab, setActiveTab] = useState<DashboardTab>('QUEUE');
  const [statusFilter, setStatusFilter] = useState<FeedbackReviewStatus | 'ALL'>('PENDING_REVIEW');
  const [eligibleOnly, setEligibleOnly] = useState(false);
  const [selectedReport, setSelectedReport] = useState<FeedbackReport | null>(null);
  const [auditReportFilter, setAuditReportFilter] = useState('');

  const [buildingSearch, setBuildingSearch] = useState('');
  const [selectedBuildingId, setSelectedBuildingId] = useState<string | null>(null);
  const [selectedDeliveryId, setSelectedDeliveryId] = useState<string | null>(null);

  const queueQuery = useQuery({
    queryKey: ['feedback-queue', statusFilter, eligibleOnly, token],
    queryFn: () =>
      feedbackAdminApi.fetchModerationQueue(token!, {
        status: statusFilter,
        eligibleOnly,
      }),
    enabled: Boolean(token) && activeTab === 'QUEUE',
  });

  const auditQuery = useQuery({
    queryKey: ['feedback-audit', auditReportFilter, token],
    queryFn: () =>
      feedbackAdminApi.fetchAuditHistory(token!, {
        reportId: auditReportFilter,
      }),
    enabled: Boolean(token) && activeTab === 'AUDIT',
  });

  const buildingsQuery = useQuery({
    queryKey: ['geospatial-buildings', buildingSearch, token],
    queryFn: () => feedbackAdminApi.fetchBuildings(token!, buildingSearch),
    enabled: Boolean(token) && activeTab === 'GEOSPATIAL',
  });

  const buildingDetailsQuery = useQuery({
    queryKey: ['geospatial-building-details', selectedBuildingId, token],
    queryFn: () => feedbackAdminApi.fetchBuildingDetails(token!, selectedBuildingId!),
    enabled: Boolean(token) && activeTab === 'GEOSPATIAL' && Boolean(selectedBuildingId),
  });

  const deliveriesQuery = useQuery({
    queryKey: ['admin-deliveries', token],
    queryFn: () => feedbackAdminApi.fetchDeliveries(token!),
    enabled: Boolean(token) && activeTab === 'TELEMETRY',
  });

  const liveTelemetryQuery = useQuery({
    queryKey: ['delivery-live-telemetry', selectedDeliveryId, token],
    queryFn: () => feedbackAdminApi.fetchLiveTelemetry(token!, selectedDeliveryId!),
    enabled: Boolean(token) && activeTab === 'TELEMETRY' && Boolean(selectedDeliveryId),
  });

  const healthQuery = useQuery({
    queryKey: ['system-health', token],
    queryFn: () => feedbackAdminApi.checkAllServicesHealth(),
    enabled: Boolean(token) && activeTab === 'HEALTH',
  });

  const reviewMutation = useMutation({
    mutationFn: ({ reportId, payload }: { reportId: string; payload: ReviewDecisionPayload }) =>
      feedbackAdminApi.submitReview(token!, reportId, payload),
    onSuccess: (updated) => {
      setSelectedReport(updated);
      queryClient.invalidateQueries({ queryKey: ['feedback-queue'] });
      queryClient.invalidateQueries({ queryKey: ['feedback-audit'] });
    },
  });

  const verifyGeoMutation = useMutation({
    mutationFn: (payload: {
      entityType: GeospatialEntityType;
      entityId: string;
      status: VerificationStatus;
      reason: string;
    }) => feedbackAdminApi.verifyGeospatialEntity(token!, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['geospatial-buildings'] });
      queryClient.invalidateQueries({ queryKey: ['geospatial-building-details'] });
    },
  });

  const handleLogin = async (event: React.FormEvent) => {
    event.preventDefault();
    setLoginError(null);
    setLoggingIn(true);
    try {
      const auth = await feedbackAdminApi.loginAdmin(email.trim(), password);
      setToken(auth.accessToken);
      setAdminUser(auth.user);
    } catch (err) {
      setLoginError(err instanceof Error ? err.message : 'Unable to sign in');
    } finally {
      setLoggingIn(false);
    }
  };

  const handleOpenDetail = async (report: FeedbackReport) => {
    setSelectedReport(report);
    if (!token) return;
    try {
      const fresh = await feedbackAdminApi.fetchReportDetail(token, report.id);
      setSelectedReport(fresh);
    } catch {
      // Retain queue snapshot if detail refresh fails
    }
  };

  if (!token) {
    return (
      <main className="login-page">
        <form className="login-card" onSubmit={handleLogin}>
          <h1>Locator Admin Moderation</h1>
          <p className="muted">Sign in with an ADMIN account via Kong Gateway to review location reports.</p>

          <label className="field-label" htmlFor="admin-email">Admin Email</label>
          <input
            id="admin-email"
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="admin@locator.dev"
          />

          <label className="field-label" htmlFor="admin-password">Password</label>
          <input
            id="admin-password"
            type="password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />

          {loginError ? <p className="error-text" role="alert">{loginError}</p> : null}

          <button type="submit" className="btn-primary" disabled={loggingIn}>
            {loggingIn ? 'Signing in...' : 'Sign In as Admin'}
          </button>
        </form>
      </main>
    );
  }

  return (
    <div className="dashboard-shell">
      <header className="top-bar">
        <div>
          <h1>Locator Location &amp; Feedback Moderation</h1>
          <p className="muted">Signed in as {adminUser?.name ?? 'Admin'} ({adminUser?.email})</p>
        </div>
        <div className="top-actions">
          <button
            type="button"
            className={activeTab === 'QUEUE' ? 'btn-primary' : 'btn-secondary'}
            onClick={() => setActiveTab('QUEUE')}
          >
            Moderation Queue
          </button>
          <button
            type="button"
            className={activeTab === 'GEOSPATIAL' ? 'btn-primary' : 'btn-secondary'}
            onClick={() => setActiveTab('GEOSPATIAL')}
          >
            Geospatial &amp; Verification
          </button>
          <button
            type="button"
            className={activeTab === 'TELEMETRY' ? 'btn-primary' : 'btn-secondary'}
            onClick={() => setActiveTab('TELEMETRY')}
          >
            Deliveries &amp; Telemetry
          </button>
          <button
            type="button"
            className={activeTab === 'AUDIT' ? 'btn-primary' : 'btn-secondary'}
            onClick={() => setActiveTab('AUDIT')}
          >
            Audit History
          </button>
          <button
            type="button"
            className={activeTab === 'HEALTH' ? 'btn-primary' : 'btn-secondary'}
            onClick={() => setActiveTab('HEALTH')}
          >
            System Health
          </button>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => {
              setToken(null);
              setAdminUser(null);
              setSelectedReport(null);
              setSelectedBuildingId(null);
              setSelectedDeliveryId(null);
            }}
          >
            Sign Out
          </button>
        </div>
      </header>

      {activeTab === 'QUEUE' ? (
        <section className="panel">
          <div className="toolbar">
            <div className="filter-pills">
              {(['PENDING_REVIEW', 'NEEDS_MORE_INFORMATION', 'VERIFIED', 'REJECTED', 'ALL'] as const).map(
                (status) => (
                  <button
                    key={status}
                    type="button"
                    className={statusFilter === status ? 'pill pill-active' : 'pill'}
                    onClick={() => setStatusFilter(status)}
                  >
                    {status}
                  </button>
                ),
              )}
            </div>

            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={eligibleOnly}
                onChange={(e) => setEligibleOnly(e.target.checked)}
              />
              <span>ELIGIBLE_FOR_REVIEW only</span>
            </label>
          </div>

          {queueQuery.isLoading ? <p>Loading moderation queue...</p> : null}
          {queueQuery.isError ? <p className="error-text">{(queueQuery.error as Error).message}</p> : null}

          {!queueQuery.isLoading && !queueQuery.isError ? (
            <div className="report-list">
              {(queueQuery.data?.items ?? []).length === 0 ? (
                <p className="muted">No feedback reports match the selected filter.</p>
              ) : (
                (queueQuery.data?.items ?? []).map((report) => (
                  <article key={report.id} className="report-card">
                    <div className="report-card-top">
                      <div>
                        <strong>{report.reportCategory}</strong> • {report.targetEntityType}{' '}
                        <span className="muted">({report.targetId.slice(0, 8)})</span>
                      </div>
                      <div className="badge-group">
                        <span className={`badge badge-${report.targetEligibilityStatus.toLowerCase()}`}>
                          {report.targetEligibilityStatus} ({report.corroboratingReporterCount})
                        </span>
                        <span className={`badge badge-${report.reviewStatus.toLowerCase()}`}>
                          {report.reviewStatus}
                        </span>
                      </div>
                    </div>
                    <p>{report.description}</p>
                    <div className="report-card-footer">
                      <span className="muted">
                        Proposal: {report.correctionProposal ? 'Attached' : 'None'} • Sync: {report.geospatialSyncStatus}
                      </span>
                      <button
                        type="button"
                        className="btn-secondary"
                        onClick={() => handleOpenDetail(report)}
                      >
                        Inspect &amp; Review
                      </button>
                    </div>
                  </article>
                ))
              )}
            </div>
          ) : null}
        </section>
      ) : activeTab === 'GEOSPATIAL' ? (
        <GeospatialExplorerView
          buildings={buildingsQuery.data?.items ?? []}
          selectedDetails={buildingDetailsQuery.data ?? null}
          searchQuery={buildingSearch}
          loading={buildingsQuery.isLoading || buildingDetailsQuery.isLoading}
          verifying={verifyGeoMutation.isPending}
          errorMessage={
            buildingsQuery.isError
              ? (buildingsQuery.error as Error).message
              : verifyGeoMutation.isError
                ? (verifyGeoMutation.error as Error).message
                : null
          }
          onSearchChange={setBuildingSearch}
          onSelectBuilding={setSelectedBuildingId}
          onVerifyEntity={async (payload) => {
            await verifyGeoMutation.mutateAsync(payload);
          }}
        />
      ) : activeTab === 'TELEMETRY' ? (
        <LiveDeliveriesTelemetryView
          deliveries={deliveriesQuery.data?.items ?? []}
          selectedDeliveryId={selectedDeliveryId}
          telemetry={liveTelemetryQuery.data ?? null}
          loadingDeliveries={deliveriesQuery.isLoading}
          loadingTelemetry={liveTelemetryQuery.isLoading}
          telemetryError={
            liveTelemetryQuery.isError ? (liveTelemetryQuery.error as Error).message : null
          }
          onSelectDelivery={setSelectedDeliveryId}
          onRefresh={() => {
            deliveriesQuery.refetch();
            if (selectedDeliveryId) liveTelemetryQuery.refetch();
          }}
        />
      ) : activeTab === 'HEALTH' ? (
        <SystemHealthOverview
          services={healthQuery.data ?? []}
          loading={healthQuery.isFetching}
          onRefresh={() => healthQuery.refetch()}
        />
      ) : (
        <AuditHistoryTable
          entries={auditQuery.data?.items ?? []}
          reportFilter={auditReportFilter}
          onChangeReportFilter={setAuditReportFilter}
        />
      )}

      {selectedReport ? (
        <ReportDiffDrawer
          report={selectedReport}
          submitting={reviewMutation.isPending}
          onClose={() => setSelectedReport(null)}
          onSubmitDecision={async (reportId, payload) => {
            await reviewMutation.mutateAsync({ reportId, payload });
          }}
        />
      ) : null}
    </div>
  );
};

export const App: React.FC = () => {
  const [client] = useState(() => createDashboardQueryClient());
  return (
    <QueryClientProvider client={client}>
      <DashboardShell />
    </QueryClientProvider>
  );
};

export default App;
