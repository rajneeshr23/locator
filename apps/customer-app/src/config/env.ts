import { Platform } from 'react-native';

const DEFAULT_ANDROID_API_URL = 'http://10.0.2.2:8000/api/v1';
const DEFAULT_LOCAL_API_URL = 'http://localhost:8000/api/v1';

function readEnv(key: string): string {
  const env = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env;
  return env?.[key]?.trim() ?? '';
}

export const appConfig = {
  apiBaseUrl:
    readEnv('LOCATOR_API_BASE_URL') ||
    (Platform.OS === 'android' ? DEFAULT_ANDROID_API_URL : DEFAULT_LOCAL_API_URL),
  mapboxAccessToken: readEnv('MAPBOX_ACCESS_TOKEN'),
  defaultCoordinate: {
    latitude: 12.9718,
    longitude: 77.6412,
    accuracyMeters: 10,
  },
} as const;
