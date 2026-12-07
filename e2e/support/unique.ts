import { test } from '@playwright/test';

let counter = 0;

/** A suffix that is unique across runs, workers and calls. */
export function unique(): string {
  counter += 1;
  return `${Date.now()}-${test.info().workerIndex}-${counter}`;
}

/** A password for accounts created by a test (at least 15 characters). */
export function newPassword(): string {
  return `e2e-password-${unique()}`;
}
