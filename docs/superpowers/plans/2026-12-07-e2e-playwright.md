# Testes E2E com Playwright (SCRUM-359) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Percorrer num browser real, contra a aplicação completa, os fluxos que já têm ecrã, e correr esses testes no CI com resultados no Xray.

**Architecture:** Projeto Node próprio em `e2e/` (fora do `frontend/`, para não misturar as dependências do Vitest com as do Playwright). Page Objects em `e2e/pages/`, ajudantes em `e2e/support/`, testes em `e2e/tests/`. Cada teste declara a história com `story('SCRUM-n')`, que dá a etiqueta `@SCRUM-n` e a anotação `requirements` lida pelo reporter da Xray. O CI levanta o `docker compose` e corre os testes contra `http://localhost`.

**Tech Stack:** `@playwright/test` 1.65.2, `@axe-core/playwright` 4.14.1, `@xray-app/playwright-junit-reporter` 0.16.0, TypeScript 5.9, ESLint 10 + typescript-eslint 8, Prettier 3 (mesmas versões que `frontend/package.json`). Node 22.

**Spec:** `docs/superpowers/specs/2026-12-07-e2e-playwright-design.md`.

**Branch:** `SCRUM-359-e2e-playwright`, criado a partir de `SCRUM-361-login-frontend` (PR #43). O PR aponta para `SCRUM-361-login-frontend`.

## Global Constraints

- Código, nomes e comentários em inglês; textos procurados na UI em português, copiados exatamente dos componentes em `frontend/src` (não inventar textos).
- Localizadores: `getByRole` / `getByLabel` / `getByText`, nunca seletores CSS nem `waitForTimeout`. Só asserções com espera automática (`await expect(locator)...`).
- Nada de passwords no código. Demonstração: `process.env.E2E_DEMO_PASSWORD` (falha com mensagem clara se faltar). Contas novas: `newPassword()` gera `e2e-password-<sufixo>` (≥ 15 caracteres).
- Dados únicos por teste: `unique()` devolve `${Date.now()}-${workerIndex}-${contador}`.
- Os testes não alteram dados de demonstração que outros testes leem (ex.: nunca mudar o horário dos hubs seed).
- Cada `test()` recebe `story('SCRUM-n')` (podem ser várias chaves: `story('SCRUM-97', 'SCRUM-90')`).
- `npm run lint`, `npm run format:check` e `npx tsc --noEmit` em `e2e/` têm de passar.
- Em local, o Chromium pré-instalado pode ser de outra versão: `playwright.config.ts` usa `process.env.PW_CHROMIUM_PATH` como `launchOptions.executablePath` quando definido.
- Contas de demonstração (docs/deployment.md): `franqueador@alocar.demo`, `franqueado.valedaria@alocar.demo` (franquia Vale da Ria), `gestor.acacias@alocar.demo` (Residencial Quinta das Acácias), `tiago.mendes.1@exemplo.pt` (residente, Quinta das Acácias).

## Como correr em local (cloud)

App já levantada: Postgres em container (porta 5432), backend `java -jar` com `DEMO_PASSWORD=ci-only-demo-password-e2e` (porta 8080), frontend `vite` (porta 5173, proxy `/api`).

```
cd e2e
E2E_BASE_URL=http://localhost:5173 E2E_DEMO_PASSWORD=ci-only-demo-password-e2e \
PW_CHROMIUM_PATH=/opt/pw-browsers/chromium-1243/chrome-linux64/chrome npx playwright test
```

## TDD nos testes E2E

Os ecrãs já existem. Para cada teste: escrever o teste → correr → se passar à primeira, mudar temporariamente uma expectativa (ex.: texto esperado) e confirmar o vermelho com a mensagem certa → repor → verde. Os Page Objects só ganham os métodos que um teste pede.

---

### Task 1: Esqueleto do projeto e login por papel

**Files:**
- Create: `e2e/package.json`, `e2e/package-lock.json`, `e2e/playwright.config.ts`, `e2e/tsconfig.json`, `e2e/eslint.config.js`, `e2e/.prettierrc.json`, `e2e/.gitignore`
- Create: `e2e/support/env.ts`, `e2e/support/unique.ts`, `e2e/support/story.ts`, `e2e/support/accounts.ts`
- Create: `e2e/pages/LoginPage.ts`, `e2e/pages/AppShell.ts`
- Create: `e2e/tests/login.spec.ts`

- [ ] `package.json`: `"private": true`, `"type": "module"`, scripts `test` (`playwright test`), `lint` (`eslint .`), `format` / `format:check` (`prettier --write/--check .`), `typecheck` (`tsc --noEmit`). devDependencies com versões exatas (sem `^`): as do Tech Stack + `eslint`, `@eslint/js`, `typescript-eslint`, `typescript`, `prettier`, `@types/node`, `globals` nas mesmas versões de `frontend/package.json`. `engines.node >=22.12.0`.
- [ ] `playwright.config.ts`: `testDir: './tests'`, `fullyParallel: true`, `forbidOnly: !!process.env.CI`, `retries: process.env.CI ? 1 : 0`, `workers: process.env.CI ? 2 : undefined`, `use: { baseURL: process.env.E2E_BASE_URL ?? 'http://localhost', trace: 'retain-on-failure', screenshot: 'only-on-failure', locale: 'pt-PT', timezoneId: 'Europe/Lisbon' }`, projeto único `chromium` (`devices['Desktop Chrome']`, com `launchOptions.executablePath` de `PW_CHROMIUM_PATH` se definido). Reporters: `['list']`, `['html', { open: 'never' }]`, `['@xray-app/playwright-junit-reporter', { outputFile: 'test-results/junit.xml', embedAnnotationsAsProperties: true }]`. Nota: o `outputDir` de omissão é `test-results/`, que o Playwright limpa no arranque; o reporter escreve no fim, por isso o ficheiro sobrevive. Confirmar a correr.
- [ ] `.gitignore`: `node_modules/`, `test-results/`, `playwright-report/`, `blob-report/`.
- [ ] `support/env.ts`: `demoPassword()` lê `E2E_DEMO_PASSWORD` e lança `Error('Set E2E_DEMO_PASSWORD to the DEMO_PASSWORD the backend was started with')` se vazio.
- [ ] `support/unique.ts`: `unique()` como nas restrições (usa `test.info().workerIndex`) e `newPassword()`.
- [ ] `support/story.ts`: `story(...keys: string[])` devolve `{ tag: keys.map(k => '@' + k), annotation: [{ type: 'requirements', description: keys.join(',') }] }`, para usar como `test('…', story('SCRUM-361'), async ({ page }) => …)`.
- [ ] `support/accounts.ts`: `DEMO = { franchisor, franchisee, manager, resident }` com email; tipo `Role`.
- [ ] `pages/LoginPage.ts`: `goto()` (`/entrar`), `signIn(email, password)` (preenche `Email`, `Password`, clica `Entrar`), `error` (`getByRole('alert')`), `activatedNotice` (texto `Conta ativada. Já pode entrar.`).
- [ ] `pages/AppShell.ts`: `menu` (`getByRole('navigation', { name: 'Páginas' })`), `menuLinks()` (nomes dos links), `signOut()` (botão `Sair`), `heading(name)` (`getByRole('heading', { level: 2, name })`).
- [ ] `tests/login.spec.ts` (todos `story('SCRUM-361')`), cenários da spec §4 linhas de `login.spec.ts`:
  1. Para cada papel (test por papel, gerado num ciclo): entra → URL e cabeçalho h2 esperados (residente `/` «Hubs»; gestor `/` «Hubs»; franqueado `/franqueado/frota` «Frota da franquia»; franqueador `/franqueador/franquias` «Franquias») → menu exatamente igual ao de `App.tsx` `MENU`.
  2. Password errada → alerta «Email ou password inválidos», continua em `/entrar`.
  3. Sem sessão abrir `/franqueado/frota` → `/entrar`; entrar como franqueado → volta a `/franqueado/frota`.
  4. Residente entra e abre `/franqueado/frota` → alerta «Sem permissão».
  5. Franqueado entra, clica `Sair` → `/entrar`; recarregar `/` volta a `/entrar`.
- [ ] Correr, ver verde; provar vermelho num deles; lint/format/typecheck; commit `SCRUM-359 Add the Playwright project and the sign-in end-to-end tests`.

### Task 2: Hubs do residente e horário do hub

**Files:**
- Create: `e2e/support/api.ts`, `e2e/pages/HubsPage.ts`, `e2e/pages/HubHoursPage.ts`, `e2e/tests/hubs.spec.ts`, `e2e/tests/hub-hours.spec.ts`

- [ ] `support/api.ts`: `apiAs(request: APIRequestContext, email, password)` faz `POST /api/v1/auth/login` (`{ email, password }` → `{ token }`) e devolve um objeto com `post(path, body)` / `get(path)` que mandam `Authorization: Bearer`, verificam `ok()` e devolvem o JSON. `registerHub(api, subfleetId, { name, block, capacity })` → `POST /api/v1/subfleets/{id}/hubs`. `subfleetIdByName(api, franchiseId, name)` → `GET /api/v1/franchises/{franchiseId}/subfleets`. O `franchiseId` do franqueado demo vem de `GET /api/v1/auth/me` (confirmar o caminho e os campos em `frontend/src/api.ts` `fetchMe`).
- [ ] `pages/HubsPage.ts`: `list` (`getByRole('list', { name: 'Hubs' })`), `hub(name)` (o `listitem` que contém o nome).
- [ ] `tests/hubs.spec.ts` `story('SCRUM-90')`: residente demo vê `Hub Bloco A` com «trotinetes livres» e um horário (texto de `describeSchedule`; ler `frontend/src/schedule.ts` para o formato) — não fixar números que outros testes podem mudar (ex.: o número de trotinetes): usar regex `/\d+ trotinetes? livres?/`.
- [ ] `pages/HubHoursPage.ts`: `chooseHub(name)` (select `Hub`), `setDays(days: string[])` (marca só esses dias no fieldset «Dias de funcionamento», labels de `DAYS` em `schedule.ts`), `setHours(open, close)` (desmarca «Aberto 24 horas» se marcado, preenche `Abre às` / `Fecha às`), `save()` (botão `Guardar horário`), `status`, `alert`.
- [ ] `tests/hub-hours.spec.ts` `story('SCRUM-97', 'SCRUM-90')`: beforeEach cria pela API um hub `Hub E2E <unique>` na subfrota «Residencial Quinta das Acácias» como franqueado. (1) Gestor demo entra, vai a «Horário do hub» pelo menu, escolhe esse hub, dias Segunda a Sexta, 08:00–20:00, guarda → status «Horário guardado: …»; depois residente demo, em `/`, vê esse hub com o novo horário (texto de `describeSchedule`). (2) `story('SCRUM-97')`: gestor desmarca «Aberto 24 horas» sem horas → alerta «Não foi possível guardar o horário: Indique a hora de abertura e a de fecho, ou marque «Aberto 24 horas».»… confirmar o texto exato no componente (o erro local é mostrado com o prefixo).
- [ ] TDD, lint/format/typecheck; commit `SCRUM-359 Cover the hub list and the opening hours end to end`.

### Task 3: Frota do franqueado

**Files:**
- Create: `e2e/pages/FleetPage.ts`, `e2e/tests/fleet.spec.ts`

- [ ] `pages/FleetPage.ts`: `goto()` pelo menu «Frota» ou `/franqueado/frota`; `chooseSubfleet(name)`; `registerHub(name, block, capacity)` (labels `Nome do hub`, `Bloco`, `Capacidade`, botão `Registar hub`); `hubSection(name)` (`getByRole('region', { name })`); `addScooter(hubName)` (botão `Adicionar trotinete` dentro da secção); `transfer(scooterCode, targetHubLabel)` (selects `Trotinete`, `Hub de destino`, botão `Transferir`); `status`, `transferHistory` (`getByRole('list', { name: 'Histórico de transferências' })`).
- [ ] `tests/fleet.spec.ts` `story('SCRUM-99')`: (1) franqueado demo regista `Hub E2E <unique>` na Quinta das Acácias → status `Hub registado: …` → secção do hub com «Sem trotinetes.» → `Adicionar trotinete` → status `Trotinete <code> adicionada ao <hub>` → lista da secção com `<code> (disponível)`. Ler o código da trotinete do texto do status. (2) regista dois hubs novos, adiciona trotinete ao primeiro, transfere para o segundo → status `<code> transferida para <hub2>` → histórico com `<hub1> → <hub2>` → a trotinete aparece na secção do segundo hub.
- [ ] TDD, lint/format/typecheck; commit `SCRUM-359 Cover the franchise fleet end to end`.

### Task 4: Registo de franquia, convite de gestor e ativação

**Files:**
- Create: `e2e/pages/FranchisesPage.ts`, `e2e/pages/ActivatePage.ts`, `e2e/tests/franchises.spec.ts`, `e2e/tests/manager.spec.ts`
- Modify: `e2e/pages/FleetPage.ts` (método `inviteManager(subfleetName, email)` e `activationLink` = valor do input `Link de ativação`), `e2e/support/api.ts` (`createSubfleet(api, franchiseId, name)` → `POST /api/v1/franchises/{id}/subfleets` `{ name }`)

- [ ] `pages/FranchisesPage.ts`: `list` (`getByRole('list', { name: 'Franquias' })`), `register(city, holderEmail)` (labels `Cidade`, `Email do titular`, botão `Registar`), `activationLink()` (valor do input `Link de ativação`).
- [ ] `pages/ActivatePage.ts`: `activate(password)` (labels `Password`, `Confirmar password`, botão `Ativar`). Atenção: `getByLabel('Password')` também apanha `Confirmar password` sem `exact: true`.
- [ ] `tests/franchises.spec.ts` `story('SCRUM-361')`: franqueador regista `Cidade E2E <unique>` com `titular.<unique>@exemplo.pt` → a cidade aparece na lista → status «Envie este link a …» → lê o link. Num **contexto novo** (`browser.newContext()`, outra pessoa, sem sessão): abre o link → URL fica `/ativar` (token tirado da barra) → ativa com `newPassword()` → `/entrar` com «Conta ativada. Já pode entrar.» → entra → `/franqueado/frota`, cabeçalho mostra o email e a cidade, «Esta subfrota ainda não tem hubs.» ou equivalente (ver `FleetPage.tsx` quando não há subfrotas). Fechar o contexto.
- [ ] `tests/manager.spec.ts` `story('SCRUM-361')`: pela API (franqueado demo) cria subfrota `Residência E2E <unique>`; franqueado entra na UI, convida `gestor.<unique>@exemplo.pt` para essa subfrota → link. Contexto novo: ativa, entra → `/` com menu «Hubs | Horário do hub» e o nome da subfrota no cabeçalho.
- [ ] TDD, lint/format/typecheck; commit `SCRUM-359 Cover franchise registration and manager invitation end to end`.

### Task 5: Acessibilidade (axe)

**Files:**
- Create: `e2e/tests/a11y.spec.ts`

- [ ] `story('SCRUM-359')`. Para `/entrar` (sem sessão), Hubs (residente), Horário do hub (gestor), Frota (franqueado), Franquias (franqueador): esperar o conteúdo carregado (cabeçalho h2 + lista/forma visível), correr `new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze()` e `expect(results.violations).toEqual([])`.
- [ ] Se houver violações reais, **não** as esconder com `disableRules`: corrigir o componente no frontend (mudança mínima, com teste Vitest se fizer sentido) ou, se a correção for grande, reportar ao controlador antes de seguir.
- [ ] commit `SCRUM-359 Check the main pages with axe`.

### Task 6: CI, Xray e documentação

**Files:**
- Modify: `.github/workflows/ci.yml`, `docs/traceability.md`, `AGENTS.md`, `CONTRIBUTING.md` (se fala dos tipos de teste)
- Create: `e2e/README.md`

- [ ] Job `e2e` (nome `e2e`), `runs-on: ubuntu-latest`, `needs: [backend, frontend]`, env `DB_PASSWORD: ci-only-password`, `JWT_SECRET` igual ao do `smoke-test`, `DEMO_PASSWORD: ci-only-demo-password-e2e`, `E2E_DEMO_PASSWORD: ci-only-demo-password-e2e`, `XRAY_CLIENT_ID: ${{ secrets.XRAY_CLIENT_ID }}`. Passos: checkout; setup-node 22 com cache npm de `e2e/package-lock.json`; `npm ci`, `npm run lint`, `npm run format:check`, `npm run typecheck` em `e2e`; `docker compose up --build -d --wait`; esperar 401 em `http://localhost/api/v1/hubs` (como o smoke-test); `npx playwright install --with-deps chromium`; `npx playwright test`; em falha `docker compose logs`; `upload-artifact` de `e2e/playwright-report/` e `e2e/test-results/` com `if: failure()`; import Xray igual ao do backend (`testPaths: e2e/test-results/junit.xml`, mesmas condições, `continue-on-error: true`); `docker compose down -v` com `if: always()`.
- [ ] Validar o YAML (`python -c 'import yaml…'` ou `actionlint` se houver).
- [ ] `e2e/README.md`: como correr em local (compose e alternativa sem imagens), estrutura, regra «cada história com ecrã traz o seu teste E2E com `story('SCRUM-n')`».
- [ ] `docs/traceability.md`: coluna/linhas E2E por história (US02, US09, US11, US16/SCRUM-361) e BR12.
- [ ] `AGENTS.md`: comandos do `e2e/` em «Stack and commands» e a regra na «definition of done».
- [ ] commit `SCRUM-359 Run the end-to-end tests in CI and report them to Xray`.

### Task 7: Verificação final

- [ ] Correr a suite toda duas vezes seguidas na mesma base (prova de isolamento) e uma com `--repeat-each=3 --workers=4` para apanhar instabilidade.
- [ ] Push, abrir o PR (base `SCRUM-361-login-frontend`), seguir o CI até verde (o job `e2e` corre no push mesmo sem PR para `main`).
