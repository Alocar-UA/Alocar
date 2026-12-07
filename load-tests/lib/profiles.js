const PROFILES = ['smoke', 'short', 'full'];
const PEAKS = { smoke: { utilizacoes: 1, consultas: 1 }, short: { utilizacoes: 50, consultas: 100 }, full: { utilizacoes: 50, consultas: 100 } };
const EXEC = { utilizacoes: 'useScooter', consultas: 'browseHub' };

function check(profile) {
  if (!PROFILES.includes(profile)) {
    throw new Error(`Unknown profile "${profile}". Valid profiles: ${PROFILES.join(', ')}`);
  }
}

export function scenarios(profile) {
  check(profile);
  const out = {};
  for (const name of Object.keys(EXEC)) {
    const peak = PEAKS[profile][name];
    if (profile === 'full') {
      out[name] = {
        executor: 'ramping-vus',
        startVUs: 0,
        stages: [
          { duration: '2m', target: peak },
          { duration: '6m', target: peak },
          { duration: '2m', target: 0 },
        ],
        exec: EXEC[name],
      };
    } else {
      out[name] = {
        executor: 'constant-vus',
        vus: peak,
        duration: profile === 'smoke' ? '15s' : '1m',
        exec: EXEC[name],
      };
    }
  }
  return out;
}

// One resident (and scooter) per VU of the whole test: exec.vu.idInTest runs 1..sum of max VUs.
export function residentsNeeded(profile) {
  check(profile);
  return Object.values(PEAKS[profile]).reduce((sum, vus) => sum + vus, 0);
}
