# Alocar

[![CI](https://github.com/Alocar-UA/Alocar/actions/workflows/ci.yml/badge.svg)](https://github.com/Alocar-UA/Alocar/actions/workflows/ci.yml)

## Project abstract

**Alocar** is a shared electric-scooter service for residents of residences and condominiums
(TQS 2026 group project, *Service pools* concretization), run as a franchise network with one
franchise per city.

Each client residence (a *subfleet*) has a hub with scooters. A resident signs up through the
residence's link, picks a free scooter at the hub (no advance booking), chooses how long they will
use it and pays that time up front, then returns it to the same hub. Returning it 10 minutes late or
more costs a fine that grows with the delay. Scooters send their location and speed every 5 seconds,
used to confirm returns and to detect possible theft. The franchisee pays the residence owner, as
with a vending machine.

The product specification (stories US01–US10, business rules BR1–BR12) is in the Product Specs
report; [`docs/traceability.md`](docs/traceability.md) maps the rules to their tests.

## Project team

| Role             | Member          |
| ---------------- | --------------- |
| Team Coordinator | Pedro Gonçalves |
| Product Owner    | Bernardo Santos |
| QA Engineer      | Diogo Ruivo     |
| DevOps Master    | Duarte Candeias |

## Project bookmarks

- Jira backlog: project `SCRUM` (Xray test plan in the repository variable `XRAY_TEST_PLAN_KEY`)
- Related repositories: none (single repository)
- API documentation (OpenAPI / Swagger UI): local http://localhost:8080/swagger-ui.html, deployed http://deti-tqs-04.ua.pt:8080/swagger-ui.html (UA network / VPN)
- Static analysis dashboard (SonarCloud): https://sonarcloud.io/summary/overall?id=Alocar-UA_Alocar
- Observability dashboard (Grafana): local http://localhost:3000, deployed http://deti-tqs-04.ua.pt:3000 (UA network / VPN, read-only without login); Prometheus only on the VM itself (127.0.0.1:9090). See [docs/observability.md](docs/observability.md)
- Deployed application: http://deti-tqs-04.ua.pt/ (UA network / VPN), deployed by CD from each release tag (`v0.4`, `v1.0`, ...) on `main`; see [docs/deployment.md](docs/deployment.md)
- Reports ([`docs/`](docs/README.md)):
  - Product Specification: [PDF](docs/reports/Alocar-Product-Specs.pdf) · [DOCX](docs/reports/Alocar-Product-Specs.docx)
  - QA Manual (final, with the practices compliance table): [PDF](docs/reports/Alocar-QA-Manual.pdf) · [DOCX](docs/reports/Alocar-QA-Manual.docx); first version: [v1 PDF](docs/reports/Alocar-QA-Manual-v1.pdf)
  - Load tests (k6, SLOs): [docs/load-tests.md](docs/load-tests.md). With the stack running (`docker compose up -d --build`, `DEMO_PASSWORD` set), run `DEMO_PASSWORD=... load-tests/run.sh short http://localhost:8080`
  - Diagrams: [domain classes](docs/diagrams/class-diagram.png) · [scooter states](docs/diagrams/scooter-state-diagram.png)

## Repository layout

| Path        | Content                                                     |
| ----------- | ----------------------------------------------------------- |
| `backend/`  | Spring Boot 4 / Java 21 REST API (Maven)                    |
| `frontend/` | React + Vite + TypeScript web UI                            |
| `load-tests/` | k6 load test against the SLOs, see [docs/load-tests.md](docs/load-tests.md) |
| `docs/`     | Our reports (`reports/`), diagrams (`diagrams/`), course material |
| `observability/` | Prometheus scrape config and Grafana provisioning + dashboard |
| `scripts/`  | Setup check, CI and staging helpers, demo of the return by the lock |
| `.github/`  | CI workflow, Dependabot, pull request template              |

## Running locally

Required tools and minimum versions are listed in [`requirements.txt`](requirements.txt).
Check them, and install what is missing, with:

```bash
./scripts/setup-dev.sh          # add --check to only check
```

```bash
# Whole stack (PostgreSQL + backend + frontend + Prometheus + Grafana) with Docker Compose
cp .env.example .env   # then set DB_PASSWORD, JWT_SECRET (openssl rand -base64 48), DEMO_PASSWORD and GRAFANA_ADMIN_PASSWORD
docker compose up --build
# UI: http://localhost   API docs: http://localhost:8080/swagger-ui.html   Grafana: http://localhost:3000
# Prometheus: http://localhost:9090 (health and metrics are on the backend's management port 8081, inside the compose network)

# Backend only: unit tests (Surefire) + integration and Gherkin acceptance tests with
# Testcontainers (Failsafe) + JaCoCo. Cucumber reports: backend/target/cucumber-reports/
cd backend && ./mvnw verify

# Frontend only
cd frontend && npm ci && npm run lint && npm test && npm run dev
```

### Showing the return by the lock (US04)

Locking a scooter back at its pick-up hub ends the use. The simulator never moves a scooter that a
resident picked up, so a script publishes the readings of one ride. With the whole stack running, log in
as `tiago.mendes.1@exemplo.pt`, pick up TR-001 at Hub Bloco A and open «Utilização em curso»; then, from
the repository root:

```bash
scripts/demo-lock.sh TR-001   # the scooter leaves the hub; press Enter to lock it back
```

The simulator is stopped during the ride and started again at the end.

### Logging in locally

The API needs a token (BR12): only login, account activation, sign-up through a join link,
`/actuator/health` and the API docs are public. The demonstration accounts are
`franqueador@alocar.demo` (franchisor), `franqueado.valedaria@alocar.demo` (franchisee of Vale da Ria),
`gestor.acacias@alocar.demo` (manager of Quinta das Acácias) and the residents
`tiago.mendes.1@exemplo.pt`, `rita.faria.2@exemplo.pt` and `hugo.pires.3@exemplo.pt`. Their password is
whatever you set as `DEMO_PASSWORD` in `.env` (15 to 64 characters, not a common password, or the
backend does not start; left empty, nobody can log in with them). Only these six accounts get it,
and only while they have no password yet (and no pending activation link): changing `DEMO_PASSWORD`
later has no effect on an account that already got one. To rotate it, clear those hashes
(`UPDATE accounts SET password_hash = NULL WHERE demo;`) and restart the backend. A demonstration
account re-invited to another email stops being one.
Other residents that existed before this deployment get an account without a password and cannot
log in until a password-reset flow exists (the data is synthetic).

```bash
curl -s -X POST http://localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email": "franqueador@alocar.demo", "password": "<your DEMO_PASSWORD>"}'
# then: curl -H "Authorization: Bearer <token>" http://localhost:8080/api/v1/hubs
```

In the web app, open `/entrar` and log in with one of these accounts; the menu shows only the pages of
that role. New accounts (a franchise holder registered by the franchisor, a manager invited by the
franchisee) get an activation link `/ativar?token=...`, shown once on screen to copy and send. It is
valid for 24 hours and sets the first password. The session lives in the browser tab (`sessionStorage`)
and ends when the tab closes or after 8 hours.

In Swagger UI, log in through `POST /api/v1/auth/login` and paste the token in *Authorize*.
See [`docs/deployment.md`](docs/deployment.md) for the secrets on the VM.

See [`CONTRIBUTING.md`](CONTRIBUTING.md) for the workflow and [`AGENTS.md`](AGENTS.md) for AI agent instructions.
