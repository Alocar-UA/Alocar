# Observabilidade (SCRUM-360)

O backend expõe métricas no formato Prometheus; o Prometheus recolhe-as a cada 5 s e o Grafana mostra
o dashboard **Alocar — visão geral**. Tudo sobe com o `docker compose` e chega à VM pelo CD (tag `v*`).

![Dashboard Grafana sob carga](reports/observability-dashboard.png)

## Acesso

| O quê | Local | VM (rede UA / VPN) |
|---|---|---|
| Dashboard Grafana | http://localhost:3000 | http://deti-tqs-04.ua.pt:3000 |
| Prometheus | http://localhost:9090 | http://deti-tqs-04.ua.pt:9090 |
| Métricas do backend | http://localhost:8080/actuator/prometheus | http://deti-tqs-04.ua.pt:8080/actuator/prometheus |

- O dashboard abre sem login, só de leitura (papel Viewer). Para editar, entrar como `admin` com a
  `GRAFANA_ADMIN_PASSWORD` (segredo do GitHub no CD; se faltar, é a `DB_PASSWORD`). As alterações feitas na
  interface não ficam: o dashboard vem de `observability/grafana/dashboards/alocar.json`, que é o que se altera.
- Portas configuráveis com `GRAFANA_PORT` e `PROMETHEUS_PORT` (`.env` local, variáveis do repositório no CD).

## Painéis

| Painel | Métrica | Para quê |
|---|---|---|
| Backend ativo (up) | `up{job="alocar-backend"}` | o Prometheus consegue recolher do backend |
| Pedidos por segundo | `http_server_requests_seconds_count` | carga por endpoint |
| Latência p95 por endpoint | `histogram_quantile(0.95, …_bucket)` | comparar com SLO1 (500 ms), SLO2 (300 ms), SLO5 (1 s) |
| Taxa de erros 5xx | `…_count{status=~"5.."}` / total | erros do servidor |
| Pedidos dentro de 500 ms | bucket `le="0.5"` / total | fração dentro do SLO1 |
| Utilizações ativas | `alocar_uses_active` | métrica de negócio |
| Trotinetes disponíveis | `alocar_scooters_available` | métrica de negócio |
| JVM, CPU, threads, Hikari | `jvm_*`, `process_cpu_usage`, `hikaricp_*` | saturação |

Os endpoints `/actuator/*` ficam fora dos painéis HTTP.

## Com o teste de carga k6 (SCRUM-358)

O Prometheus aceita remote write, por isso o k6 pode enviar as suas próprias métricas:

```bash
K6_PROMETHEUS_RW_SERVER_URL=http://deti-tqs-04.ua.pt:9090/api/v1/write \
K6_PROMETHEUS_RW_TREND_STATS="p(95),p(99),avg,max" \
k6 run -o experimental-prometheus-rw script.js
```

Mesmo sem isso, durante o teste o painel de latência p95 mostra a visão do servidor para cada endpoint.

## Logs estruturados

No compose o backend escreve logs JSON no formato ECS (`LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`).
O início de uma utilização e a devolução incluem `useId`, `residentId`, `scooterId`/`hubId` e `fineCents`:

```bash
docker compose logs backend | grep '"useId"'
```

## Verificação

`scripts/check-observability.sh` confirma que o Prometheus vê o backend (`up == 1`) e que o Grafana tem o
dashboard; corre no job `smoke-test` do CI.

## Notas

- `/actuator/prometheus` não tem autenticação, como o `/actuator/health`: o Prometheus recolhe sem token.
  Quando a autenticação (SCRUM-361) entrar, este caminho tem de estar nos caminhos públicos;
  o `PrometheusEndpointIT` falha se não estiver.
- Retenção do Prometheus: 7 dias ou 1 GB (disco da VM pequeno).
