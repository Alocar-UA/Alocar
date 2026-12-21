# Observabilidade (SCRUM-360)

O backend expõe métricas no formato Prometheus; o Prometheus recolhe-as a cada 5 s e o Grafana mostra
o dashboard **Alocar — visão geral**. Tudo sobe com o `docker compose` e chega à VM pelo CD (tag `v*`).

![Dashboard Grafana sob carga](reports/observability-dashboard.png)

_Captura de 21/12/2026: execução local da `main` (`63fd2a2`) com os dados da demo, o k6 (perfil `full`) e 200
trotinetes simuladas. Os valores não são da produção._

## Acesso

| O quê | Local | VM (rede UA / VPN) |
|---|---|---|
| Dashboard Grafana | http://localhost:3000 | http://deti-tqs-04.ua.pt:3000 |
| Prometheus | http://localhost:9090 | só na própria VM (`127.0.0.1:9090`), por exemplo com `ssh -L 9090:localhost:9090` |
| Métricas do backend | porta de gestão 8081, só na rede do compose | idem |

- O dashboard abre sem login, só de leitura (papel Viewer). Para editar, entrar como `admin` com a
  `GRAFANA_ADMIN_PASSWORD` (obrigatória: `.env` local, segredo do GitHub no CD). O Grafana só a aplica quando o volume `grafana-data` é criado (primeiro arranque); para a mudar depois: `docker compose -p alocar exec grafana grafana cli admin reset-admin-password <nova>`. As alterações feitas na
  interface não ficam: o dashboard vem de `observability/grafana/dashboards/alocar.json`, que é o que se altera.
- Portas configuráveis com `GRAFANA_PORT` e `PROMETHEUS_PORT` (`.env` local, variáveis do repositório no CD).

## Painéis

| Painel | Métrica | Para quê |
|---|---|---|
| Backend | `up{job="alocar-backend"}` | o Prometheus consegue recolher do backend |
| SLO6: health (7 dias) | `avg_over_time(probe_success{job="alocar-health"}[7d])` | fração de sondas a `/actuator/health` com 2xx (meta ≥ 99 %) |
| Pedidos por segundo | `http_server_requests_seconds_count` | carga por endpoint |
| Latência p95 por endpoint | `histogram_quantile(0.95, …_bucket)` | comparar com SLO1 (500 ms), SLO2 (300 ms), SLO5 (1 s) |
| Taxa de erros 5xx | `…_count{status=~"5.."}` / total | erros do servidor |
| SLO1 (POST /uses) | `increase` do bucket `le="0.5"` / total, só `POST /api/v1/uses`, no intervalo escolhido | SLO1 cumprido com ≥ 95 % (p95 < 500 ms) |
| SLO3: telemetria a tempo | `increase` do bucket `le="5.0"` / total de `alocar_telemetry_delay_seconds`, no intervalo escolhido | SLO3 cumprido com ≥ 95 %: leitura guardada até 5 s depois da hora da própria leitura (o simulador publica de 5 em 5 s) |
| SLO4: alertas detetados a tempo | `increase` do bucket `le="10.0"` / total de `alocar_alerts_detection_seconds`, no intervalo escolhido | SLO4 cumprido com ≥ 95 %: alerta aberto até 10 s depois da leitura, mais os 5 s de atualização do ecrã, dá ≤ 15 s |
| Utilizações ativas | `alocar_uses_active` | métrica de negócio |
| Trotinetes disponíveis | `alocar_scooters_available` | métrica de negócio |
| JVM, CPU, threads, Hikari | `jvm_*`, `process_cpu_usage`, `hikaricp_*` | saturação |

Os endpoints `/actuator/*` ficam fora dos painéis HTTP. O painel de latência usa eixo logarítmico até 1,2 s
para as linhas dos SLOs (0,3 s, 0,5 s e 1 s) ficarem sempre visíveis.

## Sonda de health e alertas (SLO6)

O serviço `blackbox` (`prom/blackbox-exporter:v0.30.0`, configuração de origem, módulo `http_2xx`) faz
`GET http://backend:8081/actuator/health` a cada 5 s para o Prometheus (job `alocar-health`, métrica
`probe_success`). As regras em `observability/prometheus/alerts.yml` aparecem no Grafana em
**Alerting → Alert rules** (regras geridas pela fonte de dados):

| Regra | Dispara quando |
|---|---|
| `AlocarHealthDown` | o health falha durante 1 minuto |
| `AlocarSLO6Availability` | menos de 99 % de sondas com sucesso nos últimos 7 dias, durante 5 minutos |
| `AlocarSLO1Latency` | p95 de `POST /uses` acima de 500 ms em 5 minutos, durante 5 minutos |
| `AlocarSLO3TelemetryDelay` | p95 do atraso da telemetria (hora da leitura → leitura guardada) acima de 5 s em 15 minutos, durante 5 minutos |
| `AlocarSLO4AlertDetection` | p95 da deteção de alertas (leitura → alerta aberto) acima de 10 s em 15 minutos, durante 5 minutos |

Ainda não há notificações (email/Slack): o alerta fica visível no Grafana e no Prometheus (`/alerts`).
O arranque conta para o SLO6: as sondas enquanto o backend arranca falham.

## Com o teste de carga k6 (SCRUM-358)

Durante um teste k6, o painel de latência p95 mostra a visão do servidor para cada endpoint, ao lado dos
SLOs. O Prometheus da VM não aceita remote write (ninguém de fora pode escrever séries); se for preciso
enviar as métricas do próprio k6, faz-se numa stack local ou de CI com `--web.enable-remote-write-receiver`
e `k6 run -o experimental-prometheus-rw` (documentação do k6).

## Logs estruturados

No compose o backend escreve logs JSON no formato ECS (`LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`).
O início de uma utilização e a devolução incluem `useId`, `residentId`, `scooterId`/`hubId` e `fineCents`:

```bash
docker compose logs backend | grep '"useId"'
```

## Verificação

`scripts/check-observability.sh` confirma que o Prometheus vê o backend (`up == 1`) e que o Grafana tem o
dashboard, e também que a sonda de health tem sucesso e que as regras de alerta foram carregadas;
corre no job `smoke-test` do CI.

## Notas

- O actuator (health e métricas) corre na porta de gestão `8081` (`management.server.port`, documentação do
  Spring Boot), que o compose não publica: a porta pública 8080 da API não serve `/actuator`. O Prometheus
  recolhe `backend:8081` pela rede do compose. O `PrometheusEndpointIT` confirma as duas coisas.
- Retenção do Prometheus: 7 dias ou 1 GB (disco da VM pequeno).
