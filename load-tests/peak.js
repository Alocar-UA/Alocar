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
const HUB_CAPACITY = 50;

export const options = {
  scenarios: scenarios(PROFILE),
  thresholds: thresholds(),
  setupTimeout: '3m',
};

const JSON_HEADERS = { 'Content-Type': 'application/json' };
const auth = (token) => ({ ...JSON_HEADERS, Authorization: `Bearer ${token}` });
const randomPassword = () => password(crypto.hexEncode(crypto.randomBytes(16)));

function expect(res, status, step, checkName = step) {
  // Constant check name per kind of step (the index stays only in the fail() message), so summary.json
  // does not get one distinct check per resident.
  const ok = check(res, { [`setup: ${checkName} -> ${status}`]: (r) => r.status === status });
  if (!ok) fail(`${step}: esperado ${status}, recebido ${res.status}: ${res.body}`);
  return res.status === 204 ? null : res.json();
}

function post(url, body, step, status, token, checkName = step) {
  const params = { headers: token ? auth(token) : JSON_HEADERS };
  return expect(http.post(url, body === undefined ? null : JSON.stringify(body), params), status, step, checkName);
}

function login(email, pass, step, checkName) {
  return post(`${API}/auth/login`, { email, password: pass }, step, 200, undefined, checkName).token;
}

export function setup() {
  if (!DEMO_PASSWORD) fail('DEMO_PASSWORD em falta (password do franqueado de demonstração)');
  // The actuator lives on the management port (8081), which compose does not publish; a 401 from the
  // API proves the backend answers and requires a token (BR12).
  expect(http.get(`${API}/hubs`), 401, 'API responde');

  const runId = Date.now().toString(36);
  const n = residentsNeeded(PROFILE);
  const franchisee = post(`${API}/auth/login`, { email: FRANCHISEE_EMAIL, password: DEMO_PASSWORD }, 'login franqueado', 200);
  const subfleet = post(`${API}/franchises/${franchisee.franchiseId}/subfleets`, { name: subfleetName(runId) }, 'criar subfrota', 201, franchisee.token);
  // Hub capacity is at most 50 (API rule): ceil(n / 50) hubs in the same subfleet, scooters spread in order,
  // so the first hub is full (used by SLO2) and each resident returns its scooter to its own hub.
  const hubIds = [];
  for (let h = 0; h < Math.ceil(n / HUB_CAPACITY); h++) {
    const hub = post(`${API}/subfleets/${subfleet.id}/hubs`, { name: `Hub Carga k6 ${runId} ${h + 1}`, block: 'K6', capacity: HUB_CAPACITY },
      `criar hub ${h + 1}`, 201, franchisee.token, 'criar hub');
    hubIds.push(hub.id);
  }

  const residents = [];
  for (let i = 0; i < n; i++) {
    const hubId = hubIds[Math.floor(i / HUB_CAPACITY)];
    const scooter = post(`${API}/hubs/${hubId}/scooters`, undefined, `criar trotinete ${i}`, 201, franchisee.token, 'criar trotinete');
    const email = residentEmail(runId, i);
    const pass = randomPassword();
    post(`${API}/residents`, { joinToken: subfleet.joinToken, name: `Residente Carga ${i}`, email, password: pass }, `registar residente ${i}`, 201, undefined, 'registar residente');
    residents.push({ token: login(email, pass, `login residente ${i}`, 'login residente'), scooterId: scooter.id, hubId });
  }
  return { runId, hubId: hubIds[0], residents };
}

// Resident (and scooter) owned by this VU for the whole test. exec.vu.idInTest is unique per VU across
// the whole test (1..sum of max VUs of all scenarios, also with ramping-vus, where a VU keeps its id),
// so setup() creates one resident per VU and the mapping is one-to-one: no two VUs share a resident (BR6).
function ownResident(data) {
  const id = exec.vu.idInTest;
  if (id > data.residents.length) {
    // abort() throws: the code below this call never runs.
    exec.test.abort(`VU ${id} sem residente: há mais VUs do que residentes criados no setup (${data.residents.length})`);
  }
  return data.residents[id - 1];
}

export function useScooter(data) {
  const { token, scooterId, hubId } = ownResident(data);
  const start = http.post(`${API}/uses`, JSON.stringify({ scooterId, durationMinutes: USE_MINUTES }),
    { headers: auth(token), tags: { endpoint: 'start_use' } });
  if (check(start, { 'start_use 201': (r) => r.status === 201 })) {
    const ret = http.post(`${API}/uses/${start.json('id')}/return`, JSON.stringify({ hubId }),
      { headers: auth(token), tags: { endpoint: 'return_use' } });
    check(ret, { 'return_use 200': (r) => r.status === 200 });
  }
  sleep(1);
}

export function browseHub(data) {
  const { token } = ownResident(data);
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
