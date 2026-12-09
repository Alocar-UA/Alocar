const PREFIX = 'carga-k6-';
const PASSWORD_LENGTH = 32;

export function residentEmail(runId, n) {
  return `carga-${runId}-${n}@alocar.test`;
}

export function subfleetName(runId) {
  return `Residência Carga k6 ${runId}`;
}

export function password(randomHex) {
  const needed = PASSWORD_LENGTH - PREFIX.length;
  if (typeof randomHex !== 'string' || !/^[0-9a-f]+$/i.test(randomHex) || randomHex.length < needed) {
    throw new Error(`password needs at least ${needed} hex characters`);
  }
  return PREFIX + randomHex.slice(0, needed);
}
