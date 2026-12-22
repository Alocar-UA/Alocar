# Testes end-to-end (Playwright)

Testes no browser sobre a aplicação completa (frontend + backend + PostgreSQL), SCRUM-359.
Desenho: `docs/superpowers/specs/2026-12-07-e2e-playwright-design.md`.

## Estrutura

- `tests/` — um ficheiro por fluxo (`login`, `hubs`, `hub-hours`, `fleet`, `franchises`, `manager`,
  `subfleet`, `resident-signup`, `pick-up`, `return`, `report-fault`, `history`, `live-map`, `a11y`).
- `pages/` — Page Objects: só sabem encontrar e usar os elementos de um ecrã, pelos papéis e nomes
  acessíveis (`getByRole`, `getByLabel`), com os textos copiados de `frontend/src`.
- `support/` — contas de demonstração (`accounts.ts`), password do ambiente (`env.ts`), sufixos
  únicos (`unique.ts`), preparação de dados pela API (`api.ts`), um residente novo com hub e
  trotinete próprios (`resident.ts`), ativação de conta noutro browser
  (`activation.ts`), leituras de telemetria publicadas no broker MQTT da stack (`telemetry.ts`;
  `E2E_MQTT_URL`, por omissão `mqtt://localhost:1883`) e a ligação à história no Jira (`story.ts`).

## Regras

- Cada `test()` recebe `story('SCRUM-n')` quando comprova uma Story: dá a etiqueta `@SCRUM-n`
  (filtrar com `npx playwright test --grep @SCRUM-99`) e a anotação `requirements`, que o reporter da
  Xray põe no `test-results/junit.xml` para o Xray ligar o teste à Story. Um teste sem Story que
  comprove (ex.: login, axe) recebe `task('SCRUM-n')`: só a etiqueta. O Xray só aceita requisitos
  (Stories) na anotação e recusa a importação inteira se lá estiver uma Task. Para as duas coisas:
  `links({ stories: [...], tasks: [...] })`.
- Os testes são independentes e podem correr várias vezes na mesma base: tudo o que criam tem um
  sufixo de `unique()`, e nunca mudam dados de demonstração que outros testes leem.
- Sem `waitForTimeout` nem seletores CSS; só asserções com espera automática (`await expect(...)`).
- Antes de publicar leituras no broker, `untilTheBackendReadsTelemetry()` (`telemetry.ts`) espera que
  o backend esteja a ler o broker: a TR-001 do simulador aparece no mapa com uma leitura recente. Se a
  primeira ligação do backend ao broker falhar, só volta a tentar 30 s depois, e uma leitura publicada
  nesse intervalo perdia-se. É uma espera por uma condição (`expect.poll`), não um tempo fixo.
- O simulador dá sinal por todas as trotinetes da aplicação, também as que um teste cria, e faz a viagem das
  que são levantadas. Um teste que publica as suas leituras fica primeiro com a trotinete
  (`takeOver()`, `telemetry.ts`); para só terminar uma utilização, `rideAndLockAtItsHub()`.
- Sem passwords no código: a das contas de demonstração vem de `E2E_DEMO_PASSWORD`.
- Cada história nova com ecrã (US01, US03, US04, US06, …) traz o seu teste E2E no mesmo PR.

## Correr

Com o `docker compose` (como no CI):

```
cp .env.example .env            # definir DB_PASSWORD, JWT_SECRET, GRAFANA_ADMIN_PASSWORD e DEMO_PASSWORD
docker compose up --build -d --wait
cd e2e
npm ci
npx playwright install chromium
E2E_DEMO_PASSWORD=<o DEMO_PASSWORD do .env> npx playwright test
docker compose down -v          # repõe a base
```

Sem imagens (backend com `java -jar`, Postgres num container, frontend com `npm run dev`):
`E2E_BASE_URL=http://localhost:5173`. Se o Chromium instalado for de outra versão do Playwright,
`PW_CHROMIUM_PATH=/caminho/para/chrome` usa esse executável.

Relatório: `npx playwright show-report`. Trace de um teste que falhou:
`npx playwright show-trace test-results/<teste>/trace.zip`.

## CI e staging

Os testes correm **na VM**, contra o ambiente de staging, depois de cada merge no `main` com o CI verde
(`.github/workflows/staging.yml`, job «e2e on staging», runner self-hosted da VM), e não nos runners do
GitHub. Só correm quando mudou alguma coisa em `backend/`, `frontend/`, `simulator/`, `e2e/` ou nos
ficheiros do compose desde a última execução que passou (`scripts/staging-plan.sh`). Correm dentro da
imagem `mcr.microsoft.com/playwright:v1.65.2-noble` (a mesma versão do `@playwright/test`), por isso a VM
não precisa de Node.js nem de browsers. Um teste que falhe (ou que só passe à segunda tentativa, «flaky»)
falha o job; o relatório HTML e os traces ficam no artefacto `playwright-report`; o `junit.xml` é
importado no Xray (Test Plan da variável `XRAY_TEST_PLAN_KEY`, SCRUM-106).

No CI de um PR que mude `e2e/` corre só o job `e2e-code`: lint, formatação e tipos de `e2e/`.
