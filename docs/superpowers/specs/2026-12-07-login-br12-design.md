# Design: login e acesso por papel (BR12)

- Data: 7 Dez 2026
- Jira: [SCRUM-361](https://ua-tqs-project.atlassian.net/browse/SCRUM-361) (épico SCRUM-83 «Adesão e contas"), sprint I4
- Inclui a parte mínima da US16 (SCRUM-104: o franqueador regista uma franquia e o seu titular)
- Estado: rascunho para aprovação do benny
- Prioridade (benny, 7 Dez): a BR12 no backend primeiro, para a equipa poder construir por cima; o frontend vem num PR a seguir

## 1. Intenção

Hoje a API confia no que cada pedido diz. Não há contas com password, nem login, nem token. Por isso
qualquer pessoa pode iniciar uma utilização em nome de outro residente, ler o histórico de outro, gerir
qualquer franquia ou mudar o horário de qualquer hub. O frontend contorna isto deixando escolher a
franquia ou o hub numa lista.

Queremos:

1. **Autenticação**: cada pessoa entra com email e password e recebe um token (JWT) que vai em cada pedido.
2. **Autorização (BR12)**: «Cada papel só vê os dados do seu âmbito: a subfrota (gestor), a franquia
   (franqueado) ou a rede (franqueador).» O residente só vê e altera os seus próprios dados.
3. **Demonstração e verificação**: há contas de demonstração prontas, mas também tem de ser possível
   criar contas novas pela aplicação, para mostrar e testar o fluxo completo (decisão do benny, 7 Dez).

## 2. Objetivos, não-objetivos e anti-objetivos

**Objetivos**

- Login com email e password devolve um JWT com o papel e o âmbito.
- Todos os endpoints `/api/v1/**` exigem token, exceto: criar conta de residente pelo link de adesão,
  login, ativação de conta, `/actuator/health`, `/v3/api-docs/**` e Swagger UI.
- Sem token ou com token inválido/expirado: **401**. Com token mas sem permissão (papel errado ou
  recurso fora do âmbito): **403**.
- Passwords guardadas só como hash BCrypt.
- Contas de demonstração criadas por migração Flyway, uma por papel (ver secção 6).
- Criação de contas novas na aplicação:
  - o franqueador regista uma franquia (cidade + email do titular) e recebe um **link de ativação**
    para o franqueado;
  - o franqueado convida o gestor de uma subfrota (email) e recebe um link de ativação para o gestor;
  - o residente continua a criar conta pelo link de adesão, agora com password.
- Frontend: página de login, página de ativação, token enviado em todos os pedidos, menu e páginas
  conforme o papel, sem listas para escolher franquias que não são nossas.
- Testes unitários, de integração e Gherkin para 401/403 e para o âmbito de cada papel; testes
  existentes atualizados para se autenticarem.

**Não-objetivos** (ficam fora deste trabalho)

- Keycloak ou outro fornecedor de identidade externo. Fica como evolução no relatório.
- Envio de emails. Os links são mostrados a quem cria a conta, que os envia à pessoa, tal como hoje
  o link de adesão.
- Recuperação de password, mudança de password, refresh tokens, logout no servidor (o logout é o
  frontend apagar o token).
- Limitação de tentativas de login (rate limiting) e bloqueio de contas.
- Ecrãs de residente no frontend (hoje não existe nenhum; o residente usa a API).
- O resto da US16 e a US17 (indicadores da rede).

**Anti-objetivos** (seria um falhanço mesmo que funcionasse)

- Alguém ficar a saber a password de outra pessoa (por isso links de ativação e não passwords iniciais).
- A chave de assinatura do JWT estar no repositório ou na imagem Docker de produção.
- Apagar, desativar ou enfraquecer testes existentes para o build passar (AGENTS.md).
- Dizer «quem és» no corpo do pedido: a identidade vem sempre do token.

## 3. Restrições

- Stack existente: Spring Boot 4.1, Java 21, Maven, Flyway + PostgreSQL 16, React 18 + Vite + TS,
  testes com MockMvcTester + Testcontainers e Cucumber em português.
- Organização `domain` / `application` / `adapters/web` (AGENTS.md). Esquema só por novas migrações.
- O PR aberto #37 (US15, Diogo) já usa `V12__pick_up_refusals.sql` e acrescenta endpoints de
  indicadores do franqueado. As migrações deste trabalho usam o próximo número livre no momento do
  merge, e quem fizer merge em segundo adapta: proposta é **#37 entrar primeiro** e este trabalho
  proteger também os endpoints de indicadores. O PR #22 (Duarte) também chama a API sem token.
- A I4 fecha a 8 Dez às 09:00; o checkpoint da I5 (MVP completo e deployed) é a 15 Dez.
- O deploy na VM (CD) passa a precisar de um segredo novo `JWT_SECRET`.

## 4. Abordagens consideradas

| Abordagem | Prós | Contras | Decisão |
| --- | --- | --- | --- |
| **Spring Security + JWT emitido pela própria app** (resource server com chave HMAC) | Sem serviços novos; testes só com Postgres; é o que o ticket descreve; stateless, bom para o k6 | Somos nós a guardar passwords | **Escolhida pelo benny (7 Dez)** |
| Keycloak | Gestão de identidade «a sério», SSO | Mais um contentor no compose e na VM; testes com Keycloak em Testcontainers; a adesão por link tem de criar utilizadores pela Admin API | Rejeitada: custo alto para o prazo; fica como evolução |
| Sessão com cookie (form login) | Simples no Spring | O ticket pede token; sessão no servidor complica k6 e réplicas; CSRF | Descartada |

Para as contas novas: **link de ativação de uso único** (escolhido pelo benny) em vez de quem cria a
conta escolher a password inicial (rejeitado: o criador ficaria a saber a password).

## 5. Papéis e âmbito

| Papel (token) | Âmbito | Origem da conta |
| --- | --- | --- |
| `RESIDENT` (residente) | o próprio residente (e a sua subfrota, para ver hubs) | adesão pelo link da residência (US01) |
| `MANAGER` (gestor de residência) | uma subfrota | convite do franqueado + ativação |
| `FRANCHISEE` (franqueado) | uma franquia (cidade) | registo da franquia pelo franqueador + ativação |
| `FRANCHISOR` (franqueador) | a rede | só por migração (conta de demonstração) |

### Matriz de acesso (o que cada papel pode fazer)

«Próprio» = o recurso pertence ao âmbito do token; fora do âmbito → 403.

| Endpoint | Público | RESIDENT | MANAGER | FRANCHISEE | FRANCHISOR |
| --- | --- | --- | --- | --- | --- |
| `POST /auth/login` | sim | | | | |
| `POST /activations` (definir password com o link) | sim | | | | |
| `POST /residents` (adesão) | sim | | | | |
| `GET /me` | | sim | sim | sim | sim |
| `GET /hubs` | | hubs da sua subfrota | hubs da sua subfrota | hubs da sua franquia | todos |
| `GET /hubs/{id}/scooters` | | hub próprio | hub próprio | hub próprio | sim |
| `PUT /hubs/{id}/opening-hours` | | | hub próprio | hub próprio | |
| `POST /uses` | | sim (residente vem do token) | | | |
| `GET /uses/{id}` | | utilização própria | | utilização na franquia | |
| `POST /uses/{id}/return` | | utilização própria | | | |
| `GET /residents/{id}/uses`, `/payments` | | só o próprio id | | residente da franquia | |
| `GET /franchises` | | | | só a sua | todas |
| `POST /franchises` (US16 mínima), `POST /franchises/{id}/holder` | | | | | sim |
| `GET /franchises/{id}/subfleets`, `/hubs`, `/tariff` | | | | franquia própria | sim (leitura) |
| `POST /franchises/{id}/subfleets`, `PUT .../tariff` | | | | franquia própria | |
| `GET /subfleets/{id}` (inclui link de adesão, US08) | | | subfrota própria | subfrota da franquia | sim |
| `POST`/`DELETE /subfleets/{id}/join-link` | | | | subfrota da franquia | |
| `POST /subfleets/{id}/manager` (convidar gestor) | | | | subfrota da franquia | |
| `GET`/`POST /subfleets/{id}/hubs` | | | GET subfrota própria | subfrota da franquia | GET |
| `POST /hubs/{id}/scooters`, `POST /scooters/{id}/transfers`, `GET .../transfers` | | | | dentro da franquia (origem e destino) | GET |
| Indicadores do PR #37 | | | | franquia própria | sim (leitura) |

Notas:

- **O franqueado é o administrador da sua franquia** (decisão do benny, 7 Dez: como um franqueado de
  uma cadeia de restaurantes, que opera tudo no seu território dentro das regras da rede). Pode fazer
  tudo o que o gestor faz nas subfrotas da sua franquia (incluindo mudar horários) e lê as utilizações e
  os pagamentos dos residentes da franquia, porque é quem recebe os pagamentos. Não pode agir em nome
  de um residente (iniciar ou devolver utilizações).
- O franqueador só lê dentro das franquias (BR12: «vê a rede») e só escreve ao registar franquias.

## 6. Design

### 6.1 Dados (nova migração, próximo número livre)

Tabela `accounts`:

- `id`, `email` (único, guardado em minúsculas), `password_hash` (nulo até a conta ser ativada),
  `role` (`RESIDENT`, `MANAGER`, `FRANCHISEE`, `FRANCHISOR`), `created_at`.
- Âmbito, com uma restrição `CHECK` por papel: `resident_id` (RESIDENT), `subfleet_id` (MANAGER),
  `franchise_id` (FRANCHISEE), nenhum (FRANCHISOR).
- Ativação: `activation_token_hash` (SHA-256 do token, nunca o token em claro) e
  `activation_expires_at`. Ao ativar, o hash passa a nulo (uso único).

O residente continua na tabela `residents` (o email do residente passa a ser o da conta; a coluna
`residents.email` mantém-se para não mexer em US01/US06, e a adesão cria as duas linhas na mesma
transação).

Um gestor por subfrota e um franqueado por franquia (índices únicos parciais). Reconvidar o gestor
de uma subfrota que ainda não ativou a conta gera um link novo e invalida o anterior; se já ativou,
409.

**Contas de demonstração** (decisão minha, depois da revisão: o repositório é público, por isso
nenhuma password nem hash de password vai para o repositório). A migração cria as contas **sem
password**; um componente de arranque, só quando `alocar.demo.password` (variável `DEMO_PASSWORD`)
está definido, dá essa password às contas de demonstração que ainda não têm nenhuma. Sem a variável,
as contas ficam por ativar e ninguém entra com elas. Na VM a variável vem de um segredo do GitHub;
em desenvolvimento, do `.env`. Contas:

- franqueador da rede;
- franqueado de «Vale da Ria»;
- gestor da «Residencial Quinta das Acácias»;
- os três residentes existentes (Tiago, Rita, Hugo), com os emails que já têm.

A franquia «Porto Sereno» (V11) fica sem franqueado; o franqueador pode convidá-lo com o endpoint
de reconvite (6.2), o que também serve para a demonstração.

Todos os nomes e emails fictícios (AGENTS.md).

### 6.2 Backend

- Dependências: `spring-boot-starter-security`, `spring-boot-starter-oauth2-resource-server` (valida o
  JWT) e o `NimbusJwtEncoder` para o emitir; `spring-security-test` nos testes.
- JWT assinado com HS256 e a chave `alocar.security.jwt-secret` (variável `JWT_SECRET`). Sem valor
  por omissão em produção: a app não arranca sem a chave. Os testes usam uma chave fixa só de teste.
- Claims: `sub` = id da conta, `role`, e o id do âmbito (`residentId`, `subfleetId` ou
  `franchiseId`). Validade 8 h («proposta»).
- `POST /api/v1/auth/login` `{email, password}` → `200 {token, expiresAt, role, residentId|subfleetId|franchiseId}`.
  Email inexistente, conta por ativar ou password errada dão todos o mesmo **401** com a mesma
  mensagem (não revelar que emails existem).
- `GET /api/v1/me` → a conta do token (papel, email, âmbito, e nome da cidade/subfrota para o frontend).
- `POST /api/v1/activations` `{token, password}` → define a password; token inválido, usado ou
  expirado → 400/410 («proposta»: 410 Gone para expirado/usado, 404 para desconhecido).
- `POST /api/v1/franchises` (FRANCHISOR) `{city, holderEmail}` → `201 {franchise, activationLink}`.
  Cidade repetida ou email já usado → 409.
- `POST /api/v1/subfleets/{id}/manager` (FRANCHISEE da franquia) `{email}` → `201 {activationLink}`.
- `POST /api/v1/franchises/{id}/holder` (FRANCHISOR) `{email}` → `201 {activationLink}`: convida o
  franqueado de uma franquia que ainda não tem um ativo, ou gera um link novo se o anterior se perdeu
  ou expirou (decisão minha, depois da revisão: sem isto, uma franquia com o link perdido ficava sem
  dono, porque a cidade é única). Mesmas regras do reconvite do gestor: link novo invalida o anterior;
  conta já ativa → 409.
- `POST /api/v1/residents` passa a exigir `password`. Regras de password: 8 a 72 caracteres
  («proposta»; 72 é o limite do BCrypt).
- `POST /api/v1/uses` deixa de aceitar `residentId` no corpo: o residente vem do token. **É uma
  mudança de contrato** (docs, Cucumber e OpenAPI atualizados).
- `GET /api/v1/hubs` e `GET /api/v1/franchises` devolvem só o âmbito do token.
- Validade do link de ativação: 7 dias («proposta»). O link aponta para a página
  `/ativar?token=...` do frontend.

**Onde vive a autorização**

- `SecurityFilterChain`: lista de endpoints públicos; tudo o resto em `/api/v1/**` autenticado;
  respostas 401/403 em `application/problem+json` como o resto da API (`ApiExceptionHandler`).
- Papel e âmbito verificados nos controladores com `@PreAuthorize` a chamar um bean de âmbito, por
  exemplo `@PreAuthorize("@scope.canManageSubfleet(authentication, #subfleetId)")`. O bean carrega
  o dono do recurso quando o URL só traz `subfleetId`, `hubId`, `scooterId` ou `useId`.
- As listas (`GET /hubs`, `GET /franchises`) filtram no serviço a partir do âmbito do token.
- Recurso inexistente continua a dar 404 para quem tem o papel certo; para quem tem o papel errado, 403
  primeiro.

### 6.3 Frontend

- Página **Entrar** (`/entrar`): email + password; guarda o token (`localStorage`, «proposta») e o
  resultado de `/me`.
- Página **Ativar conta** (`/ativar?token=`): escolher password e confirmar; depois vai para Entrar.
- `request()` em `api.ts` junta `Authorization: Bearer <token>`; em 401 apaga o token e vai para
  Entrar; em 403 mostra «Sem permissão».
- Menu conforme o papel e botão **Sair**:
  - gestor: Hubs da sua subfrota, Horário do hub (só os seus hubs), link de adesão (US08);
  - franqueado: Frota da sua franquia (sem lista de franquias), tarifa, convidar gestor numa subfrota
    (mostra o link de ativação para copiar);
  - franqueador: lista de franquias e **Registar franquia** (mostra o link de ativação para copiar);
  - residente: só a lista de hubs da sua subfrota (não há outros ecrãs de residente).
- Rotas protegidas: sem token → Entrar.

### 6.4 Testes

- **Unitários**: emissão/validação do token; regras de password; bean de âmbito (cada papel, dentro e
  fora do âmbito); ativação (válida, expirada, usada).
- **Integração (`*IT`)**:
  - `AuthControllerIT`: login certo/errado/conta por ativar, `/me`, ativação.
  - `AccessControlIT`: para cada endpoint da matriz, sem token → 401, papel errado → 403, outro
    âmbito → 403, próprio → 2xx. Inclui pelo menos uma segunda franquia e subfrota criadas no teste.
  - ITs existentes passam a autenticar-se com um ajudante de teste que emite o token de uma conta
    de demonstração (sem mudar o que verificam).
- **Gherkin** (`@BR12`, `@US16`, `@US01`): login; residente não vê histórico de outro; franqueado não
  gere outra franquia; gestor só muda o horário do seu hub; franqueador regista franquia, o franqueado
  ativa a conta, convida o gestor, o gestor ativa e entra. Cenários existentes ganham um passo
  «Dado que estou autenticado como ...».
- **Frontend** (Vitest): Entrar, Ativar, envio do cabeçalho, redirecionamento em 401, menu por papel.
- `docs/traceability.md`: BR12, US16 (parcial) e US01 (password) atualizados.

### 6.5 Deploy

- `docker-compose.yml`: `JWT_SECRET: ${JWT_SECRET:?set JWT_SECRET in .env}` no backend.
- `cd.yml`: passa `secrets.JWT_SECRET` e falha cedo se faltar, como já faz com `DB_PASSWORD`.
- Igual para `DEMO_PASSWORD` (opcional: sem ele não há contas de demonstração utilizáveis).
- **Ação do benny**: criar os segredos `JWT_SECRET` (32+ bytes aleatórios) e `DEMO_PASSWORD` no
  ambiente `deti-vm` do GitHub antes do primeiro deploy com este trabalho.
- `docs/deployment.md`: segredos novos e emails das contas de demonstração (sem password).

## 7. Impacto noutros trabalhos

- PR #37 (US15) e #22 (Gherkin↔Xray): precisam de autenticação nos testes; ordem de merge proposta
  na secção 3.
- SCRUM-358 (k6): os scripts têm de fazer login primeiro e enviar o token.
- SCRUM-359 (E2E Playwright): os testes começam pelo login com uma conta de demonstração.
- Jira SCRUM-361: acrescentar aos critérios o franqueador, os links de ativação e a mudança em
  `POST /uses`.

## 8. Deixado para quem constrói

- Nomes exatos de classes, pacotes e DTOs; formato do corpo de erro 401/403 dentro do padrão já usado.
- Divisão em PRs: um PR de backend (login, contas, ativação, BR12, testes, deploy) primeiro; um PR de frontend (secção 6.3) a seguir.
- Como o ajudante de teste emite tokens (encoder com a chave de teste ou login real).
- Branch: as instruções do repositório pedem `SCRUM-361-...`; o PR leva SCRUM-361 no título e nos commits.
- Se o PR #37 entrar depois deste trabalho, quem o atualizar acrescenta a proteção aos endpoints de
  indicadores, seguindo a matriz (franqueado: franquia própria; franqueador: leitura).
- Textos da interface, dentro do PT-PT já usado.
