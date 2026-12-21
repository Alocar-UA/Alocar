# Testes de carga (k6)

Teste de carga com [k6](https://k6.io/) que verifica os SLOs do QA Manual v1 (§5.4) que dependem só
da API (SCRUM-358). Desenho completo em
[`superpowers/specs/2026-12-07-k6-slos-design.md`](superpowers/specs/2026-12-07-k6-slos-design.md).

## O que mede

O script `load-tests/peak.js` reproduz o «pico das 8:30»: residentes a levantar e devolver
trotinetes ao mesmo tempo, enquanto outros consultam o hub. O k6 termina com código 99 se algum
threshold falhar, e o job falha.

| SLO | Meta (QA Manual v1) | Estado |
| --- | --- | --- |
| SLO1 | p95 de `POST /uses` < 500 ms com 50 utilizadores; erros < 1 % | Medido |
| SLO2 | p95 de `GET /hubs/{id}/scooters` < 300 ms com 100 utilizadores | Medido |
| SLO3 | p95 do atraso da telemetria < 5 s com 200 trotinetes | No staging da VM (workflow `staging.yml`), ao lado do k6: `slo3.sh` regista 200 trotinetes, põe o simulador a publicar a telemetria delas durante o teste e lê no backend a métrica `alocar_telemetry_delay_seconds` antes e depois. Passa com ≥ 95 % das leituras guardadas em ≤ 5 s (o mesmo que p95 ≤ 5 s) e ≥ 90 % das leituras esperadas (200 × duração / 5 s). Em produção: painel «SLO3: telemetria a tempo» e regra `AlocarSLO3TelemetryDelay` (ver `docs/observability.md`) |
| SLO4 | Alerta (excesso de velocidade ou possível roubo) ≤ 15 s | Não medido pelo k6: medido no Prometheus, `alocar_alerts_detection_seconds` (10 s no backend + 5 s de atualização do ecrã), painel «SLO4: alertas detetados a tempo» e regra `AlocarSLO4AlertDetection` (US12, #60) |
| SLO5 | p95 de terminar a utilização e cobrar < 1 s | Medido em `POST /uses/{id}/return` |
| SLO6 | ≥ 99 % de pedidos de health com sucesso por semana | Não é k6: sonda no Prometheus (SCRUM-360). O k6 só verifica no arranque que `GET /api/v1/hubs` responde 401 (o actuator está na porta de gestão 8081, que o compose não publica) |

Nota: o QA Manual v1 chama `POST /uses/{id}/end` ao endpoint do SLO5; o endpoint real é
`POST /uses/{id}/return`.

### Perfis (variável `PROFILE`)

| Perfil | Uso | Forma |
| --- | --- | --- |
| `smoke` | validar o script | 1 VU por cenário, 15 s |
| `short` | staging da VM, depois de cada merge que mexe no backend, no simulador ou em `load-tests/` | 50 VUs de utilizações + 100 de consultas, 1 min |
| `full` | a pedido (Actions > Staging > Run workflow), por exemplo antes de uma release | rampa 2 min, 6 min no pico, descida 2 min |

### Dados criados

Cada execução cria dados fictícios pela API pública: uma subfrota «Residência Carga k6 <run>»,
ceil(N/50) hubs, N trotinetes e N residentes (`carga-<run>-<n>@alocar.test`), com N = total de VUs
(2 no `smoke`, 150 no `short` e no `full`). Por isso **não se corre contra a base de dados de produção da VM**: corre contra o staging, cuja base de
dados é apagada em cada deploy.

## Como correr localmente

Precisa de Docker. Levantar o stack com a password do franqueado de demonstração e correr:

```bash
export DEMO_PASSWORD='<password do franqueado de demonstração>'
docker compose up -d --build
load-tests/run.sh short http://localhost:8080
```

Crie o `.env` (cópia de `.env.example`) com `DB_PASSWORD` e `JWT_SECRET` definidos. A `DEMO_PASSWORD` só é
aplicada às contas de demonstração que ainda não têm password (volume novo); se o volume já existir, corra
`docker compose down -v` antes.

Para medir também o SLO3 com 200 trotinetes (precisa de `curl`, `jq` e `node`; constrói a imagem do simulador):

```bash
load-tests/slo3.sh start http://localhost:8080   # regista as 200 trotinetes e arranca o simulador
load-tests/run.sh short http://localhost:8080
load-tests/slo3.sh finish                         # para o simulador e escreve a linha SLO3 no summary.md
```

`SLO3_SCOOTERS` muda o número de trotinetes. Cada execução cria uma subfrota «Residência Carga SLO3 <hora>»
com 4 hubs de 50 lugares, como os dados do k6.

`run.sh [smoke|short|full] [url]` usa a imagem `grafana/k6:2.4.0`; `DOCKER="sudo -E docker"` muda o
comando do Docker (o `-E` é preciso para o `sudo` não apagar `DEMO_PASSWORD`; a alternativa é o utilizador
estar no grupo `docker`). Os testes dos módulos auxiliares correm com `cd load-tests && node --test`.

## Onde ver os resultados

- Local: `load-tests/results/summary.md` (tabela SLO · meta · medido · OK/Falhou) e `summary.json`.
- Staging: no resumo do job «load test on staging» (separador «Summary» do run do workflow **Staging**)
  e no artefacto `load-test-results`.
- O k6 e o SLO3 correm **na VM**, contra o staging (`.github/workflows/staging.yml`, runner self-hosted,
  imagem `grafana/k6`), não nos runners do GitHub: depois de cada merge no `main` com o CI verde, quando
  mudou alguma coisa em `backend/`, `simulator/`, `load-tests/` ou nos ficheiros do compose desde a última
  execução que passou (`scripts/staging-plan.sh`). Perfil `short` nessas execuções automáticas, para não
  carregar a VM (onde também corre a produção) mais do que 1 min; o `full` corre a pedido. Já não há
  execução noturna: sem mudanças, voltaria a medir o mesmo. O CI de um PR que mude `load-tests/` corre só os
  testes unitários dos módulos auxiliares (job `load-test-code`).

## Limitações

- No staging, o k6, o backend e o PostgreSQL do staging partilham a VM com a produção. Os números são os
  da VM, mas dependem do que a produção estiver a fazer nesse momento; o job `plan` do workflow regista
  CPUs, memória e disco da VM no início de cada execução.
- SLO4 e SLO6 não são medidos aqui: medem-se no Prometheus (o SLO4 por uma métrica do backend, o SLO6 por uma sonda, SCRUM-360; ver `docs/observability.md`). O SLO3 é medido no staging, ao lado do k6.
- O SLO3 mede as trotinetes paradas no hub (`tripProbability: 0`): o atraso não depende do movimento, só do número de leituras por segundo (200 / 5 s = 40 por segundo).
- O `short` (1 min a carga constante, sem rampa) não substitui o `full` (10 min com rampa até 50 e 100
  utilizadores) que o QA Manual pede para validar os SLOs.
- SLO5 mede só devoluções a tempo: cada utilização é devolvida logo a seguir a começar, por isso não há
  coima nem chamada ao gateway de pagamento na devolução (o pagamento da duração acontece no início, em
  `POST /uses`). Uma devolução com coima precisa de 10 min de atraso depois de uma duração mínima de
  10 min, o que não cabe nos perfis `short` (1 min) nem `full` (10 min). O ramo mais lento do SLO5 fica
  por medir; um teste de integração ou um relógio controlável no backend seriam a forma de o cobrir.
- Base de dados quase vazia (seed de demonstração mais o que o `setup()` cria) e k6, backend e PostgreSQL
  na mesma máquina, sem latência de rede: os p95 são otimistas face a dados representativos na VM.

## Resultados de referência

Execução local de 7 Dez 2026: contentor de desenvolvimento na cloud (4 vCPU, 15 GB RAM), backend com
`java -jar` e PostgreSQL 16 em Docker na mesma máquina, k6 2.4.0 em Docker, perfil `short` (150 VUs =
50 utilizações + 100 consultas, 1 min mais cerca de 20 s de preparação).

| SLO | Meta | p95 | Máximo | Resultado |
| --- | --- | --- | --- | --- |
| SLO1, `POST /uses` | p95 < 500 ms, erros < 1 % | 16,0 ms (erros 0 %) | 173 ms | OK |
| SLO2, `GET /hubs/{id}/scooters` | p95 < 300 ms | 8,3 ms | 129 ms | OK |
| SLO5, `POST /uses/{id}/return` | p95 < 1000 ms | 11,9 ms | 140 ms | OK |

12 456 pedidos, 0 erros; 3000 utilizações iniciadas e devolvidas. O perfil `smoke` também passou.
Teste negativo: com um threshold impossível o k6 sai com código 99.

- Primeiro run do CI (`short`, runner `ubuntu-latest`, stack em Docker Compose, 7 Dez 2026,
  [run 47934333863](https://github.com/Alocar-UA/Alocar/actions/runs/47934333863)): p95 SLO1 26,8 ms
  (erros 0 %), SLO2 13,1 ms, SLO5 21,3 ms; todos OK.
- Primeiro `full` no `main` (10 Dez 2026, «Run workflow»,
  [run 48568687624](https://github.com/Alocar-UA/Alocar/actions/runs/48568687624)): p95 SLO1 5,7 ms
  (erros 0 %), SLO2 3,8 ms, SLO5 4,6 ms; todos OK. A execução agendada das 03:17 UTC desse dia não
  aconteceu (o GitHub não garante as execuções agendadas). A primeira tentativa falhou a construir a imagem do
  backend porque o Maven Central respondeu 429; a segunda passou.
- SLO3 com `slo3.sh` (10 Dez 2026, local, perfil `short`): 200 trotinetes, 3573 leituras em 1,4 min,
  100 % guardadas em menos de 5 s; OK.

## Próximos passos

- Prometheus: quando o SCRUM-360 entrar, o k6 pode enviar métricas com `-o experimental-prometheus-rw`
  e `K6_PROMETHEUS_RW_SERVER_URL=http://<host>:9090/api/v1/write` (Prometheus com
  `--web.enable-remote-write-receiver`); o dashboard «Alocar» mostra então o p95 do lado do servidor.
- Correr na VM com um stack descartável, para não escrever na base de dados de demonstração.
- Corrigir o QA Manual: `POST /uses/{id}/end` → `POST /uses/{id}/return`.
