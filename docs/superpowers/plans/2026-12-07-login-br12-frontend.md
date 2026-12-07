# Login e BR12 — Frontend Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pôr a web app a funcionar sobre o backend do PR #41: entrar, ativar conta, enviar o token, tratar 401/403, menus por papel, e os ecrãs dos dois endpoints novos (registar franquia, convidar gestor).

**Architecture:** `session.ts` guarda `{ token, expiresAt, me }` em `sessionStorage`. `api.ts` junta o cabeçalho `Authorization: Bearer` a cada pedido e, em 401, apaga a sessão e avisa um handler registado. `SessionProvider` (React context) expõe a sessão, e `RequireRole` protege cada rota. As páginas existentes passam a ler o âmbito da sessão em vez de escolher uma franquia.

**Tech Stack:** React 18.3, react-router-dom 7, TypeScript 5.9, Vitest 5 + Testing Library, Vite 8. Não se acrescentam dependências.

**Spec:** `docs/superpowers/specs/2026-12-07-login-br12-design.md` §6.3 (frontend) e §6.4 (testes de frontend). O backend está no branch `claude/project-thread-l6up0m` (PR #41).

**Branch:** `claude/project-thread-l6up0m-frontend`, criado a partir de f2dd338 (cabeça do #41). O PR aponta para `main` e só faz merge depois do #41.

## Âmbito (vertical slices, decisão do benny a 7 Dez)

- Entra: Entrar, Ativar, cabeçalho Bearer, 401/403, menus por papel e Sair, as páginas existentes adaptadas (Hubs US02, Horário US09, Frota US11), Registar franquia (US16 parcial) e Convidar gestor.
- Fica fora, cada um no PR da sua história: registo do residente (US01), levantar (US03), devolver (US04), histórico (US06), **tarifa (US14)** e **link de adesão (US08)**. A §6.3 lista estes dois últimos nos menus, mas nunca houve ecrã para eles; não são páginas partidas pelo #41. Ruling registado no PR.

## Global Constraints

- Textos da UI em português de Portugal. Código, nomes e comentários em inglês, como no resto de `frontend/src`.
- Token em `sessionStorage`, chave `alocar.session`; nunca em `localStorage` (spec §6.3, OWASP).
- `Authorization: Bearer <token>` em todos os pedidos a `/api/` exceto login e ativação.
- 401 num pedido autenticado → apagar a sessão e ir para `/entrar`. 403 → mensagem `Sem permissão`.
- Password: 15 a 64 caracteres (code points, `[...password].length`), no máximo 72 bytes UTF-8 (`new TextEncoder().encode(p).length`). A lista de passwords comuns só é verificada no servidor; a mensagem do servidor é mostrada tal como vem.
- Link de ativação mostrado: `${window.location.origin}/ativar?token=<activationToken>`.
- Rotas: `/entrar`, `/ativar`, `/` (Hubs), `/gestor/horario`, `/franqueado/frota`, `/franqueador/franquias`.
- Página inicial por papel: RESIDENT e MANAGER → `/`; FRANCHISEE → `/franqueado/frota`; FRANCHISOR → `/franqueador/franquias`.
- Menus: RESIDENT: Hubs. MANAGER: Hubs, Horário do hub. FRANCHISEE: Hubs, Horário do hub, Frota. FRANCHISOR: Franquias.
- `npm run lint`, `npm run format:check`, `npm test` e `npm run build` têm de passar (job `frontend` do CI).
- Nada de segredos ou passwords no código ou nos testes. Nos testes usa-se `'uma-password-de-teste-longa'` e tokens falsos como `'token-123'`.

## Review Focus

1. Sessão expirada (o `expiresAt` já passou) ao reabrir a página: tratar como sem sessão e ir para `/entrar`, sem pedidos com um token morto. Teste na Task 1.
2. Login errado devolve 401: mostrar «Email ou password inválidos» sem cair no handler de 401 global. Teste na Task 1 (`login` não chama o handler) e na Task 2.
3. Abrir `/ativar` sem `token` na query: mostrar «O link de ativação é inválido ou expirou» e não mostrar o formulário. Teste na Task 3.
4. Password com acentos ou emoji: contar code points para os 15–64 e bytes para os 72. Ex.: 18 emoji `'😀'` são 18 caracteres mas 72 bytes (aceite); 19 emoji são 76 bytes (recusada). Teste na Task 3.
5. Papel errado num URL escrito à mão (ex.: residente em `/franqueado/frota`): mostrar «Sem permissão» sem pedir nada à API. Teste na Task 2.

---

### Task 1: Sessão e cliente da API autenticado

**Files:**
- Create: `frontend/src/session.ts`, `frontend/src/session.test.ts`, `frontend/src/api.test.ts`
- Modify: `frontend/src/api.ts`

**Interfaces:**
- Produces (`session.ts`):
  - `type Role = 'RESIDENT' | 'MANAGER' | 'FRANCHISEE' | 'FRANCHISOR'`
  - `interface Me { accountId: number; email: string; role: Role; residentId: number | null; subfleetId: number | null; franchiseId: number | null; scopeName: string }`
  - `interface Session { token: string; expiresAt: string; me: Me }`
  - `loadSession(): Session | null`: lê `sessionStorage['alocar.session']`; devolve `null` (e apaga a chave) se faltar, se o JSON for inválido ou se `Date.parse(expiresAt) <= Date.now()`.
  - `saveSession(session: Session): void`, `clearSession(): void`
- Produces (`api.ts`):
  - `setUnauthorizedHandler(handler: (() => void) | null): void`
  - `login(email: string, password: string): Promise<{ token: string; expiresAt: string }>`: POST `/api/v1/auth/login`, sem Bearer; um 401 lança `Error(detail)` e não chama o handler.
  - `fetchMe(token: string): Promise<Me>`: GET `/api/v1/me` com o token dado (ainda não está guardado).
  - `activateAccount(token: string, password: string): Promise<void>`: POST `/api/v1/activations` com `{ token, password }`, sem Bearer; o 204 não tem corpo.
  - `registerFranchise(city: string, holderEmail: string): Promise<RegisteredFranchise>` com `interface RegisteredFranchise { franchiseId: number; city: string; holderEmail: string; activationToken: string; activationExpiresAt: string }`
  - `inviteManager(subfleetId: number, email: string): Promise<Invitation>` com `interface Invitation { accountId: number; email: string; role: Role; activationToken: string; activationExpiresAt: string }`
  - `request()` passa a: juntar `Authorization: Bearer ${loadSession().token}` quando há sessão; em 401 → `clearSession()`, chamar o handler e lançar `Error('Sessão terminada')`; em 403 → lançar `Error('Sem permissão')`; aceitar resposta 204 sem fazer `json()`.

- [ ] **Step 1: Testes que falham** em `session.test.ts`:
  - `saves and loads a session`
  - `returns null and forgets an expired session` (expiresAt 1 s no passado → `null` e a chave desaparece)
  - `returns null for a corrupt entry` (`sessionStorage.setItem('alocar.session', '{')`)
  - `clearSession removes it`

  E em `api.test.ts` (fetch com `vi.stubGlobal`):
  - `sends the bearer token of the session`: espera o cabeçalho `Authorization: 'Bearer token-123'` em `fetchHubs()`
  - `sends no Authorization header without a session`
  - `on 401 clears the session and calls the unauthorized handler`
  - `on 403 rejects with "Sem permissão"`
  - `login rejects with the server detail on 401 and does not call the handler` (detail `'Email ou password inválidos'`)
  - `activateAccount resolves on 204 and sends no Authorization header`
  - `inviteManager posts the email to /api/v1/subfleets/7/manager`

- [ ] **Step 2:** `cd frontend && npx vitest run src/session.test.ts src/api.test.ts` → FAIL (módulos e funções em falta).
- [ ] **Step 3:** Implementar `session.ts` e as alterações em `api.ts`. Pedidos sem token (login, ativação) passam uma opção interna `{ anonymous: true }` a `request()`. Nestes, um 401 ou 410 lança o `detail` do servidor.
- [ ] **Step 4:** O mesmo comando → PASS. Depois `npm test` → os testes existentes continuam a passar.
- [ ] **Step 5:** Commit `SCRUM-361 Send the session token with every API request`.

### Task 2: Entrar, rotas protegidas, menus por papel e Sair

**Files:**
- Create: `frontend/src/SessionContext.tsx`, `frontend/src/LoginPage.tsx`, `frontend/src/LoginPage.test.tsx`
- Modify: `frontend/src/App.tsx`, `frontend/src/App.test.tsx`, `frontend/src/main.tsx`

**Interfaces:**
- Consumes: Task 1 (`loadSession`, `saveSession`, `clearSession`, `setUnauthorizedHandler`, `login`, `fetchMe`, `Role`, `Session`).
- Produces:
  - `SessionProvider({ children })` e `useSession(): { session: Session | null; signIn(session: Session): void; signOut(): void }`. O provider regista `setUnauthorizedHandler(() => setSession(null))` num efeito e anula-o na limpeza.
  - `homeFor(role: Role): string`, com os valores das Global Constraints.
  - `RequireRole({ roles: Role[], children })`: sem sessão → `<Navigate to="/entrar" replace state={{ from: location.pathname }} />`; papel fora de `roles` → `<p role="alert">Sem permissão</p>`.
  - `App` passa a ser envolvida por `SessionProvider` dentro de `App.tsx` (o `main.tsx` mantém o `BrowserRouter`).
- `LoginPage`: título «Entrar», campos com label «Email» e «Password» (`type="password"`), botão «Entrar». Em sucesso chama `login`, depois `fetchMe`, depois `signIn`, e navega para `state.from` ou `homeFor(role)`. Em erro mostra `<p role="alert">{detail}</p>`. Se vier `state.activated`, mostra «Conta ativada. Já pode entrar.»
- Cabeçalho da `App` com sessão: `{me.email} · {me.scopeName}`, os links do papel e o botão «Sair» (chama `signOut` e vai para `/entrar`). Sem sessão não há menu.
- `/` usa os papéis todos menos FRANCHISOR. `/gestor/horario` usa MANAGER e FRANCHISEE. `/franqueado/frota` usa FRANCHISEE. `/franqueador/franquias` usa FRANCHISOR e mostra por agora um marcador «Franquias», que a Task 5 substitui.

- [ ] **Step 1: Testes que falham.**
  - `LoginPage.test.tsx`:
    - `signs in and goes to the franchisee home`: espera POST login, GET `/api/v1/me` com `Bearer token-123`, e o título «Frota da franquia».
    - `shows the server message on wrong credentials`
    - `returns to the page that asked for login`: o `from` é `/gestor/horario` e o papel é MANAGER.
  - `App.test.tsx`, reescrito (cada teste semeia `sessionStorage` com uma sessão do papel):
    - `sends a visitor without a session to Entrar`
    - `shows the resident only the hubs` (os links «Horário do hub», «Frota» e «Franquias» não existem)
    - `shows the manager hubs and hub hours`
    - `shows the franchisee hubs, hub hours and fleet`
    - `shows the franchisor only the franchises`
    - `says Sem permissão when the role does not fit the page, without calling the API`: um residente em `/franqueado/frota`, com `fetch` não chamado.
    - `Sair clears the session and shows Entrar`
    - `a 401 from the API sends the user to Entrar`: o fetch devolve 401 na lista de hubs.
    - `shows the account email and scope`: o texto é `gestor.acacias@alocar.demo · Residência das Acácias`.
- [ ] **Step 2:** `npx vitest run src/App.test.tsx src/LoginPage.test.tsx` → FAIL.
- [ ] **Step 3:** Implementar `SessionContext.tsx`, `LoginPage.tsx` e as alterações em `App.tsx`.
- [ ] **Step 4:** O mesmo comando → PASS; `npm test` → PASS. Os testes de `FleetPage` podem falhar até à Task 4 só se a assinatura mudar; nesta task não muda.
- [ ] **Step 5:** Commit `SCRUM-361 Add the Entrar page, role menus and protected routes`.

### Task 3: Ativar conta

**Files:**
- Create: `frontend/src/ActivatePage.tsx`, `frontend/src/ActivatePage.test.tsx`, `frontend/src/password.ts`, `frontend/src/password.test.ts`
- Modify: `frontend/src/App.tsx` (rota pública `/ativar`), `frontend/src/App.test.tsx`

**Interfaces:**
- Consumes: `activateAccount` (Task 1).
- Produces: `passwordProblem(password: string): string | null` em `password.ts`, com estas mensagens exatas:
  - menos de 15 code points → `A password tem de ter pelo menos 15 caracteres`
  - mais de 64 → `A password não pode ter mais de 64 caracteres`
  - mais de 72 bytes → `A password não pode ter mais de 72 bytes`
  - caso contrário → `null`
- `ActivatePage`:
  - Título «Ativar conta», campos «Password» e «Confirmar password», botão «Ativar».
  - Se as duas passwords forem diferentes → `As passwords não coincidem`. Os erros locais aparecem em `role="alert"` e nesse caso não se faz pedido.
  - Em sucesso → `navigate('/entrar', { state: { activated: true } })`. O erro do servidor (400 da política, 410) aparece tal como vem.
  - Sem `token` na query → `<p role="alert">O link de ativação é inválido ou expirou</p>`, sem formulário.
- As três mensagens são as mesmas do backend (`application/PasswordPolicy.java`), para o utilizador ver o mesmo texto venha o erro do browser ou do servidor.

- [ ] **Step 1: Testes que falham.**
  - `password.test.ts`, valores-limite: 14/15 e 64/65 caracteres ASCII, `'😀'.repeat(18)` aceite e `'😀'.repeat(19)` recusada (76 bytes), e `'é'.repeat(37)` recusada por bytes (74 bytes; tem 37 caracteres, logo passa o mínimo).
  - `ActivatePage.test.tsx`:
    - `activates and goes to Entrar with the confirmation`: espera POST `/api/v1/activations` com `{ token: 'abc', password }`, depois «Conta ativada. Já pode entrar.»
    - `refuses different passwords without calling the API`
    - `refuses a short password without calling the API`
    - `shows the server message when the link expired` (410 com o detail)
    - `without a token shows the invalid-link message and no form`
  - `App.test.tsx`: `Ativar is reachable without a session`.
- [ ] **Step 2:** `npx vitest run src/password.test.ts src/ActivatePage.test.tsx src/App.test.tsx` → FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** O mesmo comando → PASS; `npm test` → PASS.
- [ ] **Step 5:** Commit `SCRUM-361 Add the Ativar conta page`.

### Task 4: Frota do franqueado na sua franquia e convidar gestor

**Files:**
- Modify: `frontend/src/FleetPage.tsx`, `frontend/src/FleetPage.test.tsx`, `frontend/src/App.tsx`
- Create: `frontend/src/InviteManager.tsx`, `frontend/src/InviteManager.test.tsx`

**Interfaces:**
- Consumes: `useSession` (Task 2), `inviteManager` e `Invitation` (Task 1).
- `FleetPage({ franchiseId }: { franchiseId: number })`:
  - deixa de chamar `fetchFranchises` e de mostrar o seletor «Franquia»;
  - carrega subfrotas e hubs dessa franquia;
  - o resto (registar hub, adicionar trotinete, transferir, histórico) fica igual.
  - A `App` passa `session.me.franchiseId`.
- `InviteManager({ subfleets }: { subfleets: Subfleet[] })`, mostrado dentro da `FleetPage` numa secção «Convidar gestor»:
  - seletor «Subfrota», campo «Email do gestor» e botão «Convidar».
  - Em sucesso mostra «Envie este link a {email}. É válido até {data e hora locais}.», um input `readOnly` com label «Link de ativação» e o valor `${origin}/ativar?token=…`, e um botão «Copiar» (`navigator.clipboard.writeText`; se não existir, o botão não aparece).
  - O erro do servidor (ex.: 409) aparece em `role="alert"`.

- [ ] **Step 1: Testes que falham.**
  - `FleetPage.test.tsx`:
    - adaptar o backend falso: o render passa a ser `<FleetPage franchiseId={1} />`;
    - remover os testes de troca de franquia (o seletor deixa de existir; não é enfraquecer, é comportamento removido pela BR12);
    - novo teste `does not list franchises`: não há pedido a `/api/v1/franchises` nem combobox «Franquia».
  - `InviteManager.test.tsx`:
    - `invites a manager and shows the activation link`: o valor do input é `http://localhost:3000/ativar?token=tok-1` em jsdom; usar `window.location.origin` no assert.
    - `shows the server message on conflict`
    - `copies the link`, com `navigator.clipboard` stubbed.
- [ ] **Step 2:** `npx vitest run src/FleetPage.test.tsx src/InviteManager.test.tsx` → FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** O mesmo comando → PASS; `npm test` → PASS.
- [ ] **Step 5:** Commit `SCRUM-361 Scope the fleet page to the franchisee and invite managers`.

### Task 5: Franquias do franqueador e Registar franquia

**Files:**
- Create: `frontend/src/FranchisesPage.tsx`, `frontend/src/FranchisesPage.test.tsx`, `frontend/src/ActivationLink.tsx`
- Modify: `frontend/src/App.tsx` (troca o marcador da Task 2), `frontend/src/InviteManager.tsx` (passa a usar `ActivationLink`)

**Interfaces:**
- Consumes: `fetchFranchises`, `registerFranchise` e `RegisteredFranchise` (Task 1).
- Produces: `ActivationLink({ email, token, expiresAt })`, o bloco de link e cópia da Task 4, extraído para ser reutilizado (DRY).
- `FranchisesPage`:
  - lista `aria-label="Franquias"` com as cidades, ou «Ainda não existem franquias.» quando está vazia;
  - formulário «Registar franquia» com os campos «Cidade» e «Email do titular» e o botão «Registar»;
  - em sucesso: recarrega a lista e mostra o `ActivationLink` do titular;
  - o erro do servidor (409 cidade ou email repetido, 400 validação) aparece em `role="alert"`.

- [ ] **Step 1: Testes que falham** em `FranchisesPage.test.tsx`:
  - `lists the franchises`
  - `registers a franchise and shows the holder activation link`: espera POST `/api/v1/franchises` com `{ city: 'Braga', holderEmail: 'titular@braga.pt' }`, Braga na lista e o link com `?token=tok-2`.
  - `shows the server message when the city is taken`

  Os testes de `InviteManager` continuam verdes depois da extração.
- [ ] **Step 2:** `npx vitest run src/FranchisesPage.test.tsx src/InviteManager.test.tsx` → FAIL (só os novos).
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `npm test && npm run lint && npm run format:check && npm run build` → tudo verde.
- [ ] **Step 5:** Commit `SCRUM-361 Let the franchisor register franchises`.

### Task 6: Documentação e verificação na app real

**Files:**
- Modify: `README.md` (tirar a nota «until the frontend gets its login page… 401», dizer como entrar com as contas demo e onde abrir o link de ativação), `docs/traceability.md` (linha BR12 e US16 com os testes de frontend).

- [ ] **Step 1:** Editar os dois ficheiros.
- [ ] **Step 2 (controller, não subagente):** arrancar Postgres (container), o backend (jar do branch, com `JWT_SECRET` e `DEMO_PASSWORD` de teste) e `npm run dev`. Com Playwright, percorrer quatro fluxos:
  - o franqueador entra e regista a franquia Braga;
  - abre o link no `/ativar`, ativa a conta e entra como o novo franqueado;
  - convida um gestor, ativa a conta do gestor e entra como gestor;
  - o gestor muda o horário de um hub seu, e um residente demo só vê os hubs da sua subfrota.

  Guardar capturas em `/mnt/project-files/alocar/login-frontend/`. Não são commitadas: os testes E2E automáticos são a SCRUM-359.
- [ ] **Step 3:** Commit `SCRUM-361 Document signing in to the web app`.
