import { apiRequest, ApiClientError } from '../src/services/apiClient';
import { useAuthStore } from '../src/store/authStore';
import {
  validateAddressForm,
  validateCoordinatePair,
  validateEmail,
  validatePassword,
} from '../src/utils/validation';

describe('validation utilities', () => {
  it('validates email and password rules', () => {
    expect(validateEmail('')).toBe('Email is required');
    expect(validateEmail('bad-email')).toBe('Enter a valid email address');
    expect(validateEmail('priya@locator.local')).toBeNull();

    expect(validatePassword('short', true)).toBe('Password must be at least 8 characters');
    expect(validatePassword('StrongPass123!', true)).toBeNull();
  });

  it('validates WGS-84 coordinate ranges and address fields', () => {
    expect(validateCoordinatePair('95', '77.6').valid).toBe(false);
    expect(validateCoordinatePair('12.9718', '181').valid).toBe(false);
    expect(validateCoordinatePair('12.9718', '77.6412')).toEqual({
      valid: true,
      latitude: 12.9718,
      longitude: 77.6412,
    });

    expect(validateAddressForm('', 'Addr').nameError).toBeTruthy();
    expect(validateAddressForm('Home', '').addressError).toBeTruthy();
    expect(validateAddressForm('Home', '100 Feet Rd')).toEqual({
      nameError: null,
      addressError: null,
    });
  });
});

describe('apiClient', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(async () => {
    await useAuthStore.getState().clearSession();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it('attaches correlation ID and Bearer token and parses ErrorResponse', async () => {
    await useAuthStore.getState().setSession({
      accessToken: 'jwt-1',
      refreshToken: 'rt-1',
      tokenType: 'Bearer',
      expiresInSeconds: 900,
      user: {
        id: 'u1',
        name: 'Priya',
        email: 'priya@example.com',
        role: 'CUSTOMER',
        preferredLanguage: 'en',
        createdAt: '2026-12-16T00:00:00Z',
        updatedAt: '2026-12-16T00:00:00Z',
      },
    });

    globalThis.fetch = jest.fn().mockResolvedValue({
      ok: false,
      status: 404,
      text: async () =>
        JSON.stringify({
          timestamp: '2026-12-16T00:00:00Z',
          status: 404,
          errorCode: 'DESTINATION_NOT_FOUND',
          message: 'Destination was not found',
          correlationId: 'corr-123',
          path: '/api/v1/destinations/missing',
        }),
    }) as unknown as typeof fetch;

    await expect(apiRequest('/destinations/missing')).rejects.toMatchObject({
      name: 'ApiClientError',
      status: 404,
      errorCode: 'DESTINATION_NOT_FOUND',
      correlationId: 'corr-123',
    });

    const callHeaders = (globalThis.fetch as jest.Mock).mock.calls[0][1].headers;
    expect(callHeaders.Authorization).toBe('Bearer jwt-1');
    expect(callHeaders['X-Correlation-Id']).toBeTruthy();
  });

  it('refreshes expired access token on 401 and retries request', async () => {
    await useAuthStore.getState().setSession({
      accessToken: 'expired-jwt',
      refreshToken: 'rt-1',
      tokenType: 'Bearer',
      expiresInSeconds: 900,
      user: {
        id: 'u1',
        name: 'Priya',
        email: 'priya@example.com',
        role: 'CUSTOMER',
        preferredLanguage: 'en',
        createdAt: '2026-12-16T00:00:00Z',
        updatedAt: '2026-12-16T00:00:00Z',
      },
    });

    globalThis.fetch = jest
      .fn()
      .mockResolvedValueOnce({
        ok: false,
        status: 401,
        text: async () => JSON.stringify({ errorCode: 'UNAUTHORIZED', message: 'Expired' }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({
          accessToken: 'fresh-jwt',
          refreshToken: 'rt-2',
          tokenType: 'Bearer',
          expiresInSeconds: 900,
          user: useAuthStore.getState().user,
        }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ items: [], pagination: { totalElements: 0 } }),
      }) as unknown as typeof fetch;

    const result = await apiRequest<{ items: unknown[] }>('/destinations');
    expect(result.items).toEqual([]);
    expect(useAuthStore.getState().accessToken).toBe('fresh-jwt');
    expect(useAuthStore.getState().refreshToken).toBe('rt-2');
  });
});
