export const SLOS = [
  { id: 'SLO1', title: 'Iniciar utilização (POST /uses)', endpoint: 'start_use', p95Ms: 500, maxErrorRate: 0.01, users: 50 },
  { id: 'SLO2', title: 'Consultar trotinetes do hub (GET /hubs/{id}/scooters)', endpoint: 'hub_scooters', p95Ms: 300, users: 100 },
  { id: 'SLO5', title: 'Terminar utilização e cobrar (POST /uses/{id}/return)', endpoint: 'return_use', p95Ms: 1000, users: 50 },
];

export function thresholds() {
  const t = {};
  for (const s of SLOS) {
    t[`http_req_duration{endpoint:${s.endpoint}}`] = [`p(95)<${s.p95Ms}`];
    if (s.maxErrorRate !== undefined) {
      t[`http_req_failed{endpoint:${s.endpoint}}`] = [`rate<${s.maxErrorRate}`];
    }
  }
  t.checks = ['rate>0.99'];
  return t;
}
