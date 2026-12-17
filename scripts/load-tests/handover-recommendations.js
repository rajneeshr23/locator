import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.VUS || 4),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.02'],
    http_req_duration: ['p(95)<500'],
  },
};

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8000/api/v1').replace(/\/+$/, '');
const TOKEN = __ENV.ACCESS_JWT || '';
const DELIVERY_ID = __ENV.DELIVERY_ID || '11111111-1111-4111-8111-111111111111';
const DESTINATION_ID = __ENV.DESTINATION_ID || '22222222-2222-4222-8222-222222222222';
const BUILDING_ID = __ENV.BUILDING_ID || '33333333-3333-4333-8333-333333333333';

export default function () {
  const payload = JSON.stringify({
    deliveryId: DELIVERY_ID,
    destinationId: DESTINATION_ID,
    buildingId: BUILDING_ID,
    riderCoordinate: { latitude: 12.9705, longitude: 77.5935 },
    destinationCoordinate: { latitude: 12.9718, longitude: 77.5948 },
  });

  const res = http.post(`${BASE_URL}/handover/recommendations`, payload, {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${TOKEN}`,
      'X-Correlation-Id': `k6-handover-${__VU}-${__ITER}`,
    },
  });

  check(res, {
    'status is 200': (r) => r.status === 200,
    'returns candidates array': (r) => {
      try {
        return Array.isArray(JSON.parse(r.body).candidates);
      } catch {
        return false;
      }
    },
  });

  sleep(0.5);
}
