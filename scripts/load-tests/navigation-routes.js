import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.VUS || 4),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.02'],
    http_req_duration: ['p(95)<600'],
  },
};

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8000/api/v1').replace(/\/+$/, '');
const TOKEN = __ENV.PARTNER_JWT || '';
const DELIVERY_ID = __ENV.DELIVERY_ID || '11111111-1111-4111-8111-111111111111';
const DESTINATION_ID = __ENV.DESTINATION_ID || '22222222-2222-4222-8222-222222222222';

export default function () {
  const payload = JSON.stringify({
    deliveryId: DELIVERY_ID,
    origin: { latitude: 12.968, longitude: 77.590 },
    destination: { latitude: 12.9718, longitude: 77.5948 },
    destinationId: DESTINATION_ID,
    profile: 'TWO_WHEELER',
    includeAlternatives: true,
  });

  const res = http.post(`${BASE_URL}/navigation/routes`, payload, {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${TOKEN}`,
      'X-Correlation-Id': `k6-nav-${__VU}-${__ITER}`,
    },
  });

  check(res, {
    'status is 201': (r) => r.status === 201,
    'has distanceMeters': (r) => {
      try {
        return JSON.parse(r.body).distanceMeters > 0;
      } catch {
        return false;
      }
    },
  });

  sleep(0.5);
}
