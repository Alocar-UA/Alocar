import test from 'node:test';
import assert from 'node:assert/strict';
import { residentEmail, subfleetName, password } from '../lib/data.js';

test('emails are unique, fictitious and on .test', () => {
  const emails = Array.from({ length: 50 }, (_, i) => residentEmail('abc123', i + 1));
  assert.equal(new Set(emails).size, 50);
  assert.equal(residentEmail('abc123', 7), 'carga-abc123-7@alocar.test');
  for (const e of emails) assert.ok(e.endsWith('@alocar.test'));
  assert.notEqual(residentEmail('a', 1), residentEmail('b', 1));
});

test('subfleet name includes the run id', () => {
  assert.equal(subfleetName('abc123'), 'Residência Carga k6 abc123');
});

test('password is 32 ASCII chars, within policy, deterministic', () => {
  const hex = 'a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4';
  const p = password(hex);
  assert.equal(p.length, 32);
  assert.ok(p.length >= 15 && p.length <= 64);
  assert.ok(Buffer.byteLength(p) <= 72);
  assert.match(p, /^[\x20-\x7e]+$/);
  assert.equal(password(hex), p);
  assert.notEqual(password('f'.repeat(40)), p);
});

test('password throws when the hex is too short', () => {
  assert.throws(() => password('abc'), /hex/i);
  assert.throws(() => password(''), /hex/i);
});
