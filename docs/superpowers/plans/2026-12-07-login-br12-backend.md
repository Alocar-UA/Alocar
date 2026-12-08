# Login e acesso por papel (BR12) — backend: plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implementar no backend o login com JWT, as contas dos quatro papéis (com ativação por link) e a BR12 em todos os endpoints `/api/v1/**`, com os testes existentes a autenticarem-se.

**Architecture:** Uma tabela `accounts` liga cada conta ao seu âmbito (residente, subfrota ou franquia). O Spring Security valida o JWT HS256 que a própria app emite. A autorização faz-se em duas camadas: a `SecurityFilterChain` define o que é público, e `@PreAuthorize` nos controladores chama o bean `scope` (`AccessScope`), que carrega o dono do recurso. As listas são filtradas no serviço.

**Tech Stack:** Spring Boot 4.1.2, Spring Security 7, `spring-boot-starter-security-oauth2-resource-server` (Nimbus), Java 21, Flyway + PostgreSQL 16, JUnit 5 + MockMvcTester + Testcontainers, Cucumber (PT).

**Spec:** `docs/superpowers/specs/2026-12-07-login-br12-design.md`. Ler as secções 5 (matriz de acesso) e 6.2 antes de cada tarefa. O frontend (secção 6.3) fica para outro PR.

## Global Constraints

- Código e identificadores em inglês, mensagens de erro e Gherkin em português de Portugal (AGENTS.md).
- Google Java Style, indentação de 4 espaços, injeção por construtor, sem Lombok.
- Organização `domain` / `application` / `adapters/web`; o código de segurança vai para `adapters/security`.
- Esquema só por novas migrações. Este plano usa `V13__accounts.sql`, assumindo que o PR #37 (`V12`) entra primeiro. Se ao abrir o PR o `main` tiver outro número livre, renomeia-se antes do merge.
- Papéis: `RESIDENT`, `MANAGER`, `FRANCHISEE`, `FRANCHISOR`. Claims do JWT: `sub` = id da conta, `role`, `residentId` | `subfleetId` | `franchiseId`.
- JWT HS256 com chave `alocar.security.jwt-secret` (env `JWT_SECRET`) de **pelo menos 32 bytes**; a app não arranca sem ela ou com menos. Validade `alocar.security.token-validity=8h`.
- BCrypt com custo **10** (o valor por omissão do `BCryptPasswordEncoder`).
- Password: **15 a 64 code points**, **≤ 72 bytes UTF-8**, sem regras de composição, recusada se estiver na lista de passwords comuns (comparação da password inteira, sem distinguir maiúsculas). Nunca truncar.
- Link de ativação: 32 bytes de `SecureRandom` em Base64 URL-safe sem padding, guardado só como SHA-256 (hex), válido **24 h**, de uso único.
- Respostas: sem token ou token inválido → 401; papel errado ou fora do âmbito → 403; login falhado → 401 «Email ou password inválidos» (sempre a mesma mensagem); link de ativação desconhecido, usado ou expirado → 410 «O link de ativação é inválido ou expirou». Corpo `application/problem+json` (`ProblemDetail`), como o resto da API.
- Recurso inexistente com o papel certo → 404 (o `AccessScope` deixa passar, o serviço dá 404); papel errado → 403.
- Nenhuma password nem hash de password no repositório (o repositório é público). Contas de demonstração sem password na migração; `alocar.demo.password` (env `DEMO_PASSWORD`) aplica-a no arranque.
- Os testes existentes não podem ser apagados nem enfraquecidos; só ganham autenticação (e `POST /uses` perde `residentId` no corpo).
- Dados de teste: a «Residência Farol Azul» (Porto Sereno) e o «Condomínio Jardim do Rio» (2.ª subfrota de Vale da Ria) não têm hubs na V11. Os IT que precisam deles criam-nos no setup pelo `HubRepository`/`ScooterRepository` e apagam-nos no fim, como os IT atuais fazem com o que criam.
- Cada tarefa termina com `./mvnw -q verify` verde em `backend/` (precisa de Docker) e um commit com `SCRUM-361` na mensagem.

## Review Focus

1. **Email com maiúsculas ou espaços no login** (`" Tiago.Mendes.1@Exemplo.pt "`): deve entrar, porque as contas guardam o email em minúsculas. Teste na Tarefa 2.
2. **Token emitido para uma conta cujo âmbito já não corresponde** (por exemplo, um gestor de uma subfrota a tentar o hub de outra subfrota da mesma franquia): deve dar 403, não 200. Teste na Tarefa 3.
3. **Password com acentos entre 64 caracteres e 72 bytes** (por exemplo, 40 × `ã` = 40 caracteres e 80 bytes): deve ser recusada com 400 e não com 500 do BCrypt. Teste na Tarefa 1.
4. **Ativar duas vezes com o mesmo link, ou reconvidar depois de ativada**: a segunda ativação dá 410 e o reconvite dá 409, sem mudar a password. Teste na Tarefa 4.
5. **Transferência para um hub de outra franquia**: o franqueado só pode mover trotinetes dentro da sua franquia (origem e destino), por isso deve dar 403. Teste na Tarefa 7.

