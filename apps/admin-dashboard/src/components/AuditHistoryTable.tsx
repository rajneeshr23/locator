import React from 'react';
import { FeedbackAuditEntry } from '../types/feedback';

interface AuditHistoryTableProps {
  entries: FeedbackAuditEntry[];
  reportFilter: string;
  onChangeReportFilter: (value: string) => void;
}

export const AuditHistoryTable: React.FC<AuditHistoryTableProps> = ({
  entries,
  reportFilter,
  onChangeReportFilter,
}) => {
  return (
    <section className="panel">
      <div className="toolbar">
        <h2>Immutable Feedback &amp; Location Audit History</h2>
        <input
          type="text"
          aria-label="Filter by Report ID"
          placeholder="Filter by Report UUID..."
          value={reportFilter}
          onChange={(e) => onChangeReportFilter(e.target.value)}
        />
      </div>

      {entries.length === 0 ? (
        <p className="muted">No audit records match the current filter.</p>
      ) : (
        <div className="table-wrap">
          <table className="audit-table">
            <thead>
              <tr>
                <th>Timestamp</th>
                <th>Report</th>
                <th>Actor</th>
                <th>Transition</th>
                <th>Reason</th>
                <th>Changed Fields</th>
                <th>Correlation ID</th>
              </tr>
            </thead>
            <tbody>
              {entries.map((entry) => (
                <tr key={entry.id}>
                  <td>{new Date(entry.createdAt).toLocaleString()}</td>
                  <td>{entry.reportId.slice(0, 8)}</td>
                  <td>
                    {entry.actorRole} ({entry.actorId.slice(0, 8)})
                  </td>
                  <td>
                    {entry.previousStatus ?? 'NEW'} &rarr; <strong>{entry.newStatus}</strong>
                  </td>
                  <td>{entry.reason}</td>
                  <td>
                    <code className="json-cell">{entry.changedFieldsJson}</code>
                  </td>
                  <td className="muted">{entry.correlationId.slice(0, 8)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
};
