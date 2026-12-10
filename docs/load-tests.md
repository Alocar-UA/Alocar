# Testes de carga (k6)

Teste de carga com [k6](https://k6.io/) que verifica os SLOs do QA Manual v1 (§5.4) que dependem só
da API (SCRUM-358). Desenho completo em
[`superpowers/specs/2026-12-07-k6-slos-design.md`](superpowers/specs/2026-12-07-k6-slos-design.md).

## O que mede

O script `load-tests/peak.js` reproduz o «pico das 8:30»: residentes a levantar e devolver
trotinetes ao mesmo tempo, enquanto outros consultam o hub. O k6 termina com código 99 se algum
threshold falhar, e o job de CI falha.

| SLO | Meta (QA Manual v1) | Estado |
| --- | --- | --- |
| SLO1 | p95 de `POST /uses` < 500 ms com 50 utilizadores; erros < 1 % | Medido |
| SLO2 | p95 de `GET /hubs/{id}/scooters` < 300 ms com 100 utilizadores | Medido |
| SLO3 | p95 do atraso da telemetria < 5 s com 200 trotinetes | Não medido pelo k6 (a telemetria chega por MQTT a partir do simulador): medido no Prometheus, `alocar_telemetry_delay_seconds`, painel «SLO3: telemetria a tempo» e regra `AlocarSLO3TelemetryDelay` (SCRUM-1018; ver `docs/observability.md`) |
| SLO4 | Alerta de roubo ≤ 15 s | Não medido pelo k6: medido no Prometheus, `alocar_alerts_detection_seconds` (10 s no backend + 5 s de atualização do ecrã), painel «SLO4: alertas detetados a tempo» e regra `AlocarSLO4AlertDetection` (US12, #60) |
| SLO5 | p95 de terminar a utilização e cobrar < 1 s | Medido em `POST /uses/{id}/return` |
| SLO6 | ≥ 99 % de pedidos de health com sucesso por semana | Não é k6: sonda no Prometheus (SCRUM-360). O k6 só verifica no arranque que `GET /api/v1/hubs` responde 401 (o actuator está na porta de gestão 8081, que o compose não publica) |

Nota: o QA Manual v1 chama `POST /uses/{id}/end` ao endpoint do SLO5; o endpoint real é
`POST /uses/{id}/return`.

### Perfis (variável `PROFILE`)

| Perfil | Uso | Forma |
| --- | --- | --- |
| `smoke` | validar o script | 1 VU por cenário, 15 s |
| `short` | CI em cada push e PR | 50 VUs de utilizações + 100 de consultas, 1 min |
| `full` | noturno e a pedido | rampa 2 min, 6 min no pico, descida 2 min |

### Dados criados

Cada execução cria dados fictícios pela API pública: uma subfrota «Residência Carga k6 <run>»,
ceil(N/50) hubs, N trotinetes e N residentes (`carga-<run>-<n>@alocar.test`), com N = total de VUs
(2 no `smoke`, 150 no `short` e no `full`). Por isso **não se corre contra a base de dados da VM de
demonstração**.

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

`run.sh [smoke|short|full] [url]` usa a imagem `grafana/k6:2.4.0`; `DOCKER="sudo -E docker"` muda o
comando do Docker (o `-E` é preciso para o `sudo` não apagar `DEMO_PASSWORD`; a alternativa é o utilizador
estar no grupo `docker`). Os testes dos módulos auxiliares correm com `cd load-tests && node --test`.

## Onde ver os resultados

- Local: `load-tests/results/summary.md` (tabela SLO · meta · medido · OK/Falhou) e `summary.json`.
- CI: no resumo do job (separador «Summary» do run) e no artefacto `load-test-results`.
- Job `load-test` em `ci.yml` (perfil `short`, depois de `backend` e `frontend`) e workflow
  `load-test.yml`: todas as noites às 03:17 UTC (perfil `full`) e a pedido (`Run workflow`, com
  escolha do perfil). O `full` só corre depois do merge no `main` (às 03:17 UTC ou em «Run workflow»),
  porque `schedule` e `workflow_dispatch` precisam do workflow no ramo por omissão. O GitHub desativa os
  workflows agendados de repositórios públicos após 60 dias sem atividade no repositório.

## Limitações

- O runner `ubuntu-latest` de um repositório público tem 4 CPUs e 16 GB de RAM
  ([GitHub-hosted runners](https://docs.github.com/en/actions/reference/runners/github-hosted-runners)),
  partilhados pelo k6, pelo backend e pelo PostgreSQL. Os números são indicativos, não os da VM.
- Não corre contra a VM (`deti-tqs-04`) pelas razões acima.
- SLO3, SLO4 e SLO6 não são medidos aqui: medem-se no Prometheus (SLO3 e SLO4 por métricas do backend, SLO6 por uma sonda, SCRUM-360; ver `docs/observability.md`).
- O `short` (1 min a carga constante, sem rampa) não substitui o `full` (10 min com rampa até 50 e 100
  utilizadores) que o QA Manual pede para validar os SLOs; o `full` ainda não correu.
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
- Perfil `full`: só corre depois do merge no `main` (noturno às 03:17 UTC ou «Run workflow»); ainda não foi corrido.

## Próximos passos

- SLO3 e SLO4: o simulador (SCRUM-362) já está no `main`; falta medir o atraso da telemetria e o tempo até ao alerta de roubo (métricas no Prometheus).
- Prometheus: quando o SCRUM-360 entrar, o k6 pode enviar métricas com `-o experimental-prometheus-rw`
  e `K6_PROMETHEUS_RW_SERVER_URL=http://<host>:9090/api/v1/write` (Prometheus com
  `--web.enable-remote-write-receiver`); o dashboard «Alocar» mostra então o p95 do lado do servidor.
- Correr na VM com um stack descartável, para não escrever na base de dados de demonstração.
- Corrigir o QA Manual: `POST /uses/{id}/end` → `POST /uses/{id}/return`.