---

### Task 1: Contas, papéis e regras de password (domínio + migração)

**Files:**
- Create: `backend/src/main/resources/db/migration/V13__accounts.sql`
- Create: `backend/src/main/java/pt/ua/tqs/alocar/domain/Role.java`, `Account.java`, `AccountRepository.java`
- Create: `backend/src/main/java/pt/ua/tqs/alocar/application/PasswordPolicy.java`, `InvalidPasswordException.java`
- Create: `backend/src/main/resources/security/common-passwords.txt`
- Modify: `backend/src/main/java/pt/ua/tqs/alocar/adapters/web/ApiExceptionHandler.java` (`InvalidPasswordException` → 400)
- Test: `backend/src/test/java/pt/ua/tqs/alocar/domain/AccountTest.java`, `application/PasswordPolicyTest.java`, `adapters/web/AccountRepositoryIT.java`

**Interfaces:**
- Produces:
  - `enum Role { RESIDENT, MANAGER, FRANCHISEE, FRANCHISOR }`
  - `Account` (JPA, tabela `accounts`), com fábricas estáticas:
    - `Account.resident(Long residentId, String email, String passwordHash, Instant now)`
    - `Account.invitedManager(Long subfleetId, String email, Instant now)`
    - `Account.invitedFranchisee(Long franchiseId, String email, Instant now)`
  - Métodos de `Account`: `void startActivation(String tokenHash, Instant expiresAt)`, `void activate(String passwordHash, Instant now)` (lança `IllegalStateException` se o link estiver ausente ou expirado), `boolean isActive()`, `boolean canActivateAt(Instant now)`.
  - Getters de `Account`: `getId()`, `getEmail()`, `getPasswordHash()`, `getRole()`, `getResidentId()`, `getSubfleetId()`, `getFranchiseId()`, `getActivationExpiresAt()`.
  - O email é guardado com `strip().toLowerCase(Locale.ROOT)`. Os ids de âmbito são colunas `Long` simples, sem associações JPA.
  - `AccountRepository extends JpaRepository<Account, Long>`, com:
    - `Optional<Account> findByEmail(String email)`
    - `Optional<Account> findByActivationTokenHash(String hash)`
    - `Optional<Account> findBySubfleetIdAndRole(Long id, Role role)`
    - `Optional<Account> findByFranchiseIdAndRole(Long id, Role role)`
    - `Optional<Account> findByRoleAndEmail(Role role, String email)`
    - `boolean existsByEmail(String email)`
  - `@Component PasswordPolicy`, com:
    - constantes `MIN_LENGTH = 15`, `MAX_LENGTH = 64`, `MAX_BYTES = 72`;
    - construtor público `PasswordPolicy(Set<String> blocklist)`;
    - construtor `@Autowired` que lê `classpath:security/common-passwords.txt`;
    - `void check(String password)`, que lança `InvalidPasswordException(String message)` (`RuntimeException`, → 400).

- [ ] **Step 1: Write the failing tests**
  - `PasswordPolicyTest`, com `new PasswordPolicy(Set.of("correcthorsebatterystaple"))`:
    - `rejectsFourteenCodePoints` (`"a".repeat(14)`) → lança;
    - `acceptsFifteen` (`"a".repeat(15)`);
    - `acceptsSixtyFour`;
    - `rejectsSixtyFive`;
    - `countsCodePointsNotChars`: 15 × `"😀"` é aceite (15 code points, 60 bytes);
    - `rejectsOverSeventyTwoBytes`: 40 × `"ã"`, mensagem contém «72 bytes»;
    - `acceptsSeventyTwoBytes`: 36 × `"ã"`;
    - `rejectsBlocklistedIgnoringCase` (`"CorrectHorseBatteryStaple"`);
    - `doesNotRequireCompositionRules` (`"aaaaaaaaaaaaaaa"` aceite);
    - `rejectsNull`;
    - `loadsBundledList`: o construtor `@Autowired` carrega uma lista não vazia e todas as entradas têm ≥ 15 code points.
  - Mensagens em PT, uma por motivo:
    - «A password tem de ter pelo menos 15 caracteres»
    - «A password não pode ter mais de 64 caracteres»
    - «A password não pode ter mais de 72 bytes»
    - «Esta password é demasiado comum; escolha outra»
  - `AccountTest`:
    - `emailIsStoredLowercaseAndTrimmed`;
    - `invitedAccountIsNotActive`;
    - `activateSetsPasswordAndClearsToken`;
    - `activateAfterExpiryFails` (expira a `now + 24h`; ativar a `now + 24h` lança, a `now + 24h - 1s` funciona);
    - `activateTwiceFails`.
  - `AccountRepositoryIT` (Testcontainers, como os outros IT):
    - as seis contas de demonstração existem com `password_hash` nulo;
    - o `CHECK` de âmbito recusa um `MANAGER` sem `subfleet_id`;
    - há um único `MANAGER` por subfrota e um único `FRANCHISEE` por franquia (índices únicos parciais).

