# Ecrãs do residente (US01, US03, US04, US06) — desenho

Data: 8 Dez 2026 · Pedido por: benny · Histórias: SCRUM-89, SCRUM-91, SCRUM-92, SCRUM-94

## 1. Problema

As quatro histórias do residente foram feitas na I3 só com backend (API, BDD/TDD) e estão Done no
Jira sem ecrã. Não são vertical slices completos: um residente não consegue criar conta, levantar,
devolver nem ver o histórico pela aplicação. Este desenho acrescenta os ecrãs, um PR por história,
cada um com testes Vitest e o seu teste E2E Playwright (regra do `AGENTS.md`).

## 2. Âmbito

| PR | Branch | Ecrã | Rota | Backend novo |
| -- | ------ | ---- | ---- | ------------ |
| US01 | `SCRUM-89-ecra-criar-conta` | Criar conta pelo link de adesão | `/aderir?token=…` (pública) | — |
| US03 | `SCRUM-91-ecra-levantar` | Levantar trotinete | `/levantar` | `GET /api/v1/hubs/{hubId}/tariff` |
| US04 | `SCRUM-92-ecra-devolver` | Utilização em curso e devolução | `/utilizacao` | — |
| US06 | `SCRUM-94-ecra-historico` | Histórico de utilizações e pagamentos | `/historico` | — |

Os PRs ficam empilhados por esta ordem sobre o #47 (E2E), porque mexem nos mesmos ficheiros
(`App.tsx`, `api.ts`, `SessionContext.tsx`): #47 → US01 → US03 → US04 → US06.

Fora do âmbito: o ecrã do gestor que mostra e partilha o link de adesão (US08) e o da tarifa (US14),
que são de outras histórias; o aviso de hub que fecha antes do fim (US05, SCRUM-93); a devolução
confirmada pela telemetria (BR7 com o simulador, SCRUM-362).

## 3. Ecrãs

Textos em português de Portugal. Valores em euros com `Intl.NumberFormat('pt-PT', { style: 'currency', currency: 'EUR' })`
(ex.: «3,00 €»); datas e horas com `Intl.DateTimeFormat('pt-PT', …)` no fuso `Europe/Lisbon`.

### 3.1 US01 — Criar conta (`/aderir?token=…`)

- Página pública, como `/ativar`. Lê `token` da query e tira-o da barra de endereço com
  `history.replaceState` (mesmo padrão da ativação).
- Sem `token`: «O link de adesão é inválido» e sem formulário.
- Formulário: Nome, Email, Password, Confirmar password, botão «Criar conta». Validação da password
  no browser com `passwordProblem` (as mesmas regras do servidor); a lista de passwords comuns só no
  servidor, e a mensagem dele aparece tal como vem.
- `POST /api/v1/residents { joinToken, name, email, password }` sem Bearer (pedido anónimo).
- 201 → «Conta criada na residência <subfleetName>.» e link «Entrar» para `/entrar`.
- Erros: mostra o `detail` do servidor (link inválido 404, link desativado, email já usado BR2).
- Um utilizador com sessão que abre o link vê a página na mesma (não é redirecionado).

### 3.2 US03 — Levantar (`/levantar`, só RESIDENT)

- Escolher o hub (`GET /api/v1/hubs`, já filtrado à subfrota do residente). Mostra o horário do hub
  com `describeSchedule`.
- Trotinetes livres do hub escolhido: `GET /api/v1/hubs/{hubId}/scooters`, só `AVAILABLE`.
  Sem livres: «Não há trotinetes livres neste hub.»
- Duração em minutos (`<input type="number">` com `min`/`max` da tarifa), por omissão o mínimo.
- Preço mostrado antes de pagar: duração × tarifa por minuto (BR4), da nova
  `GET /api/v1/hubs/{hubId}/tariff`. A coima por minuto de atraso e o limiar (10 min) também
  aparecem, para o residente saber antes de levantar.
- Botão «Pagar e levantar» → `POST /api/v1/uses { scooterId, durationMinutes }` (o residente vem do
  token). 201 → «Utilização iniciada: trotinete TR-001 até 14:30. Pagou 3,00 €.»
- Erros do servidor (BR2–BR6, pagamento recusado) mostrados tal como vêm, em `role="alert"`.

