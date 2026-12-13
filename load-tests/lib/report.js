import { SLOS } from './slos.js';

// SLO3 is measured by slo3.sh next to the nightly k6 run (200 scooters), which then replaces this row;
// SLO4 and SLO6 are measured in Prometheus only (docs/observability.md).
const NOT_MEASURED_REASONS = {
  SLO3: [
    'Atraso da telemetria',
    'p95 < 5 s com 200 trotinetes',
    'não medido neste perfil: medido no teste noturno com 200 trotinetes (slo3.sh) e no Prometheus (alocar_telemetry_delay_seconds)',
  ],
  SLO4: ['Alerta de roubo', '≤ 15 s', 'medido no Prometheus (alocar_alerts_detection_seconds), não pelo k6'],
  SLO6: ['Disponibilidade do health', '≥ 99 % por semana', 'medido no Prometheus (sonda ao health), não pelo k6'],
};

const ms = (v) => `${v.toFixed(1)} ms`;
const metric = (data, name) => data?.metrics?.[name];
const thresholdsOk = (m) => Object.values(m.thresholds ?? {}).every((t) => t.ok === true);

function evaluateSlo(data, slo) {
  const dur = metric(data, `http_req_duration{endpoint:${slo.endpoint}}`);
  const fail = slo.maxErrorRate !== undefined ? metric(data, `http_req_failed{endpoint:${slo.endpoint}}`) : undefined;
  let target = `p95 < ${slo.p95Ms} ms`;
  if (slo.maxErrorRate !== undefined) target += `; erros < ${(slo.maxErrorRate * 100).toFixed(0)} %`;
  const row = { id: slo.id, title: slo.title, target, measured: 'sem dados', ok: false };
  // k6 reports an empty trend as all zeros with its thresholds ok; no request takes 0 ms.
  if (!dur || !(dur.values?.max > 0) || (slo.maxErrorRate !== undefined && !fail)) return row;
  const parts = [`p95 = ${ms(dur.values['p(95)'])}`];
  if (fail) parts.push(`erros = ${(fail.values.rate * 100).toFixed(2)} %`);
  row.measured = parts.join('; ');
  row.ok = thresholdsOk(dur) && (!fail || thresholdsOk(fail));
  return row;
}

export function evaluate(data) {
  const measured = Object.fromEntries(SLOS.map((s) => [s.id, evaluateSlo(data, s)]));
  return ['SLO1', 'SLO2', 'SLO3', 'SLO4', 'SLO5', 'SLO6'].map((id) => {
    if (measured[id]) return measured[id];
    const [title, target, measuredText] = NOT_MEASURED_REASONS[id];
    return { id, title, target, measured: measuredText, ok: null };
  });
}

const label = (ok) => (ok === null ? 'Não medido' : ok ? 'OK' : 'Falhou');

export function markdown(data, meta) {
  const seconds = ((data?.state?.testRunDurationMs ?? 0) / 1000).toFixed(1);
  const lines = [
    '# Resultados do teste de carga k6',
    '',
    `- Perfil: ${meta.profile}`,
    `- URL: ${meta.baseUrl}`,
    `- Data: ${meta.date}`,
    `- Duração: ${seconds} s`,
    '',
    '| SLO | Objetivo | Meta | Medido | Resultado |',
    '| --- | --- | --- | --- | --- |',
  ];
  for (const r of evaluate(data)) {
    lines.push(`| ${r.id} | ${r.title} | ${r.target} | ${r.measured} | ${label(r.ok)} |`);
  }
  const checks = metric(data, 'checks');
  const hasChecks = typeof checks?.values?.rate === 'number';
  const checksText = hasChecks ? `${(checks.values.rate * 100).toFixed(2)} %` : 'sem dados';
  const checksOk = hasChecks && thresholdsOk(checks);
  lines.push('', `Verificações (checks): ${checksText} (meta > 99 %): ${label(checksOk)}`);
  return lines.join('\n') + '\n';
}
