# Design: testes E2E com Playwright (SCRUM-359)

- Data: 7 Dez 2026
- Jira: [SCRUM-359](https://ua-tqs-project.atlassian.net/browse/SCRUM-359), sprint I4 (fecha 8 Dez, 9h UTC)
- Depende de: PR #42 (login e BR12 no backend) e PR #43 (login no frontend). Este trabalho fica num
  branch criado a partir do #43 e o PR aponta para `SCRUM-361-login-frontend`, para o GitHub o
  reapontar para `main` quando o #43 fizer merge.
- Estado: proposta, à espera de aprovação do benny

## 1. Intenção

Hoje cada camada é testada sozinha: unitários e integração no backend (Testcontainers), Vitest no
frontend com a API simulada, e um smoke test que só confirma que a API responde 401. Nenhum teste
abre um browser sobre a aplicação completa (frontend + backend + base de dados) e faz o que um
utilizador faz. O checkpoint da I4 pede testes E2E; a SCRUM-359 pede-os com Playwright.

Queremos que cada fluxo da aplicação que já tem ecrã seja percorrido num browser real, contra o
`docker compose` do repositório, no CI, e que uma falha bloqueie o pipeline.

## 2. Objetivos e não-objetivos

**Objetivos**

- Projeto Playwright em `e2e/` (TypeScript), com Page Objects e dados de teste próprios.
- Cobrir os fluxos que têm ecrã depois do #43 (secção 4).
- Job `e2e` no CI: levanta o `docker compose`, corre os testes, falha o pipeline se algum falhar,
  guarda o relatório HTML e os traces como artefactos quando há falhas.
- Cada teste referencia a história no Jira (`@SCRUM-n`) e os resultados entram no Xray, no Test Plan
  SCRUM-106, ligados à história.
- Verificação de acessibilidade com axe nas páginas principais (opcional na tarefa; incluído por ser
  barato).

**Não-objetivos**

- Ecrãs que ainda não existem: criar conta pelo link (US01), levantar (US03), devolver (US04) e
  histórico (US06). A tarefa lista-os, mas pela regra das vertical slices (benny, 7 Dez) cada ecrã
  vem no PR da sua história, **com o seu teste E2E**. Este PR deixa a estrutura pronta para isso
  (secção 8). Fica escrito no PR e no comentário da SCRUM-359.
- Testes de carga (k6) e de outros browsers: só Chromium, que chega para o checkpoint.

## 3. Ferramentas e versões (verificadas a 7 Dez 2026)

| O quê | Versão | Fonte |
| ----- | ------ | ----- |
| `@playwright/test` | 1.65.2 | `npm view @playwright/test version` (registo npm) |
| `@axe-core/playwright` | 4.14.1 | `npm view @axe-core/playwright version` |
| `@xray-app/playwright-junit-reporter` | 0.16.0 | `npm view`; README do pacote no npm |
| Node | 22 (igual ao job `frontend`) | `frontend/package.json` `engines` |

Práticas oficiais seguidas (Playwright docs):

- Etiquetas com `tag: '@SCRUM-99'` no segundo argumento de `test()`; têm de começar por `@`; filtram-se
  com `--grep @SCRUM-99` ([Annotations](https://playwright.dev/docs/test-annotations)).
- Relatório HTML com `open: 'never'` no CI ([Reporters](https://playwright.dev/docs/test-reporters)).
- `trace: 'retain-on-failure'`, guardado só quando o teste falha.
- Localizadores por papel e nome acessível (`getByRole`, `getByLabel`), que é o que o Playwright
  recomenda e o que os ecrãs já expõem (os testes Vitest usam os mesmos).

Xray (documentação do reporter oficial da Xray, `@xray-app/playwright-junit-reporter`): desde o
Playwright 1.34 o suporte Xray saiu do reporter JUnit de origem para este pacote. Com
`embedAnnotationsAsProperties: true`, cada anotação do teste vira uma `<property>` no JUnit; a anotação
`requirements` com a chave da história liga o Test do Xray à história. É o mesmo mecanismo que o
backend já usa com `@Requirement("SCRUM-n")` (xray-junit-extensions), por isso a importação no CI
usa a mesma action (`mikepenz/xray-action@v4`, formato `junit`).

## 4. Cenários

Todos começam em `/entrar` e entram pela UI. Contas de demonstração (docs/deployment.md) com a
password `DEMO_PASSWORD` do ambiente.

| Ficheiro | Cenário | História |
| -------- | ------- | -------- |
| `login.spec.ts` | Cada papel entra e chega à sua página inicial com o seu menu (residente: Hubs; gestor: Hubs, Horário do hub; franqueado: Hubs, Horário do hub, Frota; franqueador: Franquias) | SCRUM-361 |
| `login.spec.ts` | Password errada: fica em `/entrar` com «Email ou password inválidos» | SCRUM-361 |
| `login.spec.ts` | Sem sessão, abrir `/franqueado/frota` leva a `/entrar`; depois de entrar como franqueado volta à frota | SCRUM-361 |
| `login.spec.ts` | Residente abre `/franqueado/frota` à mão: «Sem permissão» | SCRUM-361 (BR12) |
| `login.spec.ts` | «Sair» apaga a sessão e volta a `/entrar` | SCRUM-361 |
| `hubs.spec.ts` | Residente vê os hubs da sua subfrota com as trotinetes livres e o horário | SCRUM-90 (US02) |
| `franchises.spec.ts` | Franqueador regista uma franquia (cidade única) → link de ativação → o titular abre o link noutro contexto, define a password, entra e chega à frota da nova franquia, ainda sem hubs | SCRUM-361 (US16 parcial) |
| `fleet.spec.ts` | Franqueado regista um hub, adiciona-lhe uma trotinete e vê-a «disponível» | SCRUM-99 (US11) |
| `fleet.spec.ts` | Franqueado transfere essa trotinete para outro hub e vê o histórico de transferências | SCRUM-99 (US11, BR1) |
| `manager.spec.ts` | Franqueado convida o gestor de uma subfrota nova → o gestor ativa a conta, entra e vê «Horário do hub» | SCRUM-361 |
| `hub-hours.spec.ts` | Gestor muda o horário de um hub (dias e horas) → «Horário guardado» → o residente da mesma subfrota vê o novo horário na lista de hubs | SCRUM-97 (US09) + SCRUM-90 |
| `hub-hours.spec.ts` | Gestor sem horas e sem «Aberto 24 horas»: mensagem de erro, nada é guardado | SCRUM-97 |
| `a11y.spec.ts` | `/entrar`, Hubs, Horário do hub, Frota e Franquias sem violações axe WCAG 2 A/AA | SCRUM-359 |

## 5. Dados de teste e isolamento

- A base de dados é a do `docker compose` (vazia + migrações + contas de demonstração). No CI é nova
  em cada run; em local `docker compose down -v` repõe-na.
- Os testes não dependem de ordem nem uns dos outros e podem correr duas vezes seguidas sobre a
  mesma base: tudo o que criam leva um sufixo único (`Date.now()` + índice do worker), por exemplo
  `Hub E2E 1733600000-0`, `cidade-e2e-…`, `gestor.e2e.…@exemplo.pt`.
- Os testes não mexem nos dados de demonstração que outros testes leem. O teste do horário cria o seu
  próprio hub na subfrota Quinta das Acácias (pela API, como franqueado) e muda o horário só desse hub.
- Preparação pela API em vez de pela UI quando a UI desse passo não é o que se testa (ex.: criar a
  subfrota nova para o convite de gestor; não há ecrã de US10). Fica num módulo `e2e/support/api.ts`
  que entra com `POST /api/v1/auth/login` e usa o token.
- Nenhuma password escrita no código: a dos testes vem de `E2E_DEMO_PASSWORD`; a das contas novas é
  gerada em cada teste (`e2e-${sufixo}-password-longa`, 15–64 caracteres).

## 6. Estrutura

```
e2e/
  package.json            @playwright/test, @axe-core/playwright, @xray-app/playwright-junit-reporter
  playwright.config.ts    baseURL = E2E_BASE_URL (omissão http://localhost), só chromium,
                          reporters: list + html + xray junit, trace retain-on-failure
  tsconfig.json, eslint.config.js, .prettierrc (iguais ao frontend)
  support/
    accounts.ts           contas de demonstração e password do ambiente
    api.ts                login e preparação de dados pela API
    unique.ts             sufixo único
    story.ts              helper `story('SCRUM-99')` → { tag, annotation requirements }
  pages/                  Page Objects: LoginPage, ActivatePage, AppShell (menu, Sair),
                          HubsPage, HubHoursPage, FleetPage, FranchisesPage
  tests/                  os ficheiros da secção 4
```

## 7. CI

Job `e2e` em `.github/workflows/ci.yml`, `needs: [backend, frontend]` (como o `smoke-test`):

1. `docker compose up --build -d --wait` com `DB_PASSWORD`, `JWT_SECRET` e `DEMO_PASSWORD` só de CI,
   escritos no workflow como o `smoke-test` já faz (não são segredos: a base é descartada).
2. Esperar que `/api/v1/hubs` responda 401 pelo proxy (o backend está pronto).
3. `npm ci`, `npx playwright install --with-deps chromium`, `npx playwright test`.
4. Se falhar: `docker compose logs` e upload de `e2e/playwright-report/` e `e2e/test-results/`
   (traces) como artefacto.
5. Importar `e2e/test-results/junit.xml` no Xray com as mesmas condições do backend (pull requests e
   `main`, não bloqueia o merge se a importação falhar). Fica uma Test Execution própria do E2E,
   ligada ao Test Plan SCRUM-106.
6. `docker compose down -v` sempre.

O lint e a formatação de `e2e/` correm no mesmo job, antes de levantar a stack.

## 8. Como os PRs seguintes acrescentam E2E

Cada história nova com ecrã (US01, US03, US04, US06) acrescenta um Page Object e um ficheiro em
`e2e/tests/` com `story('SCRUM-n')`, no mesmo PR. Fica escrito em `e2e/README.md` e no AGENTS.md
(definição de pronto).

## 9. Correr em local

```
cp .env.example .env    # com DEMO_PASSWORD definido
docker compose up --build -d --wait
cd e2e && npm ci && npx playwright install chromium
E2E_DEMO_PASSWORD=... npx playwright test
```

Alternativa sem imagens (o que o container da cloud usa, porque o `docker build` falha atrás do
proxy): backend em `java -jar`, Postgres em container, frontend com `npm run dev` e
`E2E_BASE_URL=http://localhost:5173`.

## 10. Riscos

- O `docker compose up --build` no CI demora (build das duas imagens). Aceitável: o `smoke-test` já o
  faz; se ficar lento demais, juntar `smoke-test` e `e2e` num só job é a evolução natural.
- Testes frágeis por tempo: usar só as asserções com espera automática do Playwright
  (`expect(locator).toBeVisible()` / `toHaveText`), nunca `waitForTimeout`.
- Duas Test Executions por run no Xray (backend e E2E). Aceite: o benny decidiu a 6 Dez manter a
  importação como está.

## 11. TDD nos testes E2E

Os ecrãs já existem, por isso um teste novo pode passar à primeira. Para cada cenário: escrever o
teste, corrê-lo, e se passar à primeira, provar que consegue falhar mudando temporariamente a
expectativa (ex.: outro texto esperado) e ver o vermelho com a mensagem certa, antes de o deixar
verde. Os Page Objects nascem do teste (só se cria o método que o teste pede).
