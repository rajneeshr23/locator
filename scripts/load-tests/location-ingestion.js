import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.VUS || 5),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.02'],
    http_req_duration: ['p(95)<400'],
  },
};

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8000/api/v1').replace(/\/+$/, '');
const TOKEN = __ENV.PARTNER_JWT || '';
const DELIVERY_ID = __ENV.DELIVERY_ID || '11111111-1111-4111-8111-111111111111';

export default function () {
  const now = new Date().toISOString();
  const jitter = (Math.random() - 0.5) * 0.0005;
  const payload = JSON.stringify({
    deliveryId: DELIVERY_ID,
    observations: [
      {
        coordinate: {
          latitude: 12.9716 + jitter,
          longitude: 77.5946 + jitter,
          accuracyMeters: 6.5,
        },
        speedMps: 7.2,
        bearingDegrees: 88.0,
        source: 'FUSED',
        recordedAt: now,
      },
    ],
  });

  const res = http.post(`${BASE_URL}/locations/updates`, payload, {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${TOKEN}`,
      'X-Correlation-Id': `k6-loc-${__VU}-${__ITER}`,
    },
  });

  check(res, {
    'status is 202': (r) => r.status === 202,
    'has estimationMode': (r) => {
      try {
        return Boolean(JSON.parse(r.body).estimationMode);
      } catch {
        return false;
      }
    },
  });

  sleep(0.5);
}
