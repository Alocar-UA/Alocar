import test from 'node:test';
import assert from 'node:assert/strict';
import { SLOS, thresholds } from '../lib/slos.js';

test('thresholds match the spec exactly', () => {
  assert.deepEqual(thresholds(), {
    'http_req_duration{endpoint:start_use}': ['p(95)<500'],
    'http_req_failed{endpoint:start_use}': ['rate<0.01'],
    'http_req_duration{endpoint:hub_scooters}': ['p(95)<300'],
    'http_req_duration{endpoint:return_use}': ['p(95)<1000'],
    checks: ['rate>0.99'],
  });
});

test('SLOS lists SLO1, SLO2, SLO5', () => {
  assert.deepEqual(SLOS.map((s) => [s.id, s.endpoint, s.p95Ms]), [
    ['SLO1', 'start_use', 500],
    ['SLO2', 'hub_scooters', 300],
    ['SLO5', 'return_use', 1000],
  ]);
  assert.equal(SLOS[0].maxErrorRate, 0.01);
  for (const s of SLOS) assert.ok(s.title && s.users);
});
