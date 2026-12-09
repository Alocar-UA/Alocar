# Ecrãs do residente — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. Every step is TDD: write the failing test, see it fail, implement, see it pass.

**Goal:** Dar ecrã às histórias do residente que só tinham API (US01, US03, US04, US06), cada uma num PR com Vitest e E2E.

**Spec:** `docs/superpowers/specs/2026-12-08-ecras-residente-design.md`.

**Tech Stack:** React 18 + react-router-dom 7 + TypeScript + Vitest/Testing Library (`frontend/`); Spring Boot 4 / Java 21 (`backend/`, só na Task 2); Playwright 1.65 (`e2e/`). Sem dependências novas.

**Branches (empilhados):** `SCRUM-359-e2e-playwright` (#47) → `SCRUM-89-ecra-criar-conta` → `SCRUM-91-ecra-levantar` → `SCRUM-92-ecra-devolver` → `SCRUM-94-ecra-historico`. Commits com a chave Jira no início (`SCRUM-89 …`).

## Global Constraints

- UI em português de Portugal; código, nomes e comentários em inglês, como no resto de `frontend/src`.
- Seguir os padrões existentes: estado `{ status: 'loading' | 'error' | 'loaded' }`, erros em `<p role="alert">`, pedidos através de `request()` de `api.ts` (Bearer automático; `{ anonymous: true }` para pedidos públicos).
- StrictMode corre os efeitos duas vezes: em efeitos que carregam dados usar a flag `ignore` (padrão react.dev, ver `FleetPage.tsx`).
- Euros: `Intl.NumberFormat('pt-PT', { style: 'currency', currency: 'EUR' }).format(cents / 100)`. Horas: `Intl.DateTimeFormat('pt-PT', { timeZone: 'Europe/Lisbon', … })`. Pôr estes helpers num `format.ts` com testes (Task 2 cria; tasks seguintes reutilizam).
- Nos testes não há passwords reais: usar `'uma-password-de-teste-longa'` (Vitest) e `newPassword()` (E2E).
- E2E: Page Objects em `e2e/pages/`, `story('SCRUM-n')` em cada teste, sem `waitForTimeout` nem seletores CSS, dados criados pela API com sufixo `unique()`; nunca mudar dados de demonstração.
- Antes de cada commit: em `frontend/` `npm run lint && npm run format:check && npm test && npm run build`; em `e2e/` `npm run lint && npm run format:check && npm run typecheck`. Task 2 também `mvn verify` em `backend/`.
- Atualizar `docs/traceability.md` (linha da história e, para BR12, o endpoint novo) e a linha «US01, US03, US04 e US06 ainda não têm ecrã» quando deixar de ser verdade.

## Helpers E2E partilhados (Task 1 cria, as outras reutilizam)

`e2e/support/api.ts` ganha:
- `generateJoinLink(api, subfleetId): Promise<string>` → `POST /api/v1/subfleets/{id}/join-link`, devolve `token`.
- `addScooter(api, hubId): Promise<{ id: number; code: string }>` → `POST /api/v1/hubs/{id}/scooters` (Task 2).
- `signUpResident(request, token, name, email, password)` → `POST /api/v1/residents` sem token (Task 2).
`e2e/support/resident.ts` (Task 2): `newResidentWithScooter(request)` — com o franqueado de demonstração cria subfrota `Residência E2E <id>`, hub `Hub E2E <id>` (sem horário: aberto sempre), uma trotinete, link de adesão, e um residente novo; devolve `{ email, password, subfleetName, hubName, scooterCode }`.

---

### Task 1: US01 criar conta pelo link (SCRUM-89, branch `SCRUM-89-ecra-criar-conta`)

**Files:** Create `frontend/src/JoinPage.tsx`, `frontend/src/JoinPage.test.tsx`, `e2e/pages/JoinPage.ts`, `e2e/tests/resident-signup.spec.ts`. Modify `frontend/src/api.ts` (`signUp`), `frontend/src/App.tsx` (rota pública `/aderir`), `frontend/src/App.test.tsx`, `e2e/support/api.ts`, `e2e/tests/a11y.spec.ts`, `docs/traceability.md`.

**Interfaces:**
- `api.ts`: `interface Resident { id: number; name: string; email: string; subfleetId: number; subfleetName: string }`; `signUp(joinToken, name, email, password): Promise<Resident>` → `POST /api/v1/residents`, anónimo.

- [ ] Testes `JoinPage.test.tsx`: sem token mostra «O link de adesão é inválido» e nenhum formulário; o token sai da barra de endereço (`replaceState` para `/aderir`); password curta mostra a mensagem de `passwordProblem` sem pedir nada; passwords diferentes «As passwords não coincidem»; sucesso envia `{ joinToken, name, email, password }` sem `Authorization` e mostra «Conta criada na residência Residencial Quinta das Acácias.» com link «Entrar» (`/entrar`); erro do servidor (ex.: 409 «Já existe uma conta com este email», 404 «Link de adesão inválido») aparece em `role="alert"` e o botão volta a ficar ativo.
- [ ] Implementar `JoinPage` (campos com `<label>`: «Nome», «Email», «Password», «Confirmar password»; botão «Criar conta»; título `<h2>Criar conta</h2>`). Rota `/aderir` fora de `RequireRole`, visível com ou sem sessão.
- [ ] E2E `resident-signup.spec.ts` (`story('SCRUM-89')`): franqueado de demonstração cria subfrota nova e gera link; abre `/aderir?token=…`; cria conta com email `residente.<id>@exemplo.pt`; clica «Entrar», entra com essa conta; vê `<email> · <subfleetName>` e o menu do residente. Segundo teste: token inexistente → alerta «Link de adesão inválido». Axe em `/aderir?token=x`.
- [ ] Traceability, lint/format/test/build, commit `SCRUM-89 Add the sign-up screen for the residence join link`.

### Task 2: US03 levantar (SCRUM-91, branch `SCRUM-91-ecra-levantar`, a partir da Task 1)

**Backend:** `GET /api/v1/hubs/{hubId}/tariff`, `@PreAuthorize("@scope.readHub(authentication, #hubId)")`, em `HubController` (ou `TariffController`), via `TariffService.forHub(Long hubId)` que lê hub → subfrota → franquia e devolve `franchise.tariff(networkTariff)`; hub inexistente ou sem franquia → `NotFoundException` (404). Resposta `HubTariffResponse(Long hubId, long ratePerMinuteCents, long finePerLateMinuteCents, long fineThresholdMinutes, int minDurationMinutes, int maxDurationMinutes)`. Documentado no OpenAPI como os outros.
- [ ] TDD: `TariffServiceTest` (hub com franquia com tarifa própria, hub de franquia sem tarifa usa a da rede, hub sem subfrota 404, hub inexistente 404); `TariffControllerIT` ou `HubControllerIT` (residente da subfrota 200 com valores, residente de outra subfrota 403, sem token 401, 404); linha nova no `AccessControlIT`. `mvn -q verify` em `backend/` (Docker para Testcontainers).

**Frontend:** Create `PickUpPage.tsx` + teste, `format.ts` + teste. Modify `api.ts` (`fetchHubScooters(hubId)`, `fetchHubTariff(hubId)`, `startUse(scooterId, durationMinutes)`, tipos `HubTariff`, `Use` = `UseResponse` do backend), `App.tsx` (rota `/levantar`, menu RESIDENT «Levantar»), `SessionContext.tsx` (`ROUTE_ROLES['/levantar'] = ['RESIDENT']`), `App.test.tsx`.
- [ ] Testes: lista hubs num `<select>` «Hub»; ao escolher, lista trotinetes livres (`AVAILABLE`) como opções de rádio «TR-001»; sem livres «Não há trotinetes livres neste hub.»; duração «Duração (minutos)» com min/max da tarifa e valor inicial = mínimo; preço «Total a pagar: 3,00 €» atualizado ao mudar a duração (60 × 5 c); texto da coima «Coima de 0,20 € por minuto a partir de 10 min de atraso»; «Pagar e levantar» envia `{ scooterId, durationMinutes }`; 201 → «Utilização iniciada: trotinete TR-001 até 14:30. Pagou 3,00 €.»; erro do servidor (ex. «O hub está fechado») em alerta; `format.ts` (cêntimos → «3,00 €», hora em Lisboa).
- [ ] E2E `pick-up.spec.ts` (`story('SCRUM-91')`) com `newResidentWithScooter`: entra como residente novo, abre «Levantar», escolhe o hub e a trotinete, 30 min, vê o total e paga; vê a confirmação; a trotinete deixa de estar livre. Axe em `/levantar`.
- [ ] Traceability (US03 + BR12 do endpoint novo), verificações, commit(s) `SCRUM-91 …`.

### Task 3: US04 devolver (SCRUM-92, branch `SCRUM-92-ecra-devolver`, a partir da Task 2)

Create `CurrentUsePage.tsx` + teste. Modify `api.ts` (`fetchUses(residentId)`, `returnScooter(useId, hubId)`), `App.tsx` (rota `/utilizacao`, menu «Utilização em curso»), `SessionContext.tsx`, `PickUpPage.tsx` (link «Ver utilização em curso» na confirmação).
- [ ] Testes: sem ativa «Não tem nenhuma utilização em curso.» + link «Levantar»; com ativa mostra trotinete, nome do hub, início, fim previsto, pago; «Devolver no Hub Bloco A» envia `{ hubId }` da utilização; resposta `lateMinutes 0, fineCents null|0` → «Trotinete devolvida. Sem coima.»; `lateMinutes 5, fine 0` → «Trotinete devolvida com 5 min de atraso. Sem coima (só a partir de 10 min).»; `lateMinutes 14, fineCents 280` → «Trotinete devolvida com 14 min de atraso. Coima: 2,80 €.»; erro do servidor em alerta. O `residentId` vem de `session.me.residentId`.
- [ ] E2E `return.spec.ts` (`story('SCRUM-92')`): levanta pela UI, vai a «Utilização em curso», devolve, vê «Sem coima», e a página passa a «Não tem nenhuma utilização em curso.». Axe em `/utilizacao`.
- [ ] Traceability, verificações, commit `SCRUM-92 …`.

### Task 4: US06 histórico (SCRUM-94, branch `SCRUM-94-ecra-historico`, a partir da Task 3)

Create `HistoryPage.tsx` + teste. Modify `api.ts` (`fetchPayments(residentId)`, tipo `Payment`), `App.tsx` (rota `/historico`, menu «Histórico»), `SessionContext.tsx`.
- [ ] Testes: duas tabelas com `aria-label` «Utilizações» e «Pagamentos»; linhas com início, trotinete, duração «60 min», pago, estado «Em curso» / «Devolvida» / «Devolvida, 14 min de atraso, coima 2,80 €»; pagamentos com data, «Utilização»/«Coima», trotinete, valor, «Pago»/«Recusado»; vazios «Ainda não fez nenhuma utilização.» e «Ainda não tem pagamentos.»; erro em alerta.
- [ ] E2E `history.spec.ts` (`story('SCRUM-94')`): residente novo vê os dois vazios; levanta e devolve; vê a utilização «Devolvida» e o pagamento «Utilização» «Pago». Axe em `/historico`.
- [ ] Traceability (remover a frase de ecrãs em falta), verificações, commit `SCRUM-94 …`.
