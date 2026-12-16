import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { AuthResponse, UserProfile } from '../types/api';

const STORAGE_KEY = 'locator.customer.session.v1';

interface PersistedSession {
  accessToken: string;
  refreshToken: string;
  user: UserProfile;
}

interface AuthState {
  accessToken: string | null;
  refreshToken: string | null;
  user: UserProfile | null;
  hydrated: boolean;
  hydrate: () => Promise<void>;
  setSession: (auth: AuthResponse) => Promise<void>;
  updateUser: (user: UserProfile) => Promise<void>;
  clearSession: () => Promise<void>;
}

export const useAuthStore = create<AuthState>((set, get) => ({
  accessToken: null,
  refreshToken: null,
  user: null,
  hydrated: false,

  hydrate: async () => {
    try {
      const raw = await AsyncStorage.getItem(STORAGE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw) as PersistedSession;
        set({
          accessToken: parsed.accessToken,
          refreshToken: parsed.refreshToken,
          user: parsed.user,
          hydrated: true,
        });
        return;
      }
    } catch {
      // Ignore corrupt storage and start signed out
    }
    set({ hydrated: true });
  },

  setSession: async (auth: AuthResponse) => {
    const payload: PersistedSession = {
      accessToken: auth.accessToken,
      refreshToken: auth.refreshToken,
      user: auth.user,
    };
    await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    set({
      accessToken: auth.accessToken,
      refreshToken: auth.refreshToken,
      user: auth.user,
      hydrated: true,
    });
  },

  updateUser: async (user: UserProfile) => {
    const { accessToken, refreshToken } = get();
    if (accessToken && refreshToken) {
      await AsyncStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({ accessToken, refreshToken, user })
      );
    }
    set({ user });
  },

  clearSession: async () => {
    await AsyncStorage.removeItem(STORAGE_KEY);
    set({
      accessToken: null,
      refreshToken: null,
      user: null,
      hydrated: true,
    });
  },
}));
