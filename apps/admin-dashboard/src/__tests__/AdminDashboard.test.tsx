import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import App from '../App';

describe('Admin Moderation Dashboard', () => {
  const originalFetch = globalThis.fetch;

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('rejects non-admin users during login and blocks dashboard access', async () => {
    globalThis.fetch = vi.fn().mockResolvedValueOnce({
      ok: true,
      status: 200,
      json: async () => ({
        accessToken: 'customer-jwt',
        refreshToken: 'rt',
        user: { id: 'u1', name: 'Cust', email: 'cust@locator.dev', role: 'CUSTOMER' },
      }),
    }) as unknown as typeof fetch;

    render(<App />);
    fireEvent.change(screen.getByLabelText(/Admin Email/i), { target: { value: 'cust@locator.dev' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'Pass123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Sign In as Admin/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(/ADMIN role is required/i);
    });
  });

  it('authenticates ADMIN, loads flagged queue, opens diff drawer, approves correction, and loads audit history', async () => {
    const mockFetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/auth/login')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            accessToken: 'admin-jwt',
            refreshToken: 'admin-rt',
            user: { id: 'admin-1', name: 'Ops Admin', email: 'admin@locator.dev', role: 'ADMIN' },
          }),
        };
      }
      if (url.includes('/feedback/admin/queue')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            items: [
              {
                id: 'rep-1111-2222',
                reporterId: 'p1',
                reporterRole: 'DELIVERY_PARTNER',
                targetId: 'ent-1111',
                targetEntityType: 'ENTRANCE',
                reportCategory: 'INCORRECT_ENTRANCE',
                description: 'North Gate closed; shift to East Gate',
                reviewStatus: 'PENDING_REVIEW',
                correctionProposal: {
                  currentLatitude: 12.971,
                  currentLongitude: 77.594,
                  currentAccessNotes: 'North Gate',
                  proposedLatitude: 12.972,
                  proposedLongitude: 77.595,
                  proposedAccessNotes: 'East Gate',
                },
                proposalApplied: false,
                geospatialSyncStatus: 'NOT_APPLICABLE',
                targetEligibilityStatus: 'ELIGIBLE_FOR_REVIEW',
                corroboratingReporterCount: 3,
                createdAt: '2026-12-16T10:00:00Z',
                updatedAt: '2026-12-16T10:00:00Z',
              },
            ],
            pagination: { page: 0, size: 25, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false },
          }),
        };
      }
      if (url.endsWith('/feedback/reports/rep-1111-2222')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            id: 'rep-1111-2222',
            reporterId: 'p1',
            reporterRole: 'DELIVERY_PARTNER',
            targetId: 'ent-1111',
            targetEntityType: 'ENTRANCE',
            reportCategory: 'INCORRECT_ENTRANCE',
            description: 'North Gate closed; shift to East Gate',
            reviewStatus: 'PENDING_REVIEW',
            correctionProposal: {
              currentLatitude: 12.971,
              currentLongitude: 77.594,
              currentAccessNotes: 'North Gate',
              proposedLatitude: 12.972,
              proposedLongitude: 77.595,
              proposedAccessNotes: 'East Gate',
            },
            proposalApplied: false,
            geospatialSyncStatus: 'NOT_APPLICABLE',
            targetEligibilityStatus: 'ELIGIBLE_FOR_REVIEW',
            corroboratingReporterCount: 3,
            createdAt: '2026-12-16T10:00:00Z',
            updatedAt: '2026-12-16T10:00:00Z',
          }),
        };
      }
      if (url.endsWith('/feedback/admin/reports/rep-1111-2222/review') && init?.method === 'POST') {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            id: 'rep-1111-2222',
            reporterId: 'p1',
            reporterRole: 'DELIVERY_PARTNER',
            targetId: 'ent-1111',
            targetEntityType: 'ENTRANCE',
            reportCategory: 'INCORRECT_ENTRANCE',
            description: 'North Gate closed; shift to East Gate',
            reviewStatus: 'VERIFIED',
            reviewReason: 'Confirmed by 3 independent drivers',
            proposalApplied: true,
            geospatialSyncStatus: 'APPLIED',
            targetEligibilityStatus: 'RESOLVED',
            corroboratingReporterCount: 3,
            createdAt: '2026-12-16T10:00:00Z',
            updatedAt: '2026-12-16T10:05:00Z',
          }),
        };
      }
      if (url.includes('/feedback/admin/audit-history')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            items: [
              {
                id: 'aud-1',
                reportId: 'rep-1111-2222',
                targetId: 'ent-1111',
                actorId: 'admin-1',
                actorRole: 'ADMIN',
                previousStatus: 'PENDING_REVIEW',
                newStatus: 'VERIFIED',
                changedFieldsJson: '{"geospatialSyncStatus":"APPLIED"}',
                reason: 'Confirmed by 3 independent drivers',
                correlationId: 'corr-123456',
                createdAt: '2026-12-16T10:05:00Z',
              },
            ],
            pagination: { page: 0, size: 50, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false },
          }),
        };
      }
      return { ok: false, status: 404, json: async () => ({ message: 'Not found' }) };
    });

    globalThis.fetch = mockFetch as unknown as typeof fetch;

    render(<App />);
    fireEvent.change(screen.getByLabelText(/Admin Email/i), { target: { value: 'admin@locator.dev' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'AdminPass123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Sign In as Admin/i }));

    await waitFor(() => {
      expect(screen.getByText(/North Gate closed; shift to East Gate/i)).toBeTruthy();
      expect(screen.getByText(/ELIGIBLE_FOR_REVIEW \(3\)/i)).toBeTruthy();
    });

    fireEvent.click(screen.getByRole('button', { name: /Inspect & Review/i }));
    await waitFor(() => {
      expect(screen.getByText(/Location Correction Proposal Diff/i)).toBeTruthy();
      expect(screen.getByText(/12.972000, 77.595000/)).toBeTruthy();
    });

    // Mandatory review reason check
    fireEvent.click(screen.getByRole('button', { name: /Approve & Verify/i }));
    expect(screen.getByText(/Mandatory review reason is required/i)).toBeTruthy();

    fireEvent.change(screen.getByLabelText(/Review Reason/i), {
      target: { value: 'Confirmed by 3 independent drivers' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Approve & Verify/i }));

    await waitFor(() => {
      expect(screen.getByText(/Geospatial sync: APPLIED/i)).toBeTruthy();
    });

    fireEvent.click(screen.getByRole('button', { name: /Close/i }));
    fireEvent.click(screen.getByRole('button', { name: /Audit History/i }));

    await waitFor(() => {
      expect(screen.getByText(/Confirmed by 3 independent drivers/i)).toBeTruthy();
      expect(screen.getByText(/geospatialSyncStatus/i)).toBeTruthy();
    });
  });
});