Backend novo: `GET /api/v1/hubs/{hubId}/tariff` com `@PreAuthorize("@scope.readHub(authentication, #hubId)")`
(residente da subfrota, gestor do hub, franqueado da franquia, franqueador). Resposta
`HubTariffResponse(hubId, ratePerMinuteCents, finePerLateMinuteCents, fineThresholdMinutes, minDurationMinutes, maxDurationMinutes)`.
Hub sem franquia ou inexistente → 404. Hoje o residente não consegue ler a tarifa
(`/franchises/{id}/tariff` é só do franqueado e do franqueador, e o `/me` do residente não traz a
franquia); ler pela via do hub reaproveita o âmbito que o residente já tem.

### 3.3 US04 — Utilização em curso (`/utilizacao`, só RESIDENT)

- `GET /api/v1/residents/{residentId}/uses` (residentId do `/me`) e fica com a ativa.
  Sem ativa: «Não tem nenhuma utilização em curso.» com link para «Levantar».
- Mostra trotinete, hub (nome a partir de `GET /api/v1/hubs`), início, fim previsto e valor pago.
- Botão «Devolver no <nome do hub>» → `POST /api/v1/uses/{id}/return { hubId }` com o hub do
  levantamento (BR7; até haver telemetria é o residente que declara o hub).
- Resultado: sem atraso «Trotinete devolvida. Sem coima.»; atraso < 10 min «Trotinete devolvida com
  N min de atraso. Sem coima (só a partir de 10 min).»; com coima «Trotinete devolvida com N min de
  atraso. Coima: X €.»
- Depois de levantar (US03) aparece o link «Ver utilização em curso».

### 3.4 US06 — Histórico (`/historico`, só RESIDENT)

- `GET /api/v1/residents/{id}/uses` e `GET /api/v1/residents/{id}/payments` em paralelo.
- Tabela «Utilizações»: início, trotinete, duração, pago, estado («Em curso» / «Devolvida» com
  atraso e coima quando há).
- Tabela «Pagamentos»: data, tipo («Utilização» / «Coima»), trotinete, valor, estado
  («Pago» / «Recusado»).
- Vazio: «Ainda não fez nenhuma utilização.» e «Ainda não tem pagamentos.»

### 3.5 Menu do residente

Hubs (`/`) · Levantar (US03) · Utilização em curso (US04) · Histórico (US06). Cada PR acrescenta a
sua entrada ao `MENU.RESIDENT` e a sua rota a `ROUTE_ROLES`.

## 4. Testes

- Vitest + Testing Library por ecrã, com `fetch` simulado: caminho feliz, erros do servidor, vazios,
  formatação de valores, e o pedido enviado (corpo e Bearer). O caso da coima (US04) só se testa aqui:
  o E2E não consegue atrasar o relógio do servidor.
- Backend (US03): teste unitário do serviço, `*IT` do endpoint (residente da subfrota 200, de outra
  subfrota 403, sem token 401, hub inexistente 404) e a linha nova na matriz do `AccessControlIT`.
- E2E (Playwright, `e2e/tests/`): cada teste prepara os seus dados pela API com o franqueado de
  demonstração (subfrota nova, hub novo sem horário, isto é aberto sempre, uma trotinete, link de
  adesão), por isso não depende da hora a que corre nem mexe nos dados de demonstração.
  - US01 `resident-signup.spec.ts`: abre `/aderir?token=…`, cria conta, vê «Conta criada na residência
    <nome>», entra e vê o menu do residente (o cabeçalho do residente mostra o nome dele, não a residência).
  - US03 `pick-up.spec.ts`: residente novo levanta a trotinete e vê o preço e a confirmação.
  - US04 `return.spec.ts`: levanta e devolve; vê «Sem coima».
  - US06 `history.spec.ts`: depois de levantar e devolver vê a utilização e o pagamento.
  - Axe nas páginas novas (`a11y.spec.ts`).
- `docs/traceability.md`: cada história passa de «Feito (API)» para feito com ecrã e E2E.

## 5. Riscos

- Fuso horário: o servidor decide o horário dos hubs; o browser mostra horas em `Europe/Lisbon`.
- O E2E deixa subfrotas e residentes novos na base de cada corrida (já é assim nos outros testes).
