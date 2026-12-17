import React from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, waitFor } from '@testing-library/react-native';
import { launchImageLibrary } from 'react-native-image-picker';
import { AuthScreen } from '../src/features/authentication/AuthScreen';
import { DestinationSummaryScreen } from '../src/features/destinations/DestinationSummaryScreen';
import { EntranceSelectionScreen } from '../src/features/destinations/EntranceSelectionScreen';
import { MapPinSelectionScreen } from '../src/features/destinations/MapPinSelectionScreen';
import { HandoverPointSelectionScreen } from '../src/features/handover-points/HandoverPointSelectionScreen';
import { PhotoUploadScreen } from '../src/features/photo-upload/PhotoUploadScreen';
import { useAuthStore } from '../src/store/authStore';
import { useDestinationDraftStore } from '../src/store/destinationDraftStore';

const createdClients: QueryClient[] = [];

function renderWithQuery(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: {
      queries: { retry: false, gcTime: 0 },
      mutations: { retry: false, gcTime: 0 },
    },
  });
  createdClients.push(client);
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

const mockNavigation = {
  navigate: jest.fn(),
  popToTop: jest.fn(),
} as never;

describe('Customer App screens', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(async () => {
    jest.clearAllMocks();
    useDestinationDraftStore.getState().resetDraft();
    await useAuthStore.getState().clearSession();
  });

  afterEach(() => {
    createdClients.splice(0).forEach((c) => c.clear());
    globalThis.fetch = originalFetch;
  });

  it('validates AuthScreen inputs and signs in against real auth endpoint', async () => {
    globalThis.fetch = jest.fn().mockResolvedValue({
      ok: true,
      status: 200,
      text: async () =>
        JSON.stringify({
          accessToken: 'jwt-ok',
          refreshToken: 'rt-ok',
          tokenType: 'Bearer',
          expiresInSeconds: 900,
          user: {
            id: 'u-1',
            name: 'Priya',
            email: 'priya@example.com',
            role: 'CUSTOMER',
            preferredLanguage: 'en',
            createdAt: '2026-12-16T00:00:00Z',
            updatedAt: '2026-12-16T00:00:00Z',
          },
        }),
    }) as unknown as typeof fetch;

    const { getByTestId, getByText } = renderWithQuery(<AuthScreen />);

    fireEvent.press(getByTestId('btn-auth-submit'));
    expect(getByText('Email is required')).toBeTruthy();

    fireEvent.changeText(getByTestId('input-email'), 'priya@example.com');
    fireEvent.changeText(getByTestId('input-password'), 'StrongPass123!');
    fireEvent.press(getByTestId('btn-auth-submit'));

    await waitFor(() => {
      expect(useAuthStore.getState().accessToken).toBe('jwt-ok');
    });
  });

  it('supports manual coordinate adjustment and validation on MapPinSelectionScreen', () => {
    const { getByTestId, getByText } = renderWithQuery(
      <MapPinSelectionScreen navigation={mockNavigation} route={{} as never} />
    );

    fireEvent.changeText(getByTestId('input-latitude'), '95');
    fireEvent.press(getByTestId('btn-pin-continue'));
    expect(getByText('Latitude must be between -90 and 90')).toBeTruthy();

    fireEvent.changeText(getByTestId('input-latitude'), '12.9717');
    fireEvent.changeText(getByTestId('input-longitude'), '77.6419');
    fireEvent.press(getByTestId('btn-pin-continue'));

    expect(useDestinationDraftStore.getState().coordinate.latitude).toBe(12.9717);
    expect(useDestinationDraftStore.getState().coordinate.longitude).toBe(77.6419);
    expect((mockNavigation as { navigate: jest.Mock }).navigate).toHaveBeenCalledWith(
      'AddressDetails'
    );
  });

  it('previews and stages local reference photo without fake uploads on PhotoUploadScreen', async () => {
    (launchImageLibrary as jest.Mock).mockResolvedValueOnce({
      assets: [
        {
          uri: 'file:///tmp/gate2.jpg',
          fileName: 'gate2.jpg',
          type: 'image/jpeg',
          fileSize: 204800,
          width: 1024,
          height: 768,
        },
      ],
    });

    const { getByTestId } = renderWithQuery(
      <PhotoUploadScreen navigation={mockNavigation} route={{} as never} />
    );

    fireEvent.press(getByTestId('btn-pick-photo'));

    await waitFor(() => {
      expect(getByTestId('staged-photo-preview')).toBeTruthy();
    });

    expect(useDestinationDraftStore.getState().stagedPhoto).toMatchObject({
      uri: 'file:///tmp/gate2.jpg',
      mimeType: 'image/jpeg',
      uploadStatus: 'LOCAL_STAGED',
    });
  });

  it('saves destination via POST /destinations on DestinationSummaryScreen', async () => {
    useDestinationDraftStore.getState().patchDraft({
      name: 'Home',
      address: '100 Feet Road, Indiranagar',
      buildingName: 'Green Residency',
      flatNumber: 'B-402',
      coordinate: { latitude: 12.9717, longitude: 77.6419, accuracyMeters: 5 },
    });

    globalThis.fetch = jest.fn().mockResolvedValue({
      ok: true,
      status: 201,
      text: async () =>
        JSON.stringify({
          id: 'dest-1',
          customerId: 'u-1',
          name: 'Home',
          address: '100 Feet Road, Indiranagar',
          buildingName: 'Green Residency',
          flatNumber: 'B-402',
          coordinate: { latitude: 12.9717, longitude: 77.6419, accuracyMeters: 5 },
          verificationStatus: 'UNVERIFIED',
          createdAt: '2026-12-16T00:00:00Z',
          updatedAt: '2026-12-16T00:00:00Z',
        }),
    }) as unknown as typeof fetch;

    const { getByTestId } = renderWithQuery(
      <DestinationSummaryScreen navigation={mockNavigation} route={{} as never} />
    );

    fireEvent.press(getByTestId('btn-save-destination'));

    await waitFor(() => {
      expect(getByTestId('saved-destination-card')).toBeTruthy();
    });
  });

  it('uploads staged photo via upload-url -> binary PUT -> confirm when saving destination', async () => {
    useDestinationDraftStore.getState().patchDraft({
      name: 'Office Gate',
      address: 'MG Road, Bengaluru',
      preferredEntranceId: 'ent-1',
      preferredHandoverPointId: 'hp-1',
      coordinate: { latitude: 12.975, longitude: 77.605, accuracyMeters: 5 },
      stagedPhoto: {
        uri: 'file:///tmp/gate-front.png',
        fileName: 'gate-front.png',
        mimeType: 'image/png',
        fileSizeBytes: 12345,
        caption: 'North security cabin',
        category: 'HANDOVER_POINT',
        uploadStatus: 'LOCAL_STAGED',
      },
    });

    const mockBlob = { size: 12345 };
    const fetchMock = jest.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
      const target = typeof url === 'string' ? url : url.toString();
      if (target.endsWith('/destinations') && init?.method === 'POST') {
        return {
          ok: true,
          status: 201,
          text: async () =>
            JSON.stringify({
              id: 'dest-99',
              customerId: 'u-1',
              name: 'Office Gate',
              address: 'MG Road, Bengaluru',
              coordinate: { latitude: 12.975, longitude: 77.605, accuracyMeters: 5 },
              preferredEntranceId: 'ent-1',
              preferredHandoverPointId: 'hp-1',
              verificationStatus: 'UNVERIFIED',
              createdAt: '2026-12-16T00:00:00Z',
              updatedAt: '2026-12-16T00:00:00Z',
            }),
        };
      }
      if (target === 'file:///tmp/gate-front.png') {
        return {
          ok: true,
          status: 200,
          blob: async () => mockBlob,
        };
      }
      if (target.endsWith('/media/upload-url') && init?.method === 'POST') {
        return {
          ok: true,
          status: 201,
          text: async () =>
            JSON.stringify({
              mediaId: 'med-77',
              category: 'HANDOVER_POINT',
              uploadUrl: 'http://10.0.2.2:9000/locator-media/med-77.png?X-Amz-Signature=abc',
              storageKey: 'media/handover_point/2026/12/med-77.png',
              expiresAt: '2026-12-16T00:05:00Z',
            }),
        };
      }
      if (target.startsWith('http://10.0.2.2:9000/locator-media/med-77.png') && init?.method === 'PUT') {
        return {
          ok: true,
          status: 200,
        };
      }
      if (target.endsWith('/media/med-77/confirm') && init?.method === 'POST') {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              id: 'med-77',
              ownerId: 'u-1',
              category: 'HANDOVER_POINT',
              destinationId: 'dest-99',
              entranceId: 'ent-1',
              handoverPointId: 'hp-1',
              storageKey: 'media/handover_point/2026/12/med-77.png',
              thumbnailStorageKey: 'thumbnails/med-77.png',
              contentType: 'image/png',
              fileSizeBytes: 12345,
              sha256Checksum: 'abcdef1234567890abcdef1234567890',
              description: 'North security cabin',
              uploadStatus: 'CONFIRMED',
              analysisStatus: 'PENDING',
              downloadUrl: 'http://10.0.2.2:9000/signed-get',
              thumbnailUrl: 'http://10.0.2.2:9000/signed-thumb',
              createdAt: '2026-12-16T00:00:00Z',
              updatedAt: '2026-12-16T00:00:00Z',
            }),
        };
      }
      throw new Error(`Unexpected fetch call: ${init?.method ?? 'GET'} ${target}`);
    });
    globalThis.fetch = fetchMock as unknown as typeof fetch;

    const { getByTestId } = renderWithQuery(
      <DestinationSummaryScreen navigation={mockNavigation} route={{} as never} />
    );

    fireEvent.press(getByTestId('btn-save-destination'));

    await waitFor(() => {
      expect(getByTestId('summary-uploaded-media-id')).toBeTruthy();
    });

    expect(useDestinationDraftStore.getState().stagedPhoto?.uploadStatus).toBe('UPLOADED');
    expect(useDestinationDraftStore.getState().stagedPhoto?.mediaId).toBe('med-77');
    expect(fetchMock).toHaveBeenCalledTimes(5);
  });

  it('displays ranked handover recommendations, override advisories, and allows selection on HandoverPointSelectionScreen', async () => {
    useDestinationDraftStore.getState().patchDraft({
      buildingId: 'bld-1',
      editingDestinationId: 'dest-1',
      activeDeliveryId: 'del-1',
      coordinate: { latitude: 12.9716, longitude: 77.5946, accuracyMeters: 5 },
    });

    globalThis.fetch = jest.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
      const target = typeof url === 'string' ? url : url.toString();
      if (target.includes('/geospatial/buildings/bld-1/handover-points')) {
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify([]),
        };
      }
      if (target.endsWith('/handover/recommendations') && init?.method === 'POST') {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              recommendationId: 'rec-1',
              destinationId: 'dest-1',
              recommendedHandoverPointId: 'hp-safe',
              customerPreferenceOverridden: true,
              overrideReason: "Customer-preferred handover point 'West Gate' was excluded: Gate closed",
              candidates: [
                {
                  handoverPointId: 'hp-safe',
                  name: 'Main Security Cabin',
                  pointType: 'SECURITY_CABIN',
                  rank: 1,
                  score: 0.91,
                  verificationStatus: 'VERIFIED',
                  accessible: true,
                  customerPreferred: false,
                  distanceMeters: 18,
                  restrictions: [],
                  navigationInstructions: 'Drop at Gate 1 guard desk',
                  explanation: '18m away; Accessible; Verified location.',
                },
              ],
              excludedCandidates: [
                {
                  handoverPointId: 'hp-closed',
                  name: 'West Gate',
                  pointType: 'MAIN_GATE',
                  verificationStatus: 'VERIFIED',
                  customerPreferred: true,
                  restrictions: ['Gate closed'],
                  exclusionReason: 'Access is restricted',
                },
              ],
              generatedAt: '2026-12-16T00:00:00Z',
            }),
        };
      }
      if (target.endsWith('/handover/select') && init?.method === 'POST') {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              selectionId: 'sel-1',
              deliveryId: 'del-1',
              destinationId: 'dest-1',
              handoverPointId: 'hp-safe',
              overrideCustomerPreference: true,
              selectedAt: '2026-12-16T00:00:01Z',
            }),
        };
      }
      throw new Error(`Unexpected fetch: ${init?.method ?? 'GET'} ${target}`);
    }) as unknown as typeof fetch;

    const { getByTestId } = renderWithQuery(
      <HandoverPointSelectionScreen navigation={mockNavigation} route={{} as never} />
    );

    await waitFor(() => {
      expect(getByTestId('handover-override-banner')).toBeTruthy();
      expect(getByTestId('top-recommended-badge')).toBeTruthy();
      expect(getByTestId('excluded-handover-section')).toBeTruthy();
    });

    fireEvent.press(getByTestId('handover-card-hp-safe'));
    expect(useDestinationDraftStore.getState().preferredHandoverPointId).toBe('hp-safe');
    expect(useDestinationDraftStore.getState().selectedHandoverName).toBe('Main Security Cabin');
  });

  it('displays three entrances and selects the customer-chosen gate on EntranceSelectionScreen', async () => {
    useDestinationDraftStore.getState().patchDraft({
      buildingId: 'bld-green',
      coordinate: { latitude: 12.9718, longitude: 77.6412, accuracyMeters: 5 },
    });

    globalThis.fetch = jest.fn(async (url: RequestInfo | URL) => {
      const target = typeof url === 'string' ? url : url.toString();
      if (target.includes('/geospatial/buildings/bld-green/entrances')) {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify([
              {
                id: 'ent-1',
                buildingId: 'bld-green',
                name: 'Green Residency North Gate',
                entranceType: 'MAIN_GATE',
                coordinate: { latitude: 12.9721, longitude: 77.6410 },
                verificationStatus: 'VERIFIED',
              },
              {
                id: 'ent-2',
                buildingId: 'bld-green',
                name: 'Green Residency East Delivery Gate',
                entranceType: 'DELIVERY_ENTRANCE',
                coordinate: { latitude: 12.9719, longitude: 77.6419 },
                verificationStatus: 'VERIFIED',
              },
              {
                id: 'ent-3',
                buildingId: 'bld-green',
                name: 'Green Residency South Service Gate',
                entranceType: 'SECURITY_CABIN',
                coordinate: { latitude: 12.9712, longitude: 77.6411 },
                verificationStatus: 'UNVERIFIED',
              },
            ]),
        };
      }
      throw new Error(`Unexpected fetch: ${target}`);
    }) as unknown as typeof fetch;

    const { getByTestId, getByText } = renderWithQuery(
      <EntranceSelectionScreen navigation={mockNavigation} route={{} as never} />
    );

    await waitFor(() => {
      expect(getByText('Green Residency North Gate')).toBeTruthy();
      expect(getByText('Green Residency East Delivery Gate')).toBeTruthy();
      expect(getByText('Green Residency South Service Gate')).toBeTruthy();
    });

    fireEvent.press(getByTestId('entrance-card-ent-2'));
    expect(useDestinationDraftStore.getState().preferredEntranceId).toBe('ent-2');
    expect(useDestinationDraftStore.getState().selectedEntranceName).toBe(
      'Green Residency East Delivery Gate',
    );
  });
});
