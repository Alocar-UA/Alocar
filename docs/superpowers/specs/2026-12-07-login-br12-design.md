# Design: login e acesso por papel (BR12)

- Data: 7 Dez 2026
- Jira: [SCRUM-361](https://ua-tqs-project.atlassian.net/browse/SCRUM-361) (épico SCRUM-83 «Adesão e contas"), sprint I4
- Inclui a parte mínima da US16 (SCRUM-104: o franqueador regista uma franquia e o seu titular)
- Estado: aprovado pelo benny (7 Dez)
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
- Passwords guardadas só como hash BCrypt (custo 10) e validadas segundo o NIST (secção 6.2).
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
| `GET /franchises/{id}/indicators` (US15, PR #37) | | | | franquia própria | sim (leitura) |

Notas:

- **O franqueado é o administrador da sua franquia** (decisão do benny, 7 Dez: como um franqueado de
  uma cadeia de restaurantes, que opera tudo no seu território dentro das regras da rede). Pode fazer
  tudo o que o gestor faz nas subfrotas da sua franquia (incluindo mudar horários) e lê as utilizações e
  os pagamentos dos residentes da franquia, porque é quem recebe os pagamentos. Não pode agir em nome
  de um residente (iniciar ou devolver utilizações).
- O franqueador só lê dentro das franquias (BR12: «vê a rede») e só escreve ao registar franquias.
  «Ver a rede» é ver dados agregados (franquias, subfrotas, hubs, trotinetes e indicadores), nunca os
  dados individuais dos residentes: não lê `GET /uses/{id}` nem `GET /residents/{id}/uses` ou
  `/payments` (decisão do benny, 8 Dez 2026; minimização de dados pessoais). Esses dados ficam com quem
  opera a franquia.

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

- Dependências: `spring-boot-starter-security-oauth2-resource-server` (valida o JWT; no Spring Boot 4
  o antigo `spring-boot-starter-oauth2-resource-server` está deprecado a favor deste [S9]) e o
  `NimbusJwtEncoder` para o emitir; `spring-boot-starter-security-test` nos testes.
- JWT assinado com HS256 e a chave `alocar.security.jwt-secret` (variável `JWT_SECRET`), com **pelo
  menos 256 bits aleatórios** (RFC 7518 §3.2 «MUST» [S5]; OWASP [S6]); a app recusa arrancar com uma
  chave mais curta ou sem chave. Os testes usam uma chave fixa só de teste.
- Claims: `sub` = id da conta, `role`, e o id do âmbito (`residentId`, `subfleetId` ou
  `franchiseId`). **Validade 8 h**, sem renovação: dentro do NIST para AAL1 (reautenticação no máximo
  a cada 30 dias [S2]) e no intervalo de 4 a 8 h que a OWASP dá como exemplo para um dia de trabalho
  [S7]. Sem timeout de inatividade (o NIST não o exige em AAL1 [S2]).
- `POST /api/v1/auth/login` `{email, password}` → `200 {token, expiresAt, role, residentId|subfleetId|franchiseId}`.
  Email inexistente, conta por ativar ou password errada dão todos o mesmo **401** com a mesma
  mensagem genérica, «Email ou password inválidos» (OWASP [S3]).
- `GET /api/v1/me` → a conta do token (papel, email, âmbito, e nome da cidade/subfrota para o frontend).
- `POST /api/v1/activations` `{token, password}` → define a password. Token desconhecido, usado ou
  expirado → a mesma resposta **410** (sugestão nossa, igual ao link de adesão desativado que já
  devolve 410; a OWASP não define o código [S8]).
- `POST /api/v1/franchises` (FRANCHISOR) `{city, holderEmail}` → `201 {franchise, activationLink}`.
  Cidade repetida ou email já usado → 409.
- `POST /api/v1/subfleets/{id}/manager` (FRANCHISEE da franquia) `{email}` → `201 {activationLink}`.
- `POST /api/v1/franchises/{id}/holder` (FRANCHISOR) `{email}` → `201 {activationLink}`: convida o
  franqueado de uma franquia que ainda não tem um ativo, ou gera um link novo se o anterior se perdeu
  ou expirou (decisão minha, depois da revisão: sem isto, uma franquia com o link perdido ficava sem
  dono, porque a cidade é única). Mesmas regras do reconvite do gestor: link novo invalida o anterior;
  conta já ativa → 409.
- `POST /api/v1/residents` passa a exigir `password`.
- **Regras de password** (adesão e ativação), segundo NIST SP 800-63B rev. 4 [S1] e OWASP [S3][S4]:
  - **15 a 64 caracteres**, contando cada code point Unicode como um caractere. 15 é o mínimo do NIST
    quando a password é o único fator (é o nosso caso); 64 é o máximo que o NIST e a OWASP mandam
    aceitar, no mínimo.
  - **No máximo 72 bytes em UTF-8**: o BCrypt só usa 72 bytes e o Spring Security lança erro acima
    disso [S4][S9]. Uma password com acentos pode ter menos de 64 caracteres e mais de 72 bytes: é
    recusada com 400 e mensagem clara, nunca cortada (o NIST proíbe truncar [S1]).
  - **Sem regras de composição** (maiúsculas, símbolos): o NIST proíbe-as [S1].
  - **Lista de passwords comuns**: a password é comparada, inteira e sem distinguir maiúsculas,
    com uma lista local de passwords comuns ou expostas; se estiver na lista, é recusada com o motivo
    (NIST «SHALL» [S1]). A lista é um ficheiro de recursos (sem chamadas a serviços externos); qual
    lista usar fica para quem constrói, desde que a licença o permita.
- `POST /api/v1/uses` deixa de aceitar `residentId` no corpo: o residente vem do token. **É uma
  mudança de contrato** (docs, Cucumber e OpenAPI atualizados).
- `GET /api/v1/hubs` e `GET /api/v1/franchises` devolvem só o âmbito do token.
- **Link de ativação**: uso único, gerado com `SecureRandom` (32 bytes), guardado só como hash, válido
  **24 horas**. A OWASP pede uso único, gerador seguro e validade «adequada» sem dar número [S8]; as 24 h
  vêm, por analogia, do NIST para códigos de registo enviados por email [S10]. Se expirar, gera-se outro
  com o reconvite. O link aponta para a página `/ativar?token=...` do frontend.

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

- Página **Entrar** (`/entrar`): email + password; guarda o token e o resultado de `/me` em
  **`sessionStorage`** (fechar o separador termina a sessão). A OWASP diz para não guardar
  identificadores de sessão em `localStorage` e para usar `sessionStorage` quando não é preciso
  persistir [S11]. Só um cookie `HttpOnly` tiraria o token do alcance do JavaScript, mas obriga a
  proteção CSRF; fica como evolução.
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

- **Unitários**: emissão/validação do token; regras de password com valores-limite (14/15 e 64/65 caracteres, 72/73 bytes, password da lista); bean de âmbito (cada papel, dentro e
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

## 9. Fontes dos valores (verificadas a 7 Dez 2026)

«Oficial» = o que a fonte diz; o resto do documento marca o que é sugestão nossa.

- [S1] NIST SP 800-63B rev. 4, Authenticators (passwords): mínimo 15 caracteres se for o único fator
  (8 com MFA), aceitar pelo menos 64, code point = 1 caractere, sem regras de composição, lista de
  bloqueio obrigatória, não truncar. https://pages.nist.gov/800-63-4/sp800-63b/authenticators/
- [S2] NIST SP 800-63B rev. 4, AAL: AAL1 reautenticação no máximo a cada 30 dias, inatividade opcional;
  AAL2 24 h e 1 h. https://pages.nist.gov/800-63-4/sp800-63b/aal
- [S3] OWASP Authentication Cheat Sheet: mensagem de erro genérica no login; sem MFA, menos de 15
  caracteres é fraco; máximo de pelo menos 64; bloquear passwords comuns e expostas.
  https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html
- [S4] OWASP Password Storage Cheat Sheet: BCrypt com fator de trabalho mínimo 10; limitar a 72 bytes.
  https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
  (O `BCryptPasswordEncoder` do Spring Security 7.2 usa 10 por omissão; confirmado no código-fonte.)
- [S5] RFC 7518 §3.2: chave HS256 com pelo menos 256 bits («MUST»). https://www.rfc-editor.org/rfc/rfc7518#section-3.2
- [S6] OWASP JSON Web Token Cheat Sheet: segredo com pelo menos o tamanho da saída (256 bits) e 160 bits
  de entropia; validade curta. https://cheatsheetseries.owasp.org/cheatsheets/JSON_Web_Token_Cheat_Sheet.html
- [S7] OWASP Session Management Cheat Sheet: timeout absoluto de 4 a 8 h como exemplo para uma aplicação
  usada durante o dia de trabalho. https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html
- [S8] OWASP Forgot Password Cheat Sheet: tokens de uso único, gerador seguro, validade «adequada»
  (sem número), guardados de forma segura. https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html
- [S9] Spring: CVE-2025-22228 (BCrypt passa a recusar mais de 72 bytes; no 7.2,
  `IllegalArgumentException("password cannot be more than 72 bytes")`), https://spring.io/security/cve-2025-22228 ;
  POM do `spring-boot-starter-oauth2-resource-server` 4.1.2: «deprecated in favor of
  spring-boot-starter-security-oauth2-resource-server» (Maven Central).
- [S10] NIST SP 800-63A (rev. 3, recursos de implementação), códigos de registo: 24 h por email,
  10 min por telefone, 10 dias por correio. https://pages.nist.gov/800-63-3-Implementation-Resources/63A/enrollment
- [S11] OWASP HTML5 Security Cheat Sheet: não guardar identificadores de sessão em `localStorage`; usar
  `sessionStorage` se não for preciso persistir. https://cheatsheetseries.owasp.org/cheatsheets/HTML5_Security_Cheat_Sheet.html
