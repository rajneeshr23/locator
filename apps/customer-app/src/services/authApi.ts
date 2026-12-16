import { apiRequest } from './apiClient';
import { AuthResponse, LoginInput, RegisterInput, UserProfile } from '../types/api';

export const authApi = {
  register(input: RegisterInput): Promise<AuthResponse> {
    return apiRequest<AuthResponse>('/auth/register', {
      method: 'POST',
      body: input,
      authenticated: false,
    });
  },

  login(input: LoginInput): Promise<AuthResponse> {
    return apiRequest<AuthResponse>('/auth/login', {
      method: 'POST',
      body: input,
      authenticated: false,
    });
  },

  logout(refreshToken: string): Promise<void> {
    return apiRequest<void>('/auth/logout', {
      method: 'POST',
      body: { refreshToken },
      authenticated: true,
      retryOnUnauthorized: false,
    });
  },

  getMe(): Promise<UserProfile> {
    return apiRequest<UserProfile>('/users/me', {
      method: 'GET',
      authenticated: true,
    });
  },
};
