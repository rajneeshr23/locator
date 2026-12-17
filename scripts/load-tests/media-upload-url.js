import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.VUS || 4),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.02'],
    http_req_duration: ['p(95)<400'],
  },
};

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8000/api/v1').replace(/\/+$/, '');
const TOKEN = __ENV.CUSTOMER_JWT || '';
const DESTINATION_ID = __ENV.DESTINATION_ID || '22222222-2222-4222-8222-222222222222';

export default function () {
  const payload = JSON.stringify({
    category: 'ENTRANCE',
    destinationId: DESTINATION_ID,
    contentType: 'image/jpeg',
    fileSizeBytes: 24576,
    description: 'k6 load test entrance photo slot',
  });

  const res = http.post(`${BASE_URL}/media/upload-url`, payload, {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${TOKEN}`,
      'X-Correlation-Id': `k6-media-${__VU}-${__ITER}`,
    },
  });

  check(res, {
    'status is 201 or 200': (r) => r.status === 201 || r.status === 200,
    'has uploadUrl': (r) => {
      try {
        return Boolean(JSON.parse(r.body).uploadUrl);
      } catch {
        return false;
      }
    },
  });

  sleep(0.5);
}
