import React from 'react';
import { DeliveryRecord, LiveDeliveryTelemetry } from '../types/feedback';

interface LiveDeliveriesTelemetryViewProps {
  deliveries: DeliveryRecord[];
  selectedDeliveryId: string | null;
  telemetry: LiveDeliveryTelemetry | null;
  loadingDeliveries: boolean;
  loadingTelemetry: boolean;
  telemetryError: string | null;
  onSelectDelivery: (deliveryId: string) => void;
  onRefresh: () => void;
}

export const LiveDeliveriesTelemetryView: React.FC<LiveDeliveriesTelemetryViewProps> = ({
  deliveries,
  selectedDeliveryId,
  telemetry,
  loadingDeliveries,
  loadingTelemetry,
  telemetryError,
  onSelectDelivery,
  onRefresh,
}) => {
  return (
    <section className="panel">
      <div className="toolbar">
        <h2>Live Deliveries &amp; Partner Telemetry Monitor</h2>
        <button type="button" className="btn-secondary" onClick={onRefresh}>
          Refresh Telemetry
        </button>
      </div>

      {loadingDeliveries ? <p>Loading deliveries...</p> : null}

      <div className="diff-grid">
        <div className="report-list">
          {deliveries.length === 0 ? (
            <p className="muted">No active deliveries found.</p>
          ) : (
            deliveries.map((d) => (
              <article key={d.id} className="report-card">
                <div className="report-card-top">
                  <strong>Delivery #{d.id.slice(0, 8)}</strong>
                  <span className="badge">{d.status}</span>
                </div>
                <p className="muted">
                  Destination: {d.destinationId.slice(0, 8)} • Partner:{' '}
                  {d.deliveryPartnerId ? d.deliveryPartnerId.slice(0, 8) : 'Unassigned'}
                </p>
                <div className="report-card-footer">
                  <span className="muted">Created: {new Date(d.createdAt).toLocaleString()}</span>
                  <button
                    type="button"
                    className={selectedDeliveryId === d.id ? 'btn-primary' : 'btn-secondary'}
                    onClick={() => onSelectDelivery(d.id)}
                  >
                    Track Live Location
                  </button>
                </div>
              </article>
            ))
          )}
        </div>

        <div className="panel">
          <h3>Partner Estimation &amp; Telemetry</h3>
          {loadingTelemetry ? <p>Loading telemetry...</p> : null}
          {telemetryError ? <p className="error-text">{telemetryError}</p> : null}
          {telemetry ? (
            <div className="report-list">
              <div className="meta-strip">
                <span className="badge badge-pending_review">Mode: {telemetry.estimationMode}</span>
                <span className="badge">Confidence: {(telemetry.confidenceScore * 100).toFixed(0)}%</span>
                {telemetry.poorAccuracy ? (
                  <span className="badge badge-rejected">POOR GPS ACCURACY</span>
                ) : null}
              </div>
              <p>
                <strong>Estimated Coordinate:</strong>{' '}
                {telemetry.estimatedCoordinate.latitude.toFixed(6)},{' '}
                {telemetry.estimatedCoordinate.longitude.toFixed(6)}
              </p>
              <p>
                <strong>Raw Coordinate:</strong>{' '}
                {telemetry.rawCoordinate.latitude.toFixed(6)},{' '}
                {telemetry.rawCoordinate.longitude.toFixed(6)} (±
                {telemetry.rawCoordinate.accuracyMeters ?? '?'}m)
              </p>
              <p>
                <strong>Speed / Bearing:</strong> {telemetry.speedMps ?? 0} m/s •{' '}
                {telemetry.bearingDegrees ?? 0}°
              </p>
              {telemetry.estimationNote ? (
                <p className="muted">Note: {telemetry.estimationNote}</p>
              ) : null}
            </div>
          ) : !loadingTelemetry && !telemetryError ? (
            <p className="muted">Select a delivery to inspect live GPS Kalman / Map-Matched / Dead-Reckoning telemetry.</p>
          ) : null}
        </div>
      </div>
    </section>
  );
};
