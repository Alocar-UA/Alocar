# Observabilidade básica — design (SCRUM-360)

Data: 7 Dez 2026 · Jira: [SCRUM-360](https://ua-tqs-project.atlassian.net/browse/SCRUM-360) · Iteração I4 (fecha 8 Dez, 09:00 UTC)

## Objetivo

O backend expõe métricas que o Prometheus recolhe e um dashboard Grafana mostra no ambiente de deploy
(deti-tqs-04). Serve o checkpoint da I5 (dashboard de observabilidade) e o teste de carga k6 da
SCRUM-358: durante um teste, o dashboard mostra a latência p95 de cada endpoint face aos SLOs.

## Critérios de aceitação (da SCRUM-360) e como os cumprimos

| Critério | Como |
|---|---|
| `/actuator/prometheus` e `/actuator/health` ativos | `micrometer-registry-prometheus` + `management.endpoints.web.exposure.include=health,info,prometheus` |
| Prometheus e Grafana no compose da VM, config no repositório, deploy pelo CD | serviços `prometheus` e `grafana` no `docker-compose.yml`; config em `observability/`; o CD já faz `docker compose up` do ficheiro, por isso sobem no próximo `v*` |
| Dashboard provisionado de ficheiro: pedidos/s, p95 por endpoint (SLOs), 5xx, up, JVM | `observability/grafana/dashboards/alocar.json` + provisioning de datasource e dashboards |
| Pelo menos uma métrica de negócio | gauges `alocar.uses.active` e `alocar.scooters.available` |
| Logs estruturados com id da utilização/residente | `logging.structured.format.console=ecs` no compose; `UseService` regista início e devolução com `useId`, `residentId`, `scooterId`, `hubId` como pares chave-valor |
| Instruções no README e captura de ecrã | secção «Observabilidade» no README + `docs/observability.md` + `docs/reports/observability-dashboard.png` |

## Decisões

Marcado **[oficial]** o que vem da documentação oficial; **[nossa]** é sugestão nossa, fácil de mudar.

1. **Métricas HTTP.** O Spring Boot regista `http.server.requests` (tags `method`, `uri`, `status`,
   `outcome`) [oficial: Spring Boot, Metrics]. Ligamos `management.metrics.distribution.percentiles-histogram.http.server.requests=true`
   para o Grafana calcular o p95 com `histogram_quantile` [oficial: propriedade por medidor do Spring Boot;
   `histogram_quantile` é a forma recomendada pela documentação do Prometheus para percentis agregáveis].
   Também `management.metrics.distribution.slo.http.server.requests=300ms,500ms,1s`, que são os limites dos
   SLO1/SLO2/SLO5 do QA Manual, para contar a fração de pedidos dentro de cada SLO [nossa].
2. **Tag comum** `application=alocar` via `management.metrics.tags.application` [oficial: propriedade];
   o nome da tag é sugestão nossa.
3. **Métricas de negócio** [nossa]: `alocar.uses.active` (utilizações sem `endedAt`) e
   `alocar.scooters.available` (trotinetes com estado disponível). São gauges lidos da base de dados em cada
   recolha (a cada 5 s), num `MeterBinder` próprio, para não mexer no construtor dos serviços (os PRs de
   login #42/#43 mexem nos mesmos serviços).
4. **Logs estruturados.** Formato ECS na consola, ativado por variável de ambiente
   `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` só no compose [oficial: `logging.structured.format.console`
   aceita `ecs`, `gelf`, `logstash` e inclui MDC e pares `addKeyValue`]. Em desenvolvimento e nos testes
   os logs continuam legíveis [nossa].
5. **Prometheus** `prom/prometheus:v3.16.0` (última estável no Docker Hub a 7 Dez). Recolha a cada 5 s
   (o default é 1 min; 5 s dá resolução para um teste k6 curto) [nossa]. Retenção 7 dias / 1 GB porque o
   disco da VM é pequeno [nossa]. Com `--web.enable-remote-write-receiver` para o k6 poder enviar as
   suas métricas com `-o experimental-prometheus-rw` [oficial: documentação do k6].
6. **Grafana** `grafana/grafana:13.2.7` (última estável). Acesso anónimo só de leitura (papel Viewer)
   para os docentes verem o dashboard sem conta [nossa]; admin com `GRAFANA_ADMIN_PASSWORD`
   (segredo no GitHub; se faltar, o compose usa a `DB_PASSWORD`, para o deploy de amanhã não falhar) [nossa].
   Porta 3000 na VM (`GRAFANA_PORT`), Prometheus na 9090 (`PROMETHEUS_PORT`) [nossa].
7. **Segurança.** `/actuator/prometheus` fica público como `/actuator/health`. Quando o PR #42 (login)
   entrar, o caminho tem de ir para os `PUBLIC_PATHS` da `SecurityConfiguration`; um teste deste PR
   falha se isso não acontecer [nossa].
8. **CI.** O job `smoke-test` já sobe o compose; passa a verificar que o Prometheus vê o backend
   (`up == 1`) e que o Grafana tem o dashboard provisionado [nossa].

## Fora de âmbito

Tracing distribuído, alertas (Alertmanager), métricas do Postgres e do nginx, logs centralizados (Loki).
Ficam como sugestão para a I5 se houver tempo.
