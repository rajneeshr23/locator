import React from 'react';
import { ServiceHealthItem } from '../types/feedback';

interface SystemHealthOverviewProps {
  services: ServiceHealthItem[];
  loading: boolean;
  onRefresh: () => void;
}

export const SystemHealthOverview: React.FC<SystemHealthOverviewProps> = ({
  services,
  loading,
  onRefresh,
}) => {
  const upCount = services.filter((s) => s.status === 'UP').length;

  return (
    <section className="panel">
      <div className="toolbar">
        <div>
          <h2>System Health &amp; Microservice Status Overview</h2>
          <p className="muted">
            Operational services: {upCount} / {services.length}
          </p>
        </div>
        <button type="button" className="btn-secondary" disabled={loading} onClick={onRefresh}>
          {loading ? 'Checking...' : 'Refresh Health'}
        </button>
      </div>

      <div className="health-grid">
        {services.map((svc) => (
          <article key={svc.id} className="report-card">
            <div className="report-card-top">
              <strong>{svc.label}</strong>
              <span className={`badge ${svc.status === 'UP' ? 'badge-verified' : 'badge-rejected'}`}>
                {svc.status}
              </span>
            </div>
            <p className="muted">
              Port :{svc.port} • {svc.detail}
            </p>
          </article>
        ))}
      </div>
    </section>
  );
};
