import React from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, waitFor } from '@testing-library/react-native';
import { launchImageLibrary } from 'react-native-image-picker';
import { AuthScreen } from '../src/features/authentication/AuthScreen';
import { DestinationSummaryScreen } from '../src/features/destinations/DestinationSummaryScreen';
import { MapPinSelectionScreen } from '../src/features/destinations/MapPinSelectionScreen';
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
});
