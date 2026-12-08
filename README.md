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

| Role             | Member |
| ---------------- | ------ |
| Team Coordinator | _TBD_  |
| Product Owner    | _TBD_  |
| QA Engineer      | _TBD_  |
| DevOps Master    | _TBD_  |

## Project bookmarks

- Jira backlog: project `SCRUM` (Xray test plan in the repository variable `XRAY_TEST_PLAN_KEY`)
- Related repositories: none (single repository)
- API documentation (OpenAPI / Swagger UI): local http://localhost:8080/swagger-ui.html, deployed http://deti-tqs-04.ua.pt:8080/swagger-ui.html (UA network / VPN)
- Static analysis dashboard (SonarCloud): _TBD_
- Observability dashboard (Grafana): local http://localhost:3000, deployed http://deti-tqs-04.ua.pt:3000 (UA network / VPN, read-only without login); Prometheus only on the VM itself (127.0.0.1:9090). See [docs/observability.md](docs/observability.md)
- Deployed application: http://deti-tqs-04.ua.pt/ (UA network / VPN), deployed by CD from each release tag (`v0.4`, `v1.0`, ...) on `main`; see [docs/deployment.md](docs/deployment.md)
- Reports ([`docs/`](docs/README.md)):
  - Product Specification: [PDF](docs/reports/Alocar-Product-Specs.pdf) · [DOCX](docs/reports/Alocar-Product-Specs.docx)
  - QA Manual v1: [PDF](docs/reports/Alocar-QA-Manual-v1.pdf) · [DOCX](docs/reports/Alocar-QA-Manual-v1.docx)
  - Diagrams: [domain classes](docs/diagrams/class-diagram.png) · [scooter states](docs/diagrams/scooter-state-diagram.png)

## Repository layout

| Path        | Content                                                     |
| ----------- | ----------------------------------------------------------- |
| `backend/`  | Spring Boot 4 / Java 21 REST API (Maven)                    |
| `frontend/` | React + Vite + TypeScript web UI                            |
| `docs/`     | Our reports (`reports/`), diagrams (`diagrams/`), course material |
| `observability/` | Prometheus scrape config and Grafana provisioning + dashboard |
| `.github/`  | CI workflow, Dependabot, pull request template              |

## Running locally

Required tools and minimum versions are listed in [`requirements.txt`](requirements.txt).
Check them, and install what is missing, with:

```bash
./scripts/setup-dev.sh          # add --check to only check
```

```bash
# Whole stack (PostgreSQL + backend + frontend + Prometheus + Grafana) with Docker Compose
cp .env.example .env   # then set DB_PASSWORD and GRAFANA_ADMIN_PASSWORD
docker compose up --build
# UI: http://localhost   API docs: http://localhost:8080/swagger-ui.html   Grafana: http://localhost:3000
# Prometheus: http://localhost:9090 (health and metrics are on the backend's management port 8081, inside the compose network)

# Backend only: unit tests (Surefire) + integration and Gherkin acceptance tests with
# Testcontainers (Failsafe) + JaCoCo. Cucumber reports: backend/target/cucumber-reports/
cd backend && ./mvnw verify

# Frontend only
cd frontend && npm ci && npm run lint && npm test && npm run dev
```

See [`CONTRIBUTING.md`](CONTRIBUTING.md) for the workflow and [`AGENTS.md`](AGENTS.md) for AI agent instructions.
