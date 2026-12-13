// SLO3: p95 of the telemetry delay < 5 s with 200 scooters (QA Manual §5.4). slo3.sh runs the simulator with
// 200 registered scooters next to the k6 load test and reads the backend's alocar_telemetry_delay_seconds
// histogram before and after; p95 < 5 s is the same as at least 95 % of the readings within the 5 s bucket.
const DELAY = 'alocar_telemetry_delay_seconds';
const EMISSION_SECONDS = 5; // BR9: one reading per scooter every 5 s
const TARGET_SHARE = 0.95;
// The simulator and the backend may lose a few readings at the edges of the run; below this share of the
// expected readings the telemetry did not keep up (or the simulator stopped), so SLO3 fails.
const MIN_SHARE_OF_EXPECTED = 0.9;

const pct = (share) => `${(share * 100).toFixed(2)} %`;

function sum(metricsText, pattern) {
  return metricsText
    .split('\n')
    .filter((line) => pattern.test(line))
    .reduce((total, line) => total + Number(line.trim().split(/\s+/).pop()), 0);
}

/** Readings kept so far and how many of them within 5 s, from the backend's Prometheus text. */
export function readDelay(metricsText) {
  return {
    count: sum(metricsText, new RegExp(`^${DELAY}_count[{ ]`)),
    within: sum(metricsText, new RegExp(`^${DELAY}_bucket\\{[^}]*le="5\\.0"`)),
  };
}

/** The SLO3 row of the k6 summary for the readings between start and end. */
export function evaluateSlo3(start, end, scooters, seconds) {
  const row = { id: 'SLO3', title: 'Atraso da telemetria', target: 'p95 < 5 s com 200 trotinetes' };
  const count = end.count - start.count;
  const within = end.within - start.within;
  if (count <= 0) return { ...row, measured: `sem leituras de ${scooters} trotinetes`, ok: false };
  const expected = (scooters * seconds) / EMISSION_SECONDS;
  const share = within / count;
  const minutes = (seconds / 60).toFixed(1);
  return {
    ...row,
    measured:
      `${pct(share)} das leituras em < 5 s; ${count} leituras de ${scooters} trotinetes em ${minutes} min ` +
      `(${pct(count / expected)} das esperadas)`,
    ok: share >= TARGET_SHARE && count >= MIN_SHARE_OF_EXPECTED * expected,
  };
}

/** The k6 summary with its SLO3 row replaced (or the row alone, when k6 wrote no summary). */
export function withSlo3Row(markdown, row) {
  const line = `| SLO3 | ${row.title} | ${row.target} | ${row.measured} | ${row.ok ? 'OK' : 'Falhou'} |`;
  if (!/^\| SLO3 \|.*$/m.test(markdown)) return `${markdown}${line}\n`;
  return markdown.replace(/^\| SLO3 \|.*$/m, line);
}
