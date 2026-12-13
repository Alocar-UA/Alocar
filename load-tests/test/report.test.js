import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { evaluate, markdown } from '../lib/report.js';

const load = () => JSON.parse(readFileSync(new URL('./fixtures/summary-sample.json', import.meta.url), 'utf8'));
const meta = { profile: 'short', baseUrl: 'http://localhost:8080', date: '2026-12-07T10:00:00.000Z' };

test('evaluate: SLO1/2/5 measured and ok from fixture', () => {
  const rows = evaluate(load());
  assert.deepEqual(rows.map((r) => r.id), ['SLO1', 'SLO2', 'SLO3', 'SLO4', 'SLO5', 'SLO6']);
  const by = Object.fromEntries(rows.map((r) => [r.id, r]));
  assert.equal(by.SLO1.ok, true);
  assert.match(by.SLO1.measured, /p95 = 212\.4 ms/);
  assert.match(by.SLO1.measured, /erros = 0\.12 %/);
  assert.equal(by.SLO2.ok, true);
  assert.match(by.SLO2.measured, /p95 = 48\.7 ms/);
  assert.equal(by.SLO5.ok, true);
  assert.match(by.SLO5.measured, /p95 = 240\.9 ms/);
  for (const id of ['SLO3', 'SLO4', 'SLO6']) assert.equal(by[id].ok, null);
  // SLO3 is measured next to k6 by slo3.sh (nightly, 200 scooters); SLO4 and SLO6 only in Prometheus.
  assert.match(by.SLO3.measured, /200 trotinetes/);
  assert.match(by.SLO3.measured, /alocar_telemetry_delay_seconds/);
  assert.match(by.SLO4.measured, /alocar_alerts_detection_seconds/);
  assert.match(by.SLO6.measured, /sonda ao health/);
  for (const id of ['SLO3', 'SLO4']) assert.doesNotMatch(by[id].measured, /precisa do simulador/);
});

test('markdown: header and OK rows', () => {
  const md = markdown(load(), meta);
  assert.match(md, /perfil.*short/i);
  assert.match(md, /http:\/\/localhost:8080/);
  assert.match(md, /2026-12-07/);
  assert.match(md, /60\.1 s/);
  assert.match(md, /\| SLO \| Objetivo \| Meta \| Medido \| Resultado \|/);
  assert.match(md, /\| SLO1 .*OK \|/);
  assert.match(md, /Não medido/);
  assert.doesNotMatch(md, /Falhou/);
});

test('markdown: Falhou when a threshold is not ok', () => {
  const d = load();
  d.metrics['http_req_duration{endpoint:hub_scooters}'].thresholds['p(95)<300'].ok = false;
  const md = markdown(d, meta);
  assert.match(md, /\| SLO2 .*Falhou \|/);
  assert.match(md, /\| SLO1 .*OK \|/);
});

test('markdown: missing metric gives Falhou with sem dados', () => {
  const d = load();
  delete d.metrics['http_req_duration{endpoint:return_use}'];
  const md = markdown(d, meta);
  assert.match(md, /\| SLO5 .*sem dados.*Falhou \|/);
});

test('markdown: a metric with no samples (k6 reports zeros) gives sem dados, not OK', () => {
  const d = load();
  // What k6 2.4.0 writes when setup() fails and no tagged request ran: zero values, thresholds ok.
  d.metrics['http_req_duration{endpoint:hub_scooters}'].values = { avg: 0, min: 0, med: 0, max: 0, 'p(90)': 0, 'p(95)': 0 };
  const md = markdown(d, meta);
  assert.match(md, /\| SLO2 .*sem dados.*Falhou \|/);
  assert.match(md, /\| SLO1 .*OK \|/);
});

test('markdown: checks line with rate and OK', () => {
  const md = markdown(load(), meta);
  assert.match(md, /Verificações \(checks\): 100\.00 % \(meta > 99 %\): OK/);
});

test('markdown: checks line shows 2 decimals and Falhou when the threshold is not ok', () => {
  const d = load();
  d.metrics.checks.values.rate = 0.9812;
  d.metrics.checks.thresholds['rate>0.99'].ok = false;
  const md = markdown(d, meta);
  assert.match(md, /Verificações \(checks\): 98\.12 % \(meta > 99 %\): Falhou/);
});

test('markdown: missing checks metric gives sem dados and Falhou', () => {
  const d = load();
  delete d.metrics.checks;
  const md = markdown(d, meta);
  assert.match(md, /Verificações \(checks\): sem dados \(meta > 99 %\): Falhou/);
});
