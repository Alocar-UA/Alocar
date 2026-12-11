import test from 'node:test';
import assert from 'node:assert/strict';
import { readDelay, evaluateSlo3, withSlo3Row } from '../lib/slo3.js';

const METRICS = `# HELP alocar_telemetry_delay_seconds SLO3
# TYPE alocar_telemetry_delay_seconds histogram
alocar_telemetry_delay_seconds_bucket{application="alocar",le="1.0"} 900.0
alocar_telemetry_delay_seconds_bucket{application="alocar",le="5.0"} 990.0
alocar_telemetry_delay_seconds_bucket{application="alocar",le="+Inf"} 1000.0
alocar_telemetry_delay_seconds_count{application="alocar"} 1000.0
alocar_telemetry_delay_seconds_sum{application="alocar"} 812.5
alocar_alerts_detection_seconds_count{application="alocar"} 7.0
`;

test('readDelay: readings and those kept within 5 s, from the backend metrics', () => {
  assert.deepEqual(readDelay(METRICS), { count: 1000, within: 990 });
});

test('readDelay: no telemetry yet gives zeros', () => {
  assert.deepEqual(readDelay('# nothing here\nalocar_uses_active{application="alocar"} 0.0\n'), { count: 0, within: 0 });
});

// 200 scooters for 600 s, one reading every 5 s (BR9): 24000 readings expected.
const start = { count: 10, within: 10 };
const run = (count, within) => evaluateSlo3(start, { count: 10 + count, within: 10 + within }, 200, 600);

test('evaluateSlo3: counts only the readings of the run and passes with 95 % or more within 5 s', () => {
  const row = run(23800, 23490);
  assert.equal(row.id, 'SLO3');
  assert.equal(row.ok, true);
  assert.match(row.measured, /98\.70 % das leituras em < 5 s/);
  assert.match(row.measured, /23800 leituras de 200 trotinetes em 10\.0 min/);
});

test('evaluateSlo3: exactly 95 % within 5 s passes, just under fails', () => {
  assert.equal(run(24000, 22800).ok, true);
  assert.equal(run(24000, 22799).ok, false);
});

test('evaluateSlo3: fewer than 90 % of the expected readings fails (telemetry lost or the simulator stopped)', () => {
  assert.equal(run(21600, 21600).ok, true);
  const row = run(21599, 21599);
  assert.equal(row.ok, false);
  assert.match(row.measured, /90\.00 % das esperadas/);
});

test('evaluateSlo3: no reading in the run fails with sem leituras', () => {
  const row = run(0, 0);
  assert.equal(row.ok, false);
  assert.match(row.measured, /sem leituras/);
});

test('withSlo3Row: replaces only the SLO3 row of the k6 summary', () => {
  const md = '| SLO | Objetivo |\n| SLO2 | a | b | c | OK |\n| SLO3 | x | y | não medido | Não medido |\n| SLO4 | a | b | c | Não medido |\n';
  const out = withSlo3Row(md, run(23800, 23490));
  assert.match(out, /\| SLO3 \| Atraso da telemetria \| p95 < 5 s com 200 trotinetes \| 98\.70 % .* \| OK \|/);
  assert.match(out, /\| SLO2 \| a \| b \| c \| OK \|/);
  assert.match(out, /\| SLO4 \| a \| b \| c \| Não medido \|/);
  assert.doesNotMatch(out, /não medido \|/);
});

test('withSlo3Row: without a k6 summary it writes the SLO3 row alone', () => {
  const out = withSlo3Row('', run(0, 0));
  assert.match(out, /\| SLO3 \| .* \| Falhou \|/);
});