- [ ] **Step 2: Run them to verify they fail**
  Run: `cd backend && ./mvnw -q test -Dtest='PasswordPolicyTest,AccountTest'` → FAIL (classes inexistentes).

- [ ] **Step 3: Write `V13__accounts.sql`**
  - Tabela `accounts`, com colunas:
    - `id BIGSERIAL PK`;
    - `email VARCHAR(254) NOT NULL UNIQUE`;
    - `password_hash VARCHAR(100)`;
    - `role VARCHAR(20) NOT NULL`;
    - `resident_id`, `subfleet_id`, `franchise_id` (FKs nuláveis para `residents`, `subfleets` e `franchises`);
    - `activation_token_hash VARCHAR(64) UNIQUE`;
    - `activation_expires_at TIMESTAMPTZ`;
    - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`.
  - `CHECK` por papel (exatamente uma coluna de âmbito para `RESIDENT`, `MANAGER` e `FRANCHISEE`; nenhuma para `FRANCHISOR`).
  - Índices únicos parciais:
    - `(subfleet_id) WHERE role = 'MANAGER'`;
    - `(franchise_id) WHERE role = 'FRANCHISEE'`;
    - `(resident_id) WHERE role = 'RESIDENT'`.
  - Contas de demonstração, todas com `password_hash` NULL e nomes fictícios:
    - `franqueador@alocar.demo` (FRANCHISOR);
    - `franqueado.valedaria@alocar.demo` (FRANCHISEE de «Vale da Ria»);
    - `gestor.acacias@alocar.demo` (MANAGER de «Residencial Quinta das Acácias»);
    - uma conta RESIDENT por cada residente existente, com o email que já tem em `residents`.

- [ ] **Step 4: Implement `Role`, `Account`, `AccountRepository`, `PasswordPolicy`, `InvalidPasswordException` e o handler de 400**
  - Em `PasswordPolicy`, o comprimento conta-se com `codePointCount` e os bytes com `getBytes(UTF_8).length`.
  - `common-passwords.txt` sai de uma lista pública com licença que permita redistribuição (por exemplo, SecLists, MIT). Só se guardam as entradas com ≥ 15 code points, em minúsculas, e a primeira linha é um comentário `#` com a origem e a licença. O leitor ignora linhas `#` e vazias.

- [ ] **Step 5: Run the tests**
  Run: `./mvnw -q verify` → PASS.

- [ ] **Step 6: Commit** — `SCRUM-361 Add accounts, roles and the NIST password policy`

---

### Task 2: JWT, login, `/me` e contas de demonstração

**Files:**
- Modify: `backend/pom.xml`: `spring-boot-starter-security-oauth2-resource-server` e, em test, `spring-boot-starter-security-test`.
- Create: em `adapters/security/`:
  - `SecurityProperties.java` (`@ConfigurationProperties("alocar.security")`: `jwtSecret`, `tokenValidity`);
  - `SecurityConfiguration.java`;
  - `TokenIssuer.java`;
  - `AuthenticatedAccount.java`;
  - `ProblemAuthenticationEntryPoint.java`;
  - `ProblemAccessDeniedHandler.java`.
- Create: `application/AuthService.java`, `application/InvalidCredentialsException.java`, `application/DemoAccountsInitializer.java`.
- Create: `adapters/web/AuthController.java`, `LoginRequest.java`, `LoginResponse.java`, `MeResponse.java`.
- Modify: `backend/src/main/resources/application.properties`:
  - `alocar.security.jwt-secret=${JWT_SECRET:}`;
  - `alocar.security.token-validity=8h`;
  - `alocar.demo.password=${DEMO_PASSWORD:}`.
- Create: `backend/src/test/resources/application.properties`, que importa o principal e define `alocar.security.jwt-secret` com uma chave de teste de 32+ bytes e `alocar.demo.password` (por exemplo, `demo-password-for-tests-only`).
- Create (test): `backend/src/test/java/pt/ua/tqs/alocar/TestTokens.java`.
- Test: `adapters/security/TokenIssuerTest.java`, `adapters/security/SecurityPropertiesTest.java`, `application/AuthServiceTest.java`, `application/DemoAccountsInitializerTest.java`, `adapters/web/AuthControllerIT.java`.

