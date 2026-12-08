import { describe, expect, it } from 'vitest';
import { passwordProblem } from './password';

describe('passwordProblem', () => {
  it('refuses 14 characters and accepts 15', () => {
    expect(passwordProblem('a'.repeat(14))).toBe('A password tem de ter pelo menos 15 caracteres');
    expect(passwordProblem('a'.repeat(15))).toBeNull();
  });

  it('accepts 64 characters and refuses 65', () => {
    expect(passwordProblem('a'.repeat(64))).toBeNull();
    expect(passwordProblem('a'.repeat(65))).toBe('A password não pode ter mais de 64 caracteres');
  });

  it('counts emoji as one character each: 18 are accepted, 19 exceed 72 bytes', () => {
    expect(passwordProblem('😀'.repeat(18))).toBeNull();
    expect(passwordProblem('😀'.repeat(19))).toBe('A password não pode ter mais de 72 bytes');
  });

  it('refuses by bytes when accents push it past 72 bytes', () => {
    expect(passwordProblem('é'.repeat(37))).toBe('A password não pode ter mais de 72 bytes');
  });
});
