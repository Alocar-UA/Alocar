import test from 'node:test';
import assert from 'node:assert/strict';
import { scenarios, residentsNeeded } from '../lib/profiles.js';

test('smoke: 1 VU each, 15s', () => {
  const s = scenarios('smoke');
  assert.equal(s.utilizacoes.executor, 'constant-vus');
  assert.equal(s.utilizacoes.vus, 1);
  assert.equal(s.utilizacoes.duration, '15s');
  assert.equal(s.utilizacoes.exec, 'useScooter');
  assert.equal(s.consultas.vus, 1);
  assert.equal(s.consultas.duration, '15s');
  assert.equal(s.consultas.exec, 'browseHub');
});

test('short: 50 and 100 VUs for 1m', () => {
  const s = scenarios('short');
  assert.deepEqual([s.utilizacoes.executor, s.utilizacoes.vus, s.utilizacoes.duration], ['constant-vus', 50, '1m']);
  assert.deepEqual([s.consultas.executor, s.consultas.vus, s.consultas.duration], ['constant-vus', 100, '1m']);
  assert.equal(s.utilizacoes.exec, 'useScooter');
  assert.equal(s.consultas.exec, 'browseHub');
});

test('full: ramping-vus to peak', () => {
  const s = scenarios('full');
  for (const [name, peak, exec] of [['utilizacoes', 50, 'useScooter'], ['consultas', 100, 'browseHub']]) {
    assert.equal(s[name].executor, 'ramping-vus');
    assert.equal(s[name].startVUs, 0);
    assert.equal(s[name].exec, exec);
    assert.deepEqual(s[name].stages, [
      { duration: '2m', target: peak },
      { duration: '6m', target: peak },
      { duration: '2m', target: 0 },
    ]);
  }
});

test('residentsNeeded is the sum of max VUs of all scenarios (one resident per VU)', () => {
  assert.equal(residentsNeeded('smoke'), 2);
  assert.equal(residentsNeeded('short'), 150);
  assert.equal(residentsNeeded('full'), 150);
});

test('unknown profile throws listing valid ones', () => {
  assert.throws(() => scenarios('x'), /smoke.*short.*full/);
  assert.throws(() => residentsNeeded('x'), /smoke.*short.*full/);
});
