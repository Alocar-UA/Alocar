# Design: teste de carga k6 face aos SLOs

- Data: 7 Dez 2026
- Jira: [SCRUM-358](https://ua-tqs-project.atlassian.net/browse/SCRUM-358), sprint I4 (fecha 8 Dez, 09:00 UTC)
- Depende de: PR #42 (SCRUM-361, login no backend). O branch parte de `SCRUM-361-login-backend`,
  porque com a BR12 todos os endpoints exigem JWT e `POST /uses` deixa de levar `residentId`.
- Relacionado: SCRUM-360 (observabilidade, Prometheus/Grafana, outra thread) e SCRUM-362 (simulador de frota, Pedro)
- Estado: proposta do Claude, a rever pelo benny
- Alterado durante a implementação (7 Dez): um residente por VU de todos os cenários, para dois VUs nunca partilharem residente

## 1. Intenção

O QA Manual v1 (§5.4) define seis SLOs, todos «proposta», e diz que cada um «é verificado por um teste
k6 com thresholds, que falha se o objetivo não for cumprido». Hoje não há nenhum teste k6 no repositório.
Queremos que os SLOs que dependem só da API passem a ser medidos de forma repetível, no CI e a pedido,
com um resumo que serve de prova para o checkpoint da I5 («resultados de testes não funcionais»).

## 2. O que fica medido e o que não fica

| SLO | Meta (QA Manual v1) | Nesta entrega |
| --- | --- | --- |
| SLO1 | p95 de `POST /uses` < 500 ms com 50 utilizadores; erros < 1 % | **Medido** pelo k6 (threshold) |
| SLO2 | p95 de `GET /hubs/{id}/scooters` < 300 ms com 100 utilizadores | **Medido** pelo k6 (threshold) |
| SLO3 | p95 do atraso da telemetria < 5 s com 200 trotinetes (40 leituras/s) | **Não medido**: precisa do simulador (SCRUM-362), que ainda não está no repositório, nem existe endpoint de telemetria |
| SLO4 | Alerta de roubo ≤ 15 s | **Não medido**: precisa do simulador e da deteção de roubo (BR9–BR10), por implementar |
| SLO5 | p95 de «terminar utilização e cobrar» < 1 s, com o pagamento em sandbox | **Medido** pelo k6, no endpoint real `POST /uses/{id}/return` (o QA Manual diz `/end`, que não existe) |
| SLO6 | ≥ 99 % de pedidos de health com sucesso por semana | **Não é k6**: sonda no Prometheus (SCRUM-360). O k6 só verifica no arranque que `GET /api/v1/hubs` responde 401 |

Correção a fazer no QA Manual (sugestão nossa): `POST /uses/{id}/end` → `POST /uses/{id}/return`.

## 3. Cenário

Um único script, `load-tests/peak.js`, reproduz o «pico das 8:30» do QA Manual: muitos residentes a
levantar e devolver trotinetes ao mesmo tempo, enquanto outros consultam o hub.

**Preparação (`setup()`), só pela API pública, sem tocar na base de dados:**

1. `GET /api/v1/hubs` sem token tem de dar 401 (senão o teste aborta). O actuator passou para a porta de gestão 8081 (SCRUM-360), que o compose não publica.
2. Login do franqueado de demonstração (`franqueado.valedaria@alocar.demo`, password em `DEMO_PASSWORD`).
3. Cria uma subfrota nova («Residência Carga k6 <run>»), com ceil(N/50) hubs de capacidade 50 e N trotinetes,
   onde N = soma dos VUs máximos de todos os cenários (2 no `smoke`, 150 no `short` e no `full`).
4. Cria N residentes pelo link de adesão da subfrota (US01), cada um com password aleatória que
   cumpre a política (15–64 caracteres), e faz login de cada um.

Os nomes e emails são fictícios (`carga-<run>-<n>@alocar.test`; o domínio `.test` é reservado pela
RFC 2606). Cada execução cria dados novos, por isso pode correr várias vezes na mesma base de dados.

**Cenários (correm em paralelo):**

- `utilizacoes` (SLO1 + SLO5): cada utilizador virtual (VU) é um residente com a sua trotinete, por `exec.vu.idInTest`
  (o teste aborta se houver mais VUs do que residentes). Cada residente devolve a trotinete ao seu próprio hub. Em
  ciclo: `POST /uses` (30 min) e logo `POST /uses/{id}/return` no mesmo hub, com uma pausa curta. Uma
  trotinete por residente evita conflitos de BR3/BR6, que mediriam a regra e não o desempenho.
- `consultas` (SLO2): 100 VUs fazem `GET /hubs/{id}/scooters` do primeiro hub, cada um com o token do seu
  próprio residente (um residente por VU, também aqui), em ciclo.

**Perfis** (variável `PROFILE`):

| Perfil | Uso | Forma |
| --- | --- | --- |
| `smoke` | validar o script | 1 VU por cenário, 15 s |
| `short` | CI em cada push e PR (QA Manual: «teste curto de 1 minuto») | 50 + 100 VUs constantes, 1 min |
| `full` | noturno e a pedido (QA Manual: «10 minutos, rampa até 50 e 100») | rampa 2 min, 6 min no pico, descida 2 min |

**Thresholds** (o k6 termina com código diferente de 0 se algum falhar; confirmado na documentação
oficial dos thresholds):

- `http_req_duration{endpoint:start_use}`: `p(95)<500` (SLO1)
- `http_req_failed{endpoint:start_use}`: `rate<0.01` (SLO1)
- `http_req_duration{endpoint:hub_scooters}`: `p(95)<300` (SLO2)
- `http_req_duration{endpoint:return_use}`: `p(95)<1000` (SLO5)
- `checks`: `rate>0.99` (respostas com o código esperado)

A tag `endpoint` é posta em cada pedido; os pedidos do `setup()` não a têm, por isso não contam.

## 4. Resultados

`handleSummary` escreve:

- `load-tests/results/summary.md`: tabela SLO · meta · medido (p95, taxa de erro) · OK/Falhou, mais o
  perfil, a data e o URL. No CI vai também para o resumo do job (`$GITHUB_STEP_SUMMARY`).
- `load-tests/results/summary.json`: o resumo completo do k6.

O CI guarda a pasta como artefacto do run. Os resultados de referência para o relatório ficam em
`docs/load-tests.md` (máquina, perfil e números de uma execução real).

Opcional (sugestão nossa, quando o SCRUM-360 entrar): `-o experimental-prometheus-rw` com
`K6_PROMETHEUS_RW_SERVER_URL=http://<host>:9090/api/v1/write` manda as métricas do k6 para o
Prometheus do compose, e o dashboard «Alocar» mostra o lado do servidor.

## 5. Onde corre

- **CI (`ci.yml`), job `load-test`**: depois de `backend` e `frontend`, levanta o stack com
  `docker compose up --build -d --wait db backend` (como o `smoke-test`, mas sem o frontend) e corre o perfil `short` com a imagem
  oficial `grafana/k6:2.4.0` (versão estável mais recente no Docker Hub a 7 Dez 2026). Falha o job se
  um SLO falhar. Não mudamos a proteção do `main`: tornar o job obrigatório é decisão do grupo.
- **Workflow `load-test.yml`**: `workflow_dispatch` (escolher perfil) e todas as noites (`schedule`,
  só corre no `main`) com o perfil `full`.
- **Local**: `docker compose up -d` + `load-tests/run.sh [perfil] [url]`.

**Limitação a dizer no relatório:** os runners do GitHub são máquinas partilhadas (4 vCPU no
`ubuntu-latest` público) com o k6, o backend e o PostgreSQL na mesma máquina, por isso os números são
indicativos, não os da VM. Correr contra a VM (`deti-tqs-04`) fica para depois, porque o teste escreve
dados (subfrota, 150 residentes, utilizações, pagamentos) na base de dados de demonstração; precisaria
de um stack descartável na VM ou de limpeza.

## 6. Testes do próprio teste (TDD)

O código que não usa módulos do k6 (`load-tests/lib/`) é testado com o test runner do Node
(`node --test`), escrito primeiro:

- `slos.js`: os thresholds gerados correspondem exatamente às metas do QA Manual.
- `profiles.js`: cada perfil dá os cenários e VUs da tabela; perfil desconhecido dá erro.
- `data.js`: passwords cumprem a política da BR12; emails únicos e no domínio `.test`.
- `report.js`: dado um resumo do k6 (fixture real de uma execução), produz a tabela com OK/Falhou certo.

A integração (o script contra a app real) verifica-se a correr o perfil `smoke` e o `short` localmente,
e um teste negativo manual: com uma meta impossível o k6 tem de sair com código ≠ 0.

## 7. Fora de âmbito

SLO3, SLO4 (simulador), SLO6 (Prometheus), soak de 2 h (T10), teste contra a VM, testes de stress
para lá dos SLOs.
