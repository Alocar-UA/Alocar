// SLO3 row of the k6 summary, from the backend metrics before and after the run (see lib/slo3.js).
// Usage: node slo3-report.js <metrics-at-start> <metrics-at-end> <scooters> <seconds> <summary.md>
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { evaluateSlo3, readDelay, withSlo3Row } from './lib/slo3.js';

const [startFile, endFile, scooters, seconds, summary] = process.argv.slice(2);
const start = readDelay(readFileSync(startFile, 'utf8'));
const end = readDelay(readFileSync(endFile, 'utf8'));
const row = evaluateSlo3(start, end, Number(scooters), Number(seconds));
writeFileSync(summary, withSlo3Row(existsSync(summary) ? readFileSync(summary, 'utf8') : '', row));
console.log(`SLO3: ${row.measured}: ${row.ok ? 'OK' : 'Falhou'}`);
process.exit(row.ok ? 0 : 1);