**Interfaces:**
- Consumes: Task 1, ou seja `Account`, `AccountRepository`, `Role` e `PasswordPolicy`.
- Produces:
  - `record IssuedToken(String token, Instant expiresAt)` e `TokenIssuer.issue(Account account): IssuedToken`, com `Clock` injetado.
  - Os beans `JwtEncoder` e `JwtDecoder` (`NimbusJwtEncoder` / `NimbusJwtDecoder.withSecretKey(...).macAlgorithm(HS256)`).
  - O bean `PasswordEncoder` = `new BCryptPasswordEncoder()`.
  - `record AuthenticatedAccount(Long accountId, Role role, Long residentId, Long subfleetId, Long franchiseId)` com `static AuthenticatedAccount from(Authentication auth)` (lê as claims do `Jwt`).
  - As authorities são `ROLE_<role>`, via `JwtAuthenticationConverter` com `setAuthoritiesClaimName("role")` e `setAuthorityPrefix("ROLE_")`.
  - `AuthService.login(String email, String password): Account` lança `InvalidCredentialsException`.
  - `POST /api/v1/auth/login` `{email, password}` → `200 LoginResponse(token, expiresAt, role, residentId, subfleetId, franchiseId)`.
  - `GET /api/v1/me` → `MeResponse(accountId, email, role, residentId, subfleetId, franchiseId, scopeName)`. O `scopeName` é o nome do residente, o nome da subfrota, a cidade da franquia, ou «Rede Alocar».
  - `SecurityFilterChain`:
    - stateless, CSRF desligado, `oauth2ResourceServer(jwt)`;
    - públicos: `POST /api/v1/auth/login`, `POST /api/v1/activations`, `POST /api/v1/residents`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`;
    - `/api/v1/me` → `authenticated()`;
    - **tudo o resto em `/api/**` → `permitAll()` por agora**, porque a Tarefa 8 fecha;
    - `@EnableMethodSecurity`.
  - Teste `TestTokens` (`@Component` importado pelos IT): `String resident(String email)`, `String manager()`, `String franchisee()`, `String franchisor()` (contas de demonstração) e `String forAccount(Account a)`. Devolvem o valor completo `"Bearer …"`, emitido com o `TokenIssuer` real.

- [ ] **Step 1: Write the failing tests**
  - `SecurityPropertiesTest`:
    - chave vazia → falha de arranque;
    - chave de 31 bytes → falha;
    - chave de 32 bytes → OK (validação no `@PostConstruct`/compact constructor, com a mensagem «JWT_SECRET tem de ter pelo menos 32 bytes»).
  - `TokenIssuerTest`:
    - o token descodificado tem `sub`, `role` e a claim de âmbito do papel;
    - `exp` = `now + 8h`;
    - assinatura HS256.
  - `AuthServiceTest` (mocks):
    - email desconhecido, conta por ativar e password errada lançam todas `InvalidCredentialsException`;
    - o email do pedido é normalizado (`" Tiago.Mendes.1@Exemplo.pt "`), cobrindo o ponto 1 do Review Focus.
  - `DemoAccountsInitializerTest`:
    - com `demo.password` definido, as contas de demonstração sem hash ficam com hash BCrypt dessa password;
    - as que já têm hash não mudam;
    - sem a propriedade, nada muda.
  - `AuthControllerIT`:
    - login de `franqueado.valedaria@alocar.demo` com a password de teste → 200 com `role = FRANCHISEE` e `franchiseId` de «Vale da Ria»;
    - password errada → 401 com `detail` «Email ou password inválidos»;
    - email inexistente → 401 com o mesmo corpo;
    - `GET /me` sem token → 401;
    - `GET /me` com token adulterado → 401;
    - `GET /me` com token → 200, com o `scopeName` certo.

- [ ] **Step 2: Run them to verify they fail**
  Run: `./mvnw -q verify -Dit.test=AuthControllerIT -Dtest='TokenIssuerTest,AuthServiceTest,SecurityPropertiesTest,DemoAccountsInitializerTest'` → FAIL.

- [ ] **Step 3: Implement**
  - O `DemoAccountsInitializer` é um `ApplicationRunner` que só atua quando `alocar.demo.password` não é vazio. Atualiza só as contas de demonstração com `password_hash IS NULL`: as três `@alocar.demo` e as contas `RESIDENT` criadas pela V13.
  - Os handlers de 401/403 escrevem um `ProblemDetail` JSON:
    - 401: «Autenticação necessária»;
    - 403: «Sem permissão para este recurso».

- [ ] **Step 4: Run the tests**
  Run: `./mvnw -q verify` → PASS. Todos os IT existentes continuam verdes, porque `/api/**` ainda está aberto.

- [ ] **Step 5: Commit** — `SCRUM-361 Issue JWTs on login and expose the current account`

---

### Task 3: Âmbito por papel (`AccessScope`)

**Files:**
- Create: `backend/src/main/java/pt/ua/tqs/alocar/adapters/security/AccessScope.java` (`@Component("scope")`)
- Modify: `UseRepository`, `HubRepository` e `ScooterRepository`, só se faltar uma consulta de dono (ver abaixo).
- Test: `backend/src/test/java/pt/ua/tqs/alocar/adapters/security/AccessScopeTest.java` (mocks dos repositórios)

**Interfaces:**
- Consumes: `AuthenticatedAccount.from(Authentication)` (Task 2).
- Produces (todos recebem `Authentication auth` como 1.º argumento e devolvem `boolean`):

  | Método | Verdadeiro quando |
  | --- | --- |
  | `isFranchisor(auth)` | papel `FRANCHISOR` |
  | `franchise(auth, Long franchiseId)` | FRANCHISEE com esse `franchiseId` |
  | `readFranchise(auth, Long franchiseId)` | `franchise(...)` ou FRANCHISOR |
  | `subfleet(auth, Long subfleetId)` | FRANCHISEE da franquia da subfrota, ou MANAGER dessa subfrota |
  | `manageSubfleet(auth, Long subfleetId)` | FRANCHISEE da franquia da subfrota |
  | `readSubfleet(auth, Long subfleetId)` | `subfleet(...)` ou FRANCHISOR |
  | `hub(auth, Long hubId)` | `subfleet(auth, subfleet do hub)` |
  | `readHub(auth, Long hubId)` | `hub(...)`, ou RESIDENT da subfrota do hub, ou FRANCHISOR |
  | `manageHub(auth, Long hubId)` | FRANCHISEE da franquia do hub |
  | `scooter(auth, Long scooterId)` | FRANCHISEE da franquia da trotinete |
  | `readScooter(auth, Long scooterId)` | `scooter(...)` ou FRANCHISOR |
  | `transfer(auth, Long scooterId, Long targetHubId)` | `scooter(...)` e `manageHub(auth, targetHubId)` |
  | `ownUse(auth, Long useId)` | RESIDENT dono da utilização |
  | `readUse(auth, Long useId)` | `ownUse(...)` ou FRANCHISEE da franquia do hub da utilização |
  | `resident(auth, Long residentId)` | RESIDENT com esse id, ou FRANCHISEE da franquia da subfrota do residente |

  Regra para recursos inexistentes: se o papel pode usar este tipo de recurso, devolve `true` e deixa o serviço dar 404; se não pode, devolve `false`. O bean é `@Transactional(readOnly = true)`.

- [ ] **Step 1: Write the failing tests** — `AccessScopeTest`, um `@Nested` por método da tabela, com estes casos mínimos:
  - dentro do âmbito → true;
  - outra franquia ou subfrota → false;
  - papel errado → false;
  - recurso inexistente com papel certo → true;
  - `gestorOfSubfleetACannotTouchHubOfSubfleetBSameFranchise` → false (ponto 2 do Review Focus);
  - `transferToHubOfAnotherFranchiseIsDenied` (ponto 5).

- [ ] **Step 2: Run them to verify they fail** — `./mvnw -q test -Dtest=AccessScopeTest` → FAIL.

- [ ] **Step 3: Implement `AccessScope`** com os repositórios existentes (`findById` + getters de `Hub` / `Subfleet` / `Scooter` / `Use` / `Resident`), dentro da transação readOnly.

- [ ] **Step 4: Run the tests** → PASS. **Step 5: Commit** — `SCRUM-361 Decide each role's scope (BR12)`

---

### Task 4: Ativação e convites (US16 mínima)

**Files:**
- Create:
  - `application/AccountService.java`;
  - `application/ActivationTokens.java` (gerar o token e fazer hash);
  - `application/ActivationLinkInvalidException.java`;
  - `application/Invitation.java`.
- Create:
  - `adapters/web/ActivationController.java`;
  - `adapters/web/AccountInvitationController.java`;
  - DTOs `ActivateRequest`, `RegisterFranchiseRequest`, `InviteRequest`, `InvitationResponse`, `RegisteredFranchiseResponse`.
- Modify: `ApiExceptionHandler` (`ActivationLinkInvalidException` → 410).
- Test: `application/AccountServiceTest.java`, `application/ActivationTokensTest.java`, `adapters/web/AccountInvitationControllerIT.java`, `features/us16_registar_franquia.feature`, `acceptance/InvitationSteps.java`.

**Interfaces:**
- Consumes: Tasks 1–3.
- Produces:
  - `record Invitation(Account account, String activationToken)`.
  - `ActivationTokens`:
    - `String newToken()` (32 bytes de `SecureRandom`, Base64 URL-safe sem padding);
    - `static String hash(String token)` (SHA-256 em hex minúsculo).
  - `AccountService` (`Clock` injetado, `ACTIVATION_VALIDITY = Duration.ofHours(24)`):
    - `RegisteredFranchise registerFranchise(String city, String holderEmail)`, onde `record RegisteredFranchise(Franchise franchise, Invitation invitation)`;
    - `Invitation inviteFranchisee(Long franchiseId, String email)`;
    - `Invitation inviteManager(Long subfleetId, String email)`;
    - `void activate(String token, String password)`.
  - Regras dos convites:
    - reconvidar uma conta por ativar gera um token novo (o anterior deixa de valer) e pode mudar o email;
    - conta já ativa → `BusinessRuleException("ACCOUNT_ALREADY_ACTIVE", …)` → 409;
    - email usado por outra conta → `BusinessRuleException("EMAIL_TAKEN", …)` → 409;
    - cidade repetida → `BusinessRuleException("CITY_TAKEN", …)` → 409.
  - `activate` valida a password com `PasswordPolicy`. Um token desconhecido, usado ou expirado lança `ActivationLinkInvalidException`.
  - Endpoints:
    - `POST /api/v1/franchises` com `@PreAuthorize("@scope.isFranchisor(authentication)")` → `201 RegisteredFranchiseResponse(franchiseId, city, holderEmail, activationToken, activationExpiresAt)`;
    - `POST /api/v1/franchises/{franchiseId}/holder` com `@PreAuthorize("@scope.isFranchisor(authentication)")` → `201 InvitationResponse(accountId, email, role, activationToken, activationExpiresAt)`;
    - `POST /api/v1/subfleets/{subfleetId}/manager` com `@PreAuthorize("@scope.manageSubfleet(authentication, #subfleetId)")` → `201 InvitationResponse`;
    - `POST /api/v1/activations` `{token, password}` (público) → 204.

- [ ] **Step 1: Write the failing tests**
  - `ActivationTokensTest`: o token tem 43 caracteres Base64url; dois tokens são diferentes; `hash` é determinístico com 64 caracteres hex.
  - `AccountServiceTest`, com `MutableClock`:
    - convite → conta por ativar que expira a `now + 24h`;
    - ativar dentro do prazo → ativa;
    - ativar a `now + 24h` → 410;
    - ativar duas vezes → a segunda dá 410;
    - reconvite invalida o token anterior;
    - reconvite depois de ativa → 409 (ponto 4 do Review Focus);
    - password fraca na ativação → `InvalidPasswordException`, e a conta continua por ativar.
  - `AccountInvitationControllerIT`, com contas de demonstração e o `TestTokens`:
    - franqueador regista «Cidade Teste» → 201;
    - franqueado tenta registar → 403;
    - sem token → 401;
    - franqueado de Vale da Ria convida gestor numa subfrota de «Porto Sereno» → 403;
    - na sua subfrota → 201;
    - ativação seguida de login → 200.
  - `us16_registar_franquia.feature` (`@US16 @BR12`), cenário «Fluxo completo de contas»: o franqueador regista a franquia «Lagoa Serena» com o titular `titular@lagoa.exemplo`; o titular ativa a conta e entra como franqueado; cria a subfrota «Residência Maré» e convida o gestor; o gestor ativa e entra, e só vê a subfrota «Residência Maré».
  - Outros cenários: link expirado não ativa; franqueado não pode registar franquias.

- [ ] **Step 2: Run them to verify they fail** → FAIL. **Step 3: Implement.** **Step 4: Run** `./mvnw -q verify` → PASS.
- [ ] **Step 5: Commit** — `SCRUM-361 Register franchises and invite holders and managers with activation links`

---

### Task 5: Lado do residente (adesão com password, utilizações, histórico)

**Files:**
- Modify:
  - `ResidentService.signUp`, que passa a receber a password, valida com `PasswordPolicy`, cria o `Resident` e o `Account.resident(...)` na mesma transação, e devolve `409 EMAIL_TAKEN` se o email já existir em `accounts`;
  - `SignUpRequest` (+ `@NotNull String password`; o `@NotBlank` sozinho não chega, porque a política dá a mensagem certa);
  - `StartUseRequest`, que **perde `residentId`**;
  - `UseController`, onde `start` usa `AuthenticatedAccount.from(auth).residentId()`.
- Modify `UseController`, com as anotações:
  - `start`: `@PreAuthorize("hasRole('RESIDENT')")`;
  - `get`: `@scope.readUse(authentication, #useId)`;
  - `returnScooter`: `@scope.ownUse(authentication, #useId)`;
  - `history` e `payments`: `@scope.resident(authentication, #residentId)`.
- Modify tests: `ResidentControllerIT`, `UseControllerIT`, `acceptance/AccountSteps.java`, `acceptance/UseSteps.java`, `features/us01_criar_conta.feature`, `us03_*.feature`, `us04_*.feature`, `us06_*.feature`. Os pedidos levam o `Authorization` do `TestTokens` ou de um login real; os residentes criados nos testes recebem conta.
- Test (novo): `adapters/web/ResidentAccessIT.java`.

**Interfaces:**
- Consumes: `PasswordPolicy`, `AccountRepository`, `TestTokens`, `AccessScope`.
- Produces: `ResidentService.signUp(String joinToken, String name, String email, String password): Resident`.

- [ ] **Step 1: Write the failing tests** — `ResidentAccessIT`:
  - Tiago inicia uma utilização sem `residentId` no corpo, e ela fica em nome de Tiago;
  - Rita faz `GET /uses/{id de Tiago}` → 403;
  - Rita devolve a utilização de Tiago → 403;
  - Rita lê `/residents/{tiago}/uses` e `/payments` → 403;
  - o franqueado de Vale da Ria lê o histórico de Tiago → 200;
  - o franqueado tenta `POST /uses` → 403;
  - o gestor lê o histórico de Tiago → 403;
  - sem token → 401.
  - `ResidentControllerIT`: adesão sem password → 400; password de 14 caracteres → 400 com a mensagem da política; adesão válida → depois o login dá 200.
  - Cenário novo em `us01`: «Quem cria conta pelo link entra com a sua password».

- [ ] **Step 2: Run them to verify they fail.** **Step 3: Implement**, e atualizar os testes e passos existentes para se autenticarem, sem mudar o que verificam. **Step 4:** `./mvnw -q verify` → PASS.
- [ ] **Step 5: Commit** — `SCRUM-361 Take the resident from the token and limit uses and payments to their owner`

---

### Task 6: Gestor e hubs (listas e horários)

**Files:**
- Modify: `HubService.listHubs(AuthenticatedAccount who)`, que filtra assim:
  - FRANCHISOR: todos;
  - FRANCHISEE: `findBySubfleetFranchiseIdOrderByNameAsc`;
  - MANAGER e RESIDENT: `findBySubfleetIdOrderByNameAsc` com o `subfleetId` deles (para o residente, a subfrota do `Resident`).
- Modify: `HubController`, com as anotações:
  - `listHubs`: `isAuthenticated()`;
  - `GET /{hubId}/scooters`: `@scope.readHub(authentication, #hubId)`;
  - `PUT /{hubId}/opening-hours`: `@scope.hub(authentication, #hubId)`.
- Modify tests: `HubControllerIT`, `acceptance/HubHoursSteps.java`, `features/us09_horario_hub.feature` (cenários autenticados como o gestor).
- Test (novo): `adapters/web/HubAccessIT.java`.

**Interfaces:** Consumes `AuthenticatedAccount`, `AccessScope`. Produces `HubService.listHubs(AuthenticatedAccount who): List<Hub>`.

- [ ] **Step 1: Write the failing tests** — `HubAccessIT`:
  - o gestor das Acácias lista só os hubs das Acácias;
  - o gestor muda o horário do Hub Bloco A → 200;
  - o gestor muda o horário de um hub do «Condomínio Jardim do Rio» (mesma franquia, outra subfrota) → 403;
  - o gestor muda o horário de um hub da «Residência Farol Azul» → 403;
  - o franqueado de Vale da Ria muda o horário do Hub Bloco A → 200;
  - um residente muda o horário → 403;
  - o franqueador lista todos os hubs;
  - sem token → 401.
  - Gherkin em `us09`, com a tag `@BR12`: «O gestor só altera o horário dos hubs da sua residência».
- [ ] **Step 2–4:** fail → implement + atualizar testes existentes → `./mvnw -q verify` PASS.
- [ ] **Step 5: Commit** — `SCRUM-361 Scope hub lists and opening hours to the manager and franchisee`

---

### Task 7: Franqueado (franquias, subfrotas, links, frota, tarifa)

**Files:**
- Modify:
  - `FleetService.franchises(AuthenticatedAccount who)`: o FRANCHISOR vê todas, o FRANCHISEE só a sua;
  - `FleetController`, `SubfleetController` e `TariffController`, com `@PreAuthorize` segundo a matriz da spec (secção 5).
- Mapeamento das anotações:
  - leitura por franquia: `readFranchise`;
  - criação de subfrota e `PUT` da tarifa: `franchise`;
  - `GET /subfleets/{id}` e `GET /subfleets/{id}/hubs`: `readSubfleet`;
  - `POST`/`DELETE` do join-link e `POST /subfleets/{id}/hubs`: `manageSubfleet`;
  - `POST /hubs/{id}/scooters`: `manageHub`;
  - `POST /scooters/{id}/transfers`: `transfer(authentication, #scooterId, #request.targetHubId())`;
  - `GET .../transfers`: `readScooter`;
  - `GET /franchises`: `hasAnyRole('FRANCHISEE','FRANCHISOR')`.
- Modify tests: `SubfleetControllerIT`, `FleetControllerIT`, `TariffControllerIT`, `acceptance/SubfleetSteps.java`, `FleetSteps.java`, `features/us10_*.feature`, `us11_*.feature`, `us14_*.feature`.
- Remover das classes de serviço e do `traceability.md` os comentários «BR12 needs authentication / por fazer».
- Test (novo): `adapters/web/FranchiseeAccessIT.java`.

**Interfaces:** Consumes `AccessScope`, `AuthenticatedAccount`. Produces `FleetService.franchises(AuthenticatedAccount who): List<Franchise>`.

- [ ] **Step 1: Write the failing tests** — `FranchiseeAccessIT`, com o franqueado de Vale da Ria:
  - `GET /franchises` devolve só Vale da Ria;
  - cria subfrota em Porto Sereno → 403;
  - muda a tarifa de Porto Sereno → 403;
  - gera o link de adesão da Farol Azul → 403;
  - transfere uma trotinete das Acácias para um hub da Farol Azul → 403 (ponto 5 do Review Focus);
  - dentro de Vale da Ria → 2xx.
  - O franqueador: `GET /franchises/{porto}/subfleets` → 200, `PUT` da tarifa → 403.
  - O gestor: `GET /subfleets/{acácias}` → 200, com o link de adesão (US08); `POST` do join-link → 403.
  - Sem token → 401.
  - Gherkin `@BR12` em `us10` e `us14`: «Um franqueado não gere outra franquia».
- [ ] **Step 2–4:** fail → implement + atualizar testes existentes → `./mvnw -q verify` PASS.
- [ ] **Step 5: Commit** — `SCRUM-361 Limit franchise, subfleet, fleet and tariff management to the franchise's owner`

---

### Task 8: Fechar a API, matriz completa, OpenAPI, deploy e documentação

**Files:**
- Modify: `SecurityConfiguration`, onde `/api/**` passa de `permitAll()` a `authenticated()` (os públicos da Task 2 mantêm-se) e qualquer outro pedido fica `denyAll()`, exceto `/actuator/health/**` e o Swagger.
- Modify: `AlocarApplication` (`@SecurityScheme(name = "bearer", type = HTTP, scheme = "bearer", bearerFormat = "JWT")` e `@SecurityRequirement` global). Os endpoints públicos ficam com `@SecurityRequirements()` vazio.
- Modify: `docker-compose.yml` no backend:
  - `JWT_SECRET: ${JWT_SECRET:?set JWT_SECRET in .env}`;
  - `DEMO_PASSWORD: ${DEMO_PASSWORD:-}`.
- Modify: `.env.example`, com `JWT_SECRET=` e um comentário «32+ bytes aleatórios, por exemplo `openssl rand -base64 48`», e `DEMO_PASSWORD=`.
- Modify: `.github/workflows/ci.yml` (job `smoke-test`):
  - env `JWT_SECRET: ci-only-secret-at-least-32-bytes-long!!`;
  - o smoke test passa a esperar **401** em `/api/v1/hubs`, porque prova que o backend responde e está protegido: `test "$(curl -s -o /dev/null -w '%{http_code}' http://localhost/api/v1/hubs)" = 401`.
- Modify: `.github/workflows/cd.yml` (deploy):
  - env `JWT_SECRET: ${{ secrets.JWT_SECRET }}` e `DEMO_PASSWORD: ${{ secrets.DEMO_PASSWORD }}`;
  - o passo «Check the environment secret» também falha sem `JWT_SECRET`;
  - smoke test com 401, como no CI.
- Modify:
  - `docs/deployment.md`: segredos novos e emails das contas de demonstração, sem password;
  - `docs/traceability.md`: linhas BR12, US16 (parcial) e US01 (password), mais os testes novos;
  - `README.md`: como entrar localmente.
- Test (novo): `adapters/web/AccessControlIT.java` e `features/br12_ambito_por_papel.feature`. Ajustar `OpenApiDocsIT` se verificar o documento.

- [ ] **Step 1: Write the failing tests**
  - `AccessControlIT` com `@ParameterizedTest` sobre uma tabela `(method, uri, body)` de **todos** os endpoints protegidos (secção 5 da spec). Cada endpoint sem token → 401.
  - Mais um teste por papel com a lista dos endpoints que esse papel não pode usar → 403.
  - `publicEndpointsNeedNoToken`: login, ativação, adesão, `/actuator/health` e `/v3/api-docs` respondem sem 401.
  - `unknownApiPathNeedsToken`: `GET /api/v1/nao-existe` sem token → 401, o que prova que o fecho por omissão está ativo.
  - `br12_ambito_por_papel.feature` (`@BR12`): um cenário por papel com o resumo da matriz, ou seja, o residente, o gestor, o franqueado e o franqueador só veem o seu âmbito.
- [ ] **Step 2: Run them to verify they fail** (`unknownApiPathNeedsToken` falha enquanto `/api/**` estiver `permitAll`).
- [ ] **Step 3: Implement** a configuração, o OpenAPI, o deploy e os docs.
- [ ] **Step 4: Run** `./mvnw -q verify` em `backend/` → PASS. Em `frontend/` não há alterações; o smoke do compose só corre no CI.
- [ ] **Step 5: Commit** — `SCRUM-361 Require a token on the whole API and document secrets and demo accounts`

---

## Depois das tarefas

- Revisão final do branch inteiro (superpowers:requesting-code-review).
- PR para `main` com `SCRUM-361` no título, o template do repositório, a indicação das partes geradas por IA (AGENTS.md) e a lista de ações do benny: segredos `JWT_SECRET` e `DEMO_PASSWORD` no ambiente `deti-vm`, e a ordem de merge com o #37.
