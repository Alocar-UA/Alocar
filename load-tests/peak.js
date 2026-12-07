// k6 load test for the "8:30 peak" (spec docs/superpowers/specs/2026-12-07-k6-slos-design.md, §3-§4).
import http from 'k6/http';
import crypto from 'k6/crypto';
import exec from 'k6/execution';
import { check, fail, sleep } from 'k6';
import { thresholds } from './lib/slos.js';
import { scenarios, residentsNeeded } from './lib/profiles.js';
import { residentEmail, subfleetName, password } from './lib/data.js';
import { markdown } from './lib/report.js';

const PROFILE = __ENV.PROFILE || 'smoke';
const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
const API = `${BASE_URL}/api/v1`;
const FRANCHISEE_EMAIL = __ENV.FRANCHISEE_EMAIL || 'franqueado.valedaria@alocar.demo';
const DEMO_PASSWORD = __ENV.DEMO_PASSWORD;
const RESULTS_DIR = (__ENV.RESULTS_DIR || '/results').replace(/\/+$/, '');
const USE_MINUTES = 30;

export const options = {
  scenarios: scenarios(PROFILE),
  thresholds: thresholds(),
  setupTimeout: '3m',
};

const JSON_HEADERS = { 'Content-Type': 'application/json' };
const auth = (token) => ({ ...JSON_HEADERS, Authorization: `Bearer ${token}` });
const randomPassword = () => password(crypto.hexEncode(crypto.randomBytes(16)));

function expect(res, status, step) {
  const ok = check(res, { [`setup: ${step} -> ${status}`]: (r) => r.status === status });
  if (!ok) fail(`${step}: esperado ${status}, recebido ${res.status}: ${res.body}`);
  return res.status === 204 ? null : res.json();
}

function post(url, body, step, status, token) {
  const params = { headers: token ? auth(token) : JSON_HEADERS };
  return expect(http.post(url, body === undefined ? null : JSON.stringify(body), params), status, step);
}

function login(email, pass, step) {
  return post(`${API}/auth/login`, { email, password: pass }, step, 200).token;
}

export function setup() {
  if (!DEMO_PASSWORD) fail('DEMO_PASSWORD em falta (password do franqueado de demonstração)');
  expect(http.get(`${BASE_URL}/actuator/health`), 200, 'health');

  const runId = Date.now().toString(36);
  const n = residentsNeeded(PROFILE);
  const franchisee = post(`${API}/auth/login`, { email: FRANCHISEE_EMAIL, password: DEMO_PASSWORD }, 'login franqueado', 200);
  const subfleet = post(`${API}/franchises/${franchisee.franchiseId}/subfleets`, { name: subfleetName(runId) }, 'criar subfrota', 201, franchisee.token);
  const hub = post(`${API}/subfleets/${subfleet.id}/hubs`, { name: `Hub Carga k6 ${runId}`, block: 'K6', capacity: 50 }, 'criar hub', 201, franchisee.token);

  const residents = [];
  for (let i = 0; i < n; i++) {
    const scooter = post(`${API}/hubs/${hub.id}/scooters`, undefined, `criar trotinete ${i}`, 201, franchisee.token);
    const email = residentEmail(runId, i);
    const pass = randomPassword();
    post(`${API}/residents`, { joinToken: subfleet.joinToken, name: `Residente Carga ${i}`, email, password: pass }, `registar residente ${i}`, 201);
    residents.push({ token: login(email, pass, `login residente ${i}`), scooterId: scooter.id });
  }
  return { runId, hubId: hub.id, joinToken: subfleet.joinToken, residents };
}

// Slot (resident + scooter) owned by this VU for the whole test. VU ids are shared by both scenarios
// and interleaved (scenario A may get VUs 2, 5, 6), so idInTest % n can give two `useScooter` VUs the
// same resident (409 BR6). The VU claims a slot through the API instead: signing up the marker account
// carga-<run>-slot-<r>@alocar.test succeeds (201) for exactly one VU, because emails are unique (BR2);
// the others get 409 and try the next slot. Works for constant and ramping executors alike.
let slot = -1;
const CLAIM_PARAMS = { headers: JSON_HEADERS, responseCallback: http.expectedStatuses(201, 409) };

function claimSlot(data) {
  const n = data.residents.length;
  const start = (exec.vu.idInTest - 1) % n;
  for (let k = 0; k < n; k++) {
    const r = (start + k) % n;
    const body = { joinToken: data.joinToken, name: `Marcador Carga ${r}`, email: residentEmail(`${data.runId}-slot`, r), password: randomPassword() };
    const res = http.post(`${API}/residents`, JSON.stringify(body), CLAIM_PARAMS);
    if (res.status === 201) return r;
    if (res.status !== 409) throw new Error(`reservar posição ${r}: recebido ${res.status}: ${res.body}`);
  }
  exec.test.abort(`sem posições livres: há mais VUs de utilizações do que residentes (${n})`);
}

export function useScooter(data) {
  if (slot < 0) slot = claimSlot(data);
  const { token, scooterId } = data.residents[slot];
  const start = http.post(`${API}/uses`, JSON.stringify({ scooterId, durationMinutes: USE_MINUTES }),
    { headers: auth(token), tags: { endpoint: 'start_use' } });
  if (check(start, { 'start_use 201': (r) => r.status === 201 })) {
    const ret = http.post(`${API}/uses/${start.json('id')}/return`, JSON.stringify({ hubId: data.hubId }),
      { headers: auth(token), tags: { endpoint: 'return_use' } });
    check(ret, { 'return_use 200': (r) => r.status === 200 });
  }
  sleep(1);
}

export function browseHub(data) {
  const n = data.residents.length;
  const { token } = data.residents[(exec.vu.idInTest + exec.vu.iterationInScenario) % n];
  const res = http.get(`${API}/hubs/${data.hubId}/scooters`, { headers: auth(token), tags: { endpoint: 'hub_scooters' } });
  check(res, { 'hub_scooters 200': (r) => r.status === 200 });
  sleep(1);
}

export function handleSummary(data) {
  const md = markdown(data, { profile: PROFILE, baseUrl: BASE_URL, date: new Date().toISOString() });
  return {
    stdout: md,
    [`${RESULTS_DIR}/summary.md`]: md,
    [`${RESULTS_DIR}/summary.json`]: JSON.stringify(data, null, 2),
  };
}
