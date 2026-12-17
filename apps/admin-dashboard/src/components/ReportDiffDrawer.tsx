import React, { useState } from 'react';
import { FeedbackReport, FeedbackReviewStatus, ReviewDecisionPayload } from '../types/feedback';

interface ReportDiffDrawerProps {
  report: FeedbackReport;
  submitting: boolean;
  onClose: () => void;
  onSubmitDecision: (reportId: string, payload: ReviewDecisionPayload) => Promise<void>;
}

function formatCoords(lat?: number | null, lon?: number | null): string {
  if (lat == null || lon == null) {
    return 'Not recorded';
  }
  return `${lat.toFixed(6)}, ${lon.toFixed(6)}`;
}

export const ReportDiffDrawer: React.FC<ReportDiffDrawerProps> = ({
  report,
  submitting,
  onClose,
  onSubmitDecision,
}) => {
  const [reviewReason, setReviewReason] = useState(report.reviewReason ?? '');
  const [applyProposal, setApplyProposal] = useState(Boolean(report.correctionProposal));
  const [validationError, setValidationError] = useState<string | null>(null);

  const handleAction = async (decision: FeedbackReviewStatus) => {
    const trimmed = reviewReason.trim();
    if (!trimmed) {
      setValidationError('Mandatory review reason is required before saving decision.');
      return;
    }
    setValidationError(null);
    await onSubmitDecision(report.id, {
      decision,
      reviewReason: trimmed,
      applyCorrectionProposal: decision === 'VERIFIED' ? applyProposal : false,
    });
  };

  const proposal = report.correctionProposal;

  return (
    <div className="drawer-backdrop" role="dialog" aria-modal="true" aria-label="Report Moderation Detail">
      <div className="drawer-panel">
        <div className="drawer-header">
          <div>
            <h2>Report Moderation #{report.id.slice(0, 8)}</h2>
            <p className="muted">
              Category: <strong>{report.reportCategory}</strong> • Target: {report.targetEntityType} ({report.targetId.slice(0, 8)})
            </p>
          </div>
          <button type="button" className="btn-secondary" onClick={onClose}>
            Close
          </button>
        </div>

        <div className="meta-strip">
          <span className={`badge badge-${report.reviewStatus.toLowerCase()}`}>{report.reviewStatus}</span>
          <span className={`badge badge-${report.targetEligibilityStatus.toLowerCase()}`}>
            {report.targetEligibilityStatus} ({report.corroboratingReporterCount} distinct reporters)
          </span>
          <span className="muted">Geospatial sync: {report.geospatialSyncStatus}</span>
        </div>

        <section className="detail-section">
          <h3>Reporter Description</h3>
          <p>{report.description}</p>
        </section>

        <section className="detail-section">
          <h3>Location Correction Proposal Diff</h3>
          {proposal ? (
            <div className="diff-grid">
              <div className="diff-col">
                <h4>Current Value</h4>
                <p><strong>Coordinates:</strong> {formatCoords(proposal.currentLatitude, proposal.currentLongitude)}</p>
                <p><strong>Entrance ID:</strong> {proposal.currentEntranceId ?? 'Unchanged'}</p>
                <p><strong>Handover Point ID:</strong> {proposal.currentHandoverPointId ?? 'Unchanged'}</p>
                <p><strong>Access Notes:</strong> {proposal.currentAccessNotes ?? 'None'}</p>
              </div>
              <div className="diff-col diff-proposed">
                <h4>Proposed Value</h4>
                <p><strong>Coordinates:</strong> {formatCoords(proposal.proposedLatitude, proposal.proposedLongitude)}</p>
                <p><strong>Entrance ID:</strong> {proposal.proposedEntranceId ?? 'Unchanged'}</p>
                <p><strong>Handover Point ID:</strong> {proposal.proposedHandoverPointId ?? 'Unchanged'}</p>
                <p><strong>Access Notes:</strong> {proposal.proposedAccessNotes ?? 'None'}</p>
                {proposal.supportingMediaId ? (
                  <p><strong>Supporting Media ID:</strong> {proposal.supportingMediaId}</p>
                ) : null}
              </div>
            </div>
          ) : (
            <p className="muted">No structured coordinate/entrance correction proposal attached to this report.</p>
          )}
        </section>

        <section className="detail-section">
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={applyProposal}
              onChange={(e) => setApplyProposal(e.target.checked)}
            />
            <span>Apply correction proposal &amp; sync verification with Geospatial Service on Verify</span>
          </label>

          <label className="field-label" htmlFor="review-reason-input">
            Review Reason (Mandatory)
          </label>
          <textarea
            id="review-reason-input"
            rows={3}
            value={reviewReason}
            onChange={(e) => setReviewReason(e.target.value)}
            placeholder="Explain verification evidence, geospatial check, or rejection reason..."
          />
          {validationError ? <p className="error-text">{validationError}</p> : null}
        </section>

        <div className="drawer-actions">
          <button
            type="button"
            className="btn-verify"
            disabled={submitting}
            onClick={() => handleAction('VERIFIED')}
          >
            Approve &amp; Verify
          </button>
          <button
            type="button"
            className="btn-info"
            disabled={submitting}
            onClick={() => handleAction('NEEDS_MORE_INFORMATION')}
          >
            Request More Info
          </button>
          <button
            type="button"
            className="btn-reject"
            disabled={submitting}
            onClick={() => handleAction('REJECTED')}
          >
            Reject Report
          </button>
        </div>
      </div>
    </div>
  );
};
