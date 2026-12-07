# Plano — Observabilidade básica (SCRUM-360)

Design: [specs/2026-12-07-observabilidade-design.md](../specs/2026-12-07-observabilidade-design.md).
Branch `SCRUM-360-observabilidade-prometheus-grafana`, a partir do `main` (sem os PRs de login #42/#43).
Execução: subagent-driven development, cada tarefa em TDD (teste a falhar → código mínimo → verde → refactor),
com revisão no fim de cada tarefa. As tarefas 1–3 (backend) e a 4 (infraestrutura) tocam em ficheiros
diferentes e correm em paralelo.

## Tarefa 1 — Endpoint Prometheus com histogramas HTTP

- Teste primeiro: `adapters/web/PrometheusEndpointIT` (SpringBootTest + Testcontainers + MockMvc):
  - `GET /actuator/prometheus` responde 200 com `text/plain` / OpenMetrics, sem autenticação;
  - depois de um `GET /api/v1/hubs`, o texto tem `http_server_requests_seconds_bucket{...uri="/api/v1/hubs"...}`
    (histograma ligado) e a tag `application="alocar"`;
  - existe um bucket `le="0.3"` (SLO de 300 ms).
- Código: dependência `io.micrometer:micrometer-registry-prometheus` (versão gerida pelo Spring Boot);
  em `application.properties`: exposição `health,info,prometheus`, `management.metrics.tags.application=alocar`,
  `percentiles-histogram` e `slo` (300ms, 500ms, 1s) para `http.server.requests`.

## Tarefa 2 — Métricas de negócio

- Teste primeiro: `config/BusinessMetricsTest` (unitário, `SimpleMeterRegistry`, repositórios com Mockito):
  `alocar.uses.active` = `useRepository.countByEndedAtIsNull()` e `alocar.scooters.available` =
  `scooterRepository.countByStatus(AVAILABLE)`, lidos de novo em cada leitura do gauge.
- Teste de integração: o `PrometheusEndpointIT` vê `alocar_uses_active` e `alocar_scooters_available`.
- Código: métodos derivados nos dois repositórios; `MeterBinder` `BusinessMetrics` (`@Component`).

## Tarefa 3 — Logs estruturados das utilizações

- Teste primeiro: em `UseServiceTest`, um `ListAppender` do Logback no logger do `UseService` mostra
  um evento `Use started` com pares `useId`, `residentId`, `scooterId`, `hubId`, e um `Scooter returned`
  com `useId`, `residentId`, `hubId`, `fineCents`.
- Código: `LOG.atInfo().addKeyValue(...).log(...)` no fim de `start` e `returnScooter`.
- Compose: `LOGGING_STRUCTURED_FORMAT_CONSOLE: ecs` no serviço `backend` (tarefa 4).

## Tarefa 4 — Prometheus e Grafana no compose

- Teste primeiro: `scripts/check-observability.sh` (curl + jq): Prometheus pronto, alvo `alocar-backend`
  com `up == 1`, Grafana `/api/health` ok e dashboard `alocar-overview` encontrado em `/api/search`.
  Corre a falhar com o compose atual.
- Código: `observability/prometheus/prometheus.yml` (recolha 5 s de `backend:8080/actuator/prometheus`);
  `observability/grafana/provisioning/{datasources,dashboards}/*.yml`; `observability/grafana/dashboards/alocar.json`
  com: estado (up), pedidos/s, p95 por endpoint com linhas dos SLOs, taxa de 5xx, % pedidos ≤ 500 ms,
  heap JVM, CPU, threads, ligações Hikari, utilizações ativas, trotinetes disponíveis.
  Serviços `prometheus` e `grafana` com healthcheck, volumes e portas configuráveis; `.env.example`;
  `GRAFANA_ADMIN_PASSWORD` no `cd.yml`. O `smoke-test` do CI corre o script.

## Tarefa 5 — Documentação e evidência

- `docs/observability.md` (como aceder, painéis, como usar com o k6), secção no README,
  `docs/traceability.md` se aplicável, captura `docs/reports/observability-dashboard.png` com carga gerada.
- Verificação final: `./mvnw verify`, compose completo + script, CI verde no PR.
