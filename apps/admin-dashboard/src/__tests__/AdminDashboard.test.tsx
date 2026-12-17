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

  it('loads geospatial explorer verification, live delivery telemetry, and system health views', async () => {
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
            items: [],
            pagination: { page: 0, size: 25, totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false },
          }),
        };
      }
      if (url.includes('/geospatial/buildings/bld-1/details')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            building: {
              id: 'bld-1',
              name: 'Skyline Residency',
              address: 'MG Road',
              category: 'APARTMENT_COMPLEX',
              centroid: { latitude: 12.9716, longitude: 77.5946 },
              verificationStatus: 'UNVERIFIED',
              createdAt: '2026-12-16T00:00:00Z',
              updatedAt: '2026-12-16T00:00:00Z',
            },
            entrances: [
              {
                id: 'ent-1',
                buildingId: 'bld-1',
                name: 'Gate 3',
                entranceType: 'MAIN_GATE',
                coordinate: { latitude: 12.9718, longitude: 77.5948 },
                verificationStatus: 'PENDING_REVIEW',
                confidenceScore: 0.7,
              },
            ],
            handoverPoints: [],
          }),
        };
      }
      if (url.includes('/geospatial/buildings')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            items: [
              {
                id: 'bld-1',
                name: 'Skyline Residency',
                address: 'MG Road',
                category: 'APARTMENT_COMPLEX',
                centroid: { latitude: 12.9716, longitude: 77.5946 },
                verificationStatus: 'UNVERIFIED',
                createdAt: '2026-12-16T00:00:00Z',
                updatedAt: '2026-12-16T00:00:00Z',
              },
            ],
            pagination: { page: 0, size: 30, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false },
          }),
        };
      }
      if (url.endsWith('/geospatial/verifications') && init?.method === 'PATCH') {
        return { ok: true, status: 200, json: async () => ({ status: 'VERIFIED' }) };
      }
      if (url.includes('/deliveries?')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            items: [
              {
                id: 'del-9999-8888',
                customerId: 'cust-1',
                deliveryPartnerId: 'part-1',
                destinationId: 'dest-1',
                status: 'EN_ROUTE',
                createdAt: '2026-12-16T10:00:00Z',
              },
            ],
            pagination: { page: 0, size: 30, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false },
          }),
        };
      }
      if (url.includes('/locations/deliveries/del-9999-8888/live')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            deliveryId: 'del-9999-8888',
            deliveryPartnerId: 'part-1',
            rawCoordinate: { latitude: 12.9701, longitude: 77.5902, accuracyMeters: 8.5 },
            estimatedCoordinate: { latitude: 12.9703, longitude: 77.5904, accuracyMeters: 5.0 },
            confidenceScore: 0.91,
            source: 'GPS',
            estimationMode: 'MAP_MATCHED',
            speedMps: 6.2,
            bearingDegrees: 45,
            poorAccuracy: false,
            estimationNote: 'Snapped to entrance corridor',
            recordedAt: '2026-12-16T10:01:00Z',
            updatedAt: '2026-12-16T10:01:02Z',
          }),
        };
      }
      if (url.includes('/health/')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({ status: 'UP' }),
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
      expect(screen.getByRole('button', { name: /Geospatial & Verification/i })).toBeTruthy();
    });

    // Geospatial Explorer + Verification PATCH
    fireEvent.click(screen.getByRole('button', { name: /Geospatial & Verification/i }));
    await waitFor(() => {
      expect(screen.getByText(/Skyline Residency/i)).toBeTruthy();
    });
    fireEvent.click(screen.getByRole('button', { name: /Inspect Building/i }));
    await waitFor(() => {
      expect(screen.getByText(/Gate 3 \(MAIN_GATE\)/i)).toBeTruthy();
    });
    fireEvent.click(screen.getByRole('button', { name: /Approve Entrance/i }));
    await waitFor(() => {
      expect(mockFetch).toHaveBeenCalledWith(
        expect.stringContaining('/geospatial/verifications'),
        expect.objectContaining({ method: 'PATCH' }),
      );
    });

    // Live Deliveries & Telemetry
    fireEvent.click(screen.getByRole('button', { name: /Deliveries & Telemetry/i }));
    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Track Live Location/i })).toBeTruthy();
    });
    fireEvent.click(screen.getByRole('button', { name: /Track Live Location/i }));
    await waitFor(() => {
      expect(screen.getByText(/Mode: MAP_MATCHED/i)).toBeTruthy();
      expect(screen.getByText(/Snapped to entrance corridor/i)).toBeTruthy();
    });

    // System Health
    fireEvent.click(screen.getByRole('button', { name: /System Health/i }));
    await waitFor(() => {
      expect(screen.getByText(/Operational services: 12 \/ 12/i)).toBeTruthy();
    });
  });
});
