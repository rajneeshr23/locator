import React, { useState } from 'react';
import {
  GeospatialBuilding,
  GeospatialBuildingDetails,
  GeospatialEntityType,
  VerificationStatus,
} from '../types/feedback';

interface GeospatialExplorerViewProps {
  buildings: GeospatialBuilding[];
  selectedDetails: GeospatialBuildingDetails | null;
  searchQuery: string;
  loading: boolean;
  verifying: boolean;
  errorMessage: string | null;
  onSearchChange: (q: string) => void;
  onSelectBuilding: (buildingId: string) => void;
  onVerifyEntity: (payload: {
    entityType: GeospatialEntityType;
    entityId: string;
    status: VerificationStatus;
    reason: string;
  }) => Promise<void>;
}

export const GeospatialExplorerView: React.FC<GeospatialExplorerViewProps> = ({
  buildings,
  selectedDetails,
  searchQuery,
  loading,
  verifying,
  errorMessage,
  onSearchChange,
  onSelectBuilding,
  onVerifyEntity,
}) => {
  const [reason, setReason] = useState('Verified during admin geospatial review');

  const triggerVerify = async (
    entityType: GeospatialEntityType,
    entityId: string,
    status: VerificationStatus,
  ) => {
    await onVerifyEntity({
      entityType,
      entityId,
      status,
      reason: reason.trim() || `Marked ${status} by admin`,
    });
  };

  return (
    <section className="panel">
      <div className="toolbar">
        <h2>Geospatial Verification &amp; Building Explorer</h2>
        <input
          type="text"
          aria-label="Search buildings"
          placeholder="Search building name or address..."
          value={searchQuery}
          onChange={(e) => onSearchChange(e.target.value)}
        />
      </div>

      {loading ? <p>Loading geospatial buildings...</p> : null}
      {errorMessage ? <p className="error-text">{errorMessage}</p> : null}

      <div className="diff-grid">
        <div className="report-list">
          {buildings.length === 0 ? (
            <p className="muted">No buildings found.</p>
          ) : (
            buildings.map((b) => (
              <article key={b.id} className="report-card">
                <div className="report-card-top">
                  <strong>{b.name}</strong>
                  <span className={`badge badge-${b.verificationStatus.toLowerCase()}`}>
                    {b.verificationStatus}
                  </span>
                </div>
                <p className="muted">
                  {b.address} • {b.category}
                </p>
                <div className="report-card-footer">
                  <span className="muted">
                    {b.centroid.latitude.toFixed(5)}, {b.centroid.longitude.toFixed(5)}
                  </span>
                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => onSelectBuilding(b.id)}
                  >
                    Inspect Building
                  </button>
                </div>
              </article>
            ))
          )}
        </div>

        <div className="panel">
          {selectedDetails ? (
            <div className="report-list">
              <div className="report-card-top">
                <h3>{selectedDetails.building.name}</h3>
                <span className={`badge badge-${selectedDetails.building.verificationStatus.toLowerCase()}`}>
                  {selectedDetails.building.verificationStatus}
                </span>
              </div>

              <label className="field-label" htmlFor="geo-verify-reason">
                Verification Decision Reason
              </label>
              <input
                id="geo-verify-reason"
                type="text"
                value={reason}
                onChange={(e) => setReason(e.target.value)}
              />

              <div className="drawer-actions">
                <button
                  type="button"
                  className="btn-verify"
                  disabled={verifying}
                  onClick={() =>
                    triggerVerify('BUILDING', selectedDetails.building.id, 'VERIFIED')
                  }
                >
                  Verify Building
                </button>
                <button
                  type="button"
                  className="btn-reject"
                  disabled={verifying}
                  onClick={() =>
                    triggerVerify('BUILDING', selectedDetails.building.id, 'REJECTED')
                  }
                >
                  Reject Building
                </button>
              </div>

              <h4>Entrances ({selectedDetails.entrances.length})</h4>
              {selectedDetails.entrances.map((ent) => (
                <div key={ent.id} className="report-card">
                  <div className="report-card-top">
                    <strong>
                      {ent.name} ({ent.entranceType})
                    </strong>
                    <span className={`badge badge-${ent.verificationStatus.toLowerCase()}`}>
                      {ent.verificationStatus}
                    </span>
                  </div>
                  <p className="muted">
                    {ent.coordinate.latitude.toFixed(5)}, {ent.coordinate.longitude.toFixed(5)}
                  </p>
                  <div className="drawer-actions">
                    <button
                      type="button"
                      className="btn-verify"
                      disabled={verifying}
                      onClick={() => triggerVerify('ENTRANCE', ent.id, 'VERIFIED')}
                    >
                      Approve Entrance
                    </button>
                    <button
                      type="button"
                      className="btn-reject"
                      disabled={verifying}
                      onClick={() => triggerVerify('ENTRANCE', ent.id, 'REJECTED')}
                    >
                      Reject Entrance
                    </button>
                  </div>
                </div>
              ))}

              <h4>Handover Points ({selectedDetails.handoverPoints.length})</h4>
              {selectedDetails.handoverPoints.map((hp) => (
                <div key={hp.id} className="report-card">
                  <div className="report-card-top">
                    <strong>
                      {hp.name} ({hp.pointType})
                    </strong>
                    <span className={`badge badge-${hp.verificationStatus.toLowerCase()}`}>
                      {hp.verificationStatus}
                    </span>
                  </div>
                  {hp.navigationInstructions ? <p>{hp.navigationInstructions}</p> : null}
                  <div className="drawer-actions">
                    <button
                      type="button"
                      className="btn-verify"
                      disabled={verifying}
                      onClick={() => triggerVerify('HANDOVER_POINT', hp.id, 'VERIFIED')}
                    >
                      Approve Handover
                    </button>
                    <button
                      type="button"
                      className="btn-reject"
                      disabled={verifying}
                      onClick={() => triggerVerify('HANDOVER_POINT', hp.id, 'REJECTED')}
                    >
                      Reject Handover
                    </button>
                  </div>
                </div>
              ))}
            </div>
          ) : (
            <p className="muted">Select a building to inspect its entrances, handover points, and verification state.</p>
          )}
        </div>
      </div>
    </section>
  );
};
