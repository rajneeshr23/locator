import React from 'react';
import { PermissionsAndroid, Platform } from 'react-native';
import { fireEvent, render, waitFor } from '@testing-library/react-native';
import { DeliveryChatScreen } from '../src/features/communication/DeliveryChatScreen';
import { useAuthStore } from '../src/store/authStore';

const mockNav = { navigate: jest.fn(), popToTop: jest.fn() } as never;

describe('DeliveryChatScreen (Customer App)', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(async () => {
    jest.clearAllMocks();
    await useAuthStore.getState().setSession({
      accessToken: 'cust-jwt',
      refreshToken: 'cust-rt',
      tokenType: 'Bearer',
      expiresInSeconds: 900,
      user: {
        id: 'cust-1',
        name: 'Priya',
        email: 'priya@locator.dev',
        role: 'CUSTOMER',
        preferredLanguage: 'en',
        createdAt: '2026-12-16T00:00:00Z',
        updatedAt: '2026-12-16T00:00:00Z',
      },
    });
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it('loads dual-language messages, delivery status ticks, quick templates, and sends message', async () => {
    const fetchMock = jest.fn(async (url: string, init?: RequestInit) => {
      if (url.includes('/communications/conversations/by-delivery/del-1')) {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              id: 'conv-1',
              deliveryId: 'del-1',
              customerId: 'cust-1',
              deliveryPartnerId: 'part-1',
              customerLanguage: 'en',
              partnerLanguage: 'hi',
              status: 'ACTIVE',
              createdAt: '2026-12-16T00:00:00Z',
              updatedAt: '2026-12-16T00:00:00Z',
            }),
        };
      }
      if (url.includes('/communications/conversations/conv-1/messages') && (!init?.method || init.method === 'GET')) {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              items: [
                {
                  id: 'm-1',
                  conversationId: 'conv-1',
                  deliveryId: 'del-1',
                  senderId: 'part-1',
                  senderRole: 'DELIVERY_PARTNER',
                  originalText: 'मैं Gate 3 पर हूँ',
                  sourceLanguage: 'hi',
                  translatedText: 'I am at Gate 3',
                  targetLanguage: 'en',
                  translationStatus: 'TRANSLATED',
                  preservedEntities: ['Gate 3'],
                  deliveryStatus: 'DELIVERED',
                  createdAt: '2026-12-16T00:01:00Z',
                },
              ],
              pagination: { page: 0, size: 50, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false },
            }),
        };
      }
      if (url.includes('/translations/templates')) {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              language: 'en',
              supportedLanguages: ['en', 'hi'],
              templates: [
                {
                  key: 'meet_at_entrance',
                  category: 'ENTRANCE',
                  language: 'en',
                  template: 'Please meet at {entrance_name}.',
                  renderedText: 'Please meet at North Gate.',
                  placeholders: ['entrance_name'],
                  supportedLanguages: ['en', 'hi'],
                },
              ],
            }),
        };
      }
      if (url.includes('/communications/messages/m-1/status')) {
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify({ id: 'm-1', deliveryStatus: 'READ' }),
        };
      }
      if (url.includes('/communications/conversations/conv-1/messages') && init?.method === 'POST') {
        return {
          ok: true,
          status: 201,
          text: async () =>
            JSON.stringify({
              id: 'm-2',
              conversationId: 'conv-1',
              deliveryId: 'del-1',
              senderId: 'cust-1',
              senderRole: 'CUSTOMER',
              originalText: 'Please meet at North Gate.',
              sourceLanguage: 'en',
              translatedText: 'कृपया North Gate पर मिलें।',
              targetLanguage: 'hi',
              translationStatus: 'TRANSLATED',
              preservedEntities: ['North Gate'],
              deliveryStatus: 'SENT',
              createdAt: '2026-12-16T00:02:00Z',
            }),
        };
      }
      return { ok: false, status: 404, text: async () => '{}' };
    });

    globalThis.fetch = fetchMock as unknown as typeof fetch;

    const { getByTestId, getByText } = render(
      <DeliveryChatScreen
        navigation={mockNav}
        route={{ key: 'DeliveryChat', name: 'DeliveryChat', params: { deliveryId: 'del-1', entranceName: 'North Gate' } }}
      />,
    );

    await waitFor(() => {
      expect(getByText('मैं Gate 3 पर हूँ')).toBeTruthy();
      expect(getByText('I am at Gate 3')).toBeTruthy();
      expect(getByText('✓✓ Delivered')).toBeTruthy();
      expect(getByTestId('template-chip-meet_at_entrance')).toBeTruthy();
    });

    fireEvent.press(getByTestId('template-chip-meet_at_entrance'));
    fireEvent.press(getByTestId('btn-send-chat'));

    await waitFor(() => {
      expect(getByText('कृपया North Gate पर मिलें।')).toBeTruthy();
      expect(getByText('✓ Sent')).toBeTruthy();
    });
  });

  it('shows explicit microphone privacy disclosure and triggers text-only fallback on voice outage', async () => {
    const originalOs = Platform.OS;
    Object.defineProperty(Platform, 'OS', { value: 'android', configurable: true });
    const requestSpy = jest
      .spyOn(PermissionsAndroid, 'request')
      .mockResolvedValue(PermissionsAndroid.RESULTS.GRANTED);
    try {

    globalThis.fetch = jest.fn(async (url: string) => {
      if (url.includes('/communications/conversations/by-delivery/del-2')) {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              id: 'conv-2',
              deliveryId: 'del-2',
              customerId: 'cust-1',
              deliveryPartnerId: 'part-1',
              customerLanguage: 'en',
              partnerLanguage: 'hi',
              status: 'ACTIVE',
              createdAt: '2026-12-16T00:00:00Z',
              updatedAt: '2026-12-16T00:00:00Z',
            }),
        };
      }
      if (url.includes('/messages')) {
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify({ items: [], pagination: { page: 0, size: 50, totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false } }),
        };
      }
      if (url.includes('/translations/templates')) {
        return { ok: true, status: 200, text: async () => JSON.stringify({ language: 'en', supportedLanguages: ['en'], templates: [] }) };
      }
      if (url.includes('/translations/speech-translate')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            targetLanguage: 'hi',
            provider: 'openai',
            preservedEntities: [],
            textFallbackRequired: true,
            fallbackReason: 'Voice translation timed out; please send text instead.',
          }),
        };
      }
      return { ok: false, status: 404, text: async () => '{}' };
    }) as unknown as typeof fetch;

    const { getByTestId, getByText } = render(
      <DeliveryChatScreen
        navigation={mockNav}
        route={{ key: 'DeliveryChat', name: 'DeliveryChat', params: { deliveryId: 'del-2' } }}
      />,
    );

    await waitFor(() => {
      expect(getByTestId('btn-voice-input')).toBeTruthy();
    });

    fireEvent.press(getByTestId('btn-voice-input'));
    expect(getByTestId('mic-disclosure-card')).toBeTruthy();
    expect(getByText(/strictly in memory/i)).toBeTruthy();

    fireEvent.press(getByTestId('btn-confirm-mic-permission'));

    await waitFor(() => {
      expect(requestSpy).toHaveBeenCalledWith(
        PermissionsAndroid.PERMISSIONS.RECORD_AUDIO,
        expect.any(Object),
      );
      expect(getByTestId('voice-fallback-banner')).toBeTruthy();
      expect(getByText(/timed out; please send text instead/i)).toBeTruthy();
    });
    } finally {
      Object.defineProperty(Platform, 'OS', { value: originalOs, configurable: true });
    }
  });
});
