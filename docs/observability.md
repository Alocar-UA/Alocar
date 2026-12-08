# Observabilidade (SCRUM-360)

O backend expõe métricas no formato Prometheus; o Prometheus recolhe-as a cada 5 s e o Grafana mostra
o dashboard **Alocar — visão geral**. Tudo sobe com o `docker compose` e chega à VM pelo CD (tag `v*`).

![Dashboard Grafana sob carga](reports/observability-dashboard.png)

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
dashboard; corre no job `smoke-test` do CI.

## Notas

- O actuator (health e métricas) corre na porta de gestão `8081` (`management.server.port`, documentação do
  Spring Boot), que o compose não publica: a porta pública 8080 da API não serve `/actuator`. O Prometheus
  recolhe `backend:8081` pela rede do compose. O `PrometheusEndpointIT` confirma as duas coisas.
- Retenção do Prometheus: 7 dias ou 1 GB (disco da VM pequeno).
