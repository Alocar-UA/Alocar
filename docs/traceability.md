# Rastreabilidade requisitos × testes

Liga as histórias e regras de negócio do Product Specs (secções 2.3 e 3.2) aos testes que as cobrem.
Atualizar no mesmo PR que adiciona ou altera um teste. Os cenários Gherkin têm as mesmas tags
(`@US03`, `@BR6`, …), por isso `grep -r "@BR6" backend/src/test/resources/features` encontra-os.

Cada método de teste JUnit tem `@Requirement("SCRUM-n")` (xray-junit-extensions) com a chave da história
que cobre, para o Xray ligar o Test à história quando o CI importa os resultados. A anotação vai no método:
a biblioteca não a lê na classe. Exceção: os testes de `OpenApiDocsIT` que não cobrem nenhuma história (o do esquema bearer cobre a SCRUM-361). Os cenários
Gherkin não levam `@Requirement`: o QA Manual (§2.3) prevê a etiqueta `@SCRUM-n` em cada cenário, ainda por fazer.

## Histórias

| História | Jira | Estado | Testes de aceitação (Gherkin) | Testes de integração |
| -------- | ---- | ------ | ----------------------------- | -------------------- |
| US01 Criar conta pelo link de adesão da residência (com a password de entrada, SCRUM-361) | SCRUM-89 | Feito (API + UI, ecrã `/aderir`) | `us01_criar_conta.feature` (5 cenários) | `ResidentControllerIT` (incl. `residentWhoSignsUpLogsInWithTheirPassword`, `passwordShorterThanThePolicyIsABadRequestWithItsMessage`, `aNamesakeOfADemoResidentWhoSignsUpIsNotADemoAccount`), `PasswordPolicyTest`, `SignUpRequestTest`; frontend: `JoinPage.test.tsx`, `api.test.ts` (`signUp`), `App.test.tsx` (`/aderir` com e sem sessão); E2E: `resident-signup.spec.ts` |
| US02 Ver trotinetes livres e horário do hub | SCRUM-90 | Feito (API) | — | `HubControllerIT.listHubsShowsOpeningHoursAndFreeScooters`, `UseControllerIT.hubListsItsScootersWithStatus` |
| US03 Levantar trotinete e pagar a duração | SCRUM-91 | Feito (API + UI, ecrã `/levantar`) | `us03_levantar_trotinete.feature` (6 cenários) | `UseControllerIT`, `TariffServiceTest` (`forHub`), `TariffControllerIT` (`GET /api/v1/hubs/{hubId}/tariff`: residente da subfrota 200, de outra subfrota 403, sem token 401, hub inexistente 404), `AccessControlIT`; frontend: `PickUpPage.test.tsx`, `format.test.ts`, `api.test.ts` (`fetchHubScooters`, `fetchHubTariff`, `startUse`), `App.test.tsx` (menu e rota `/levantar`); E2E: `pick-up.spec.ts` |
| US04 Devolver no hub e ver a coima | SCRUM-92 | Feito (API + UI, ecrã `/utilizacao`) | `us04_devolver_trotinete.feature` (5 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory`; frontend: `CurrentUsePage.test.tsx` (sem utilização ativa, detalhes, devolução sem atraso, atraso abaixo de 10 min, coima, recusa do servidor), `api.test.ts` (`fetchUses`, `returnScooter`), `PickUpPage.test.tsx` (link «Ver utilização em curso»), `App.test.tsx` (menu e rota `/utilizacao`); E2E: `return.spec.ts` |
| US06 Histórico de utilizações e pagamentos | SCRUM-94 | Feito (API + UI, ecrã `/historico`) | `us06_historico.feature` (3 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory`, `UseControllerIT.residentSeesTheDurationAndTheFineInThePayments`; frontend: `HistoryPage.test.tsx` (tabelas «Utilizações» e «Pagamentos» com cabeçalhos, estados «Em curso» / «Devolvida» com atraso e coima, «Utilização» / «Coima», «Pago» / «Recusado», vazios, pedidos em paralelo com o token, erros), `format.test.ts` (`formatDateTime`), `api.test.ts` (`fetchPayments`), `App.test.tsx` (menu e rota `/historico`); E2E: `history.spec.ts` |
| US09 Gestor define os dias e horas de funcionamento do hub | SCRUM-97 | Feito (API + UI) | `us09_horario_hub.feature` (8 cenários) | `HubControllerIT` (PUT `/api/v1/hubs/{id}/opening-hours`) |
| US10 Criar subfrota e gerar o link de adesão | SCRUM-98 | Feito (API) | `us10_criar_subfrota.feature` (7 cenários) | `SubfleetControllerIT`, `FranchiseeAccessIT` (BR12) |
| US11 Registar hubs e trotinetes e transferir trotinetes entre subfrotas | SCRUM-99 | Feito (API + UI) | `us11_gerir_frota.feature` (8 cenários) | `FleetControllerIT`, `FranchiseeAccessIT` (BR12) |
| US14 Definir a tarifa por minuto e a coima por atraso | SCRUM-102 | Feito (API) | `us14_definir_tarifa.feature` (5 cenários) | `TariffControllerIT`, `FranchiseeAccessIT` (BR12) |
| US16 Registar franquias e convidar o titular (parcial: só o registo mínimo e os convites, SCRUM-361) | SCRUM-361 | Parcial (API + UI) | `us16_registar_franquia.feature` (3 cenários) | `AccountInvitationControllerIT` (incl. `registeringAnExistingCityInAnotherCaseIsAConflict`, `reInvitingTheDemoManagerWithARealEmailMakesItAnOrdinaryAccount`), `AccountsMigrationIT.franchiseCityIsUniqueIgnoringCase`, `AccessControlIT`; frontend: `FranchisesPage.test.tsx`, `InviteManager.test.tsx`, `ActivationLink.test.tsx` |

## Testes end-to-end (Playwright, `e2e/`)

Correm no browser contra o `docker compose` (job `e2e` do CI). Cada teste tem `story('SCRUM-n')`,
que dá a etiqueta `@SCRUM-n` e a propriedade `requirements` usada pelo Xray para o ligar à história.

| História / regra | Jira | Testes E2E |
| ---------------- | ---- | ---------- |
| US01 Criar conta pelo link de adesão | SCRUM-89 | `resident-signup.spec.ts` (criar conta com o link, entrar e ver o menu do residente; link inexistente) |
| US02 Ver trotinetes livres e horário do hub | SCRUM-90 | `hubs.spec.ts`, `hub-hours.spec.ts` (o residente vê o horário novo) |
| US03 Levantar trotinete e pagar a duração | SCRUM-91 | `pick-up.spec.ts` (residente novo escolhe o hub e a trotinete, vê o total e a coima antes de pagar, paga e vê a confirmação; a trotinete deixa de estar livre) |
| US04 Devolver no hub e ver a coima | SCRUM-92 | `return.spec.ts` (residente novo levanta pela UI, segue «Ver utilização em curso», vê a utilização, devolve no hub e vê «Sem coima»; a página passa a não ter utilização em curso e a trotinete volta a estar livre). O caminho da coima só é testado no Vitest (`CurrentUsePage.test.tsx`) e no backend (`UseServiceTest.br8*`, `UseControllerIT`): o E2E não consegue adiantar o relógio do servidor |
| US06 Histórico de utilizações e pagamentos | SCRUM-94 | `history.spec.ts` (residente novo vê «Ainda não fez nenhuma utilização.» e «Ainda não tem pagamentos.»; levanta e devolve pela UI; vê a utilização «Devolvida» e o pagamento «Utilização» «Pago» de 1,50 €). Coimas e pagamentos recusados só no Vitest (`HistoryPage.test.tsx`) e no backend: o E2E não consegue adiantar o relógio do servidor nem recusar pagamentos na sandbox |
| US09 Horário do hub | SCRUM-97 | `hub-hours.spec.ts` (guardar dias e horas; pedir as horas sem «Aberto 24 horas») |
| US11 Registar hubs e trotinetes e transferir | SCRUM-99 | `fleet.spec.ts` (registar hub, adicionar trotinete, transferir e ver o histórico) |
| Login, ativação e BR12 (inclui US16 parcial) | SCRUM-361 | `login.spec.ts` (cada papel e o seu menu, password errada, rota protegida, «Sem permissão», Sair), `franchises.spec.ts` (registar franquia e ativar o titular), `manager.spec.ts` (convidar gestor e ativar) |
| Acessibilidade (WCAG 2 A/AA, axe) | SCRUM-359 | `a11y.spec.ts` (entrar, criar conta, hubs, levantar, utilização em curso, histórico, horário, frota, franquias) |

As histórias do residente com ecrã (US01, US03, US04 e US06) têm todas o seu teste E2E.

## Regras de negócio

| Regra | Resumo | Testes unitários | Aceitação / integração |
| ----- | ------ | ---------------- | ---------------------- |
| BR1 | Só se transferem trotinetes entre subfrotas da mesma franquia (cidade) | `HubTest.br1*`, `ScooterTransferTest.br1*`, `FleetServiceTest.br1*` | `@BR1` em US11, `FleetControllerIT.br1ScooterMovesToAnotherSubfleetOfTheCityAndTheTransferIsKept`; a recusa entre cidades é coberta por `FleetServiceTest.br1*` e pela verificação ao nível do serviço (`fleetService.transfer`) em `FleetControllerIT.transfersAreRefusedForAnotherCityAScooterNotAvailableTheSameHubOrAFullHub` (pela API essa transferência dá 403, ver BR12) |
| BR2 | Fica na subfrota do link de adesão (uma conta por email, uma subfrota) e só usa trotinetes dessa subfrota | `ResidentServiceTest.br2EmailAlreadyRegisteredIsRefused`, `ResidentServiceTest.br2ConcurrentSignUpWithTheSameEmailIsRefused`, `ResidentTest`, `SubfleetTest`, `UseServiceTest.br2ScooterOfAnotherSubfleetIsRefused` | `@BR2` em US01 e US03, `ResidentControllerIT.br2SecondAccountWithTheSameEmailIsRefused` |
| BR3 | Trotinete disponível, hub aberto num dia e hora de funcionamento (6:59 recusado, 7:00 aceite; dia fechado recusado) | `HubOpeningHoursTest.br3*`, `UseServiceTest.br3*` | `@BR3` em US03 e US09, `UseControllerIT.br3*` |
| BR4 | Paga duração × tarifa; duração entre o mínimo e o máximo | `TariffTest.br4*`, `UseServiceTest.br4DurationOutsideTheLimitsIsRefused`, `UseServiceTariffTest.br4*` | `@BR4` em US03 e US14 |
| BR5 | A utilização acaba antes de o hub fechar (22:00 + 60 aceite, 61 recusado); aberto 24 h só em alguns dias: não passa para um dia fechado | `HubOpeningHoursTest.br5*`, `UseServiceTest.br5UseMustEndBeforeTheHubCloses` | `@BR5` em US03 e US09 |
| BR6 | Uma utilização ativa por residente | `UseServiceTest.br6SecondActiveUseIsRefused` | `@BR6` em US03, `UseControllerIT.br6SecondActiveUseIsRefused` |
| BR7 | Devolução no hub de levantamento | `UseServiceTest.br7ReturnAtAnotherHubIsRefused` | `@BR7` em US04, `UseControllerIT.br7ReturnAtAnotherHubIsRefused` |
| BR8 | Sem coima abaixo de 10 min; coima por minuto a partir de 10 min, cobrada na devolução | `TariffTest.br8*`, `UseServiceTest.br8*`, `UseServiceTest.declinedFineEndsTheUseAndIsRecordedAsDeclined`, `UseServiceTest.paymentServiceOutageEndsTheUseAndRecordsTheFineAsOwed`, `UseServiceTariffTest.br8*` | `@BR8` em US04, US06 e US14 |
| BR9–BR11 | Telemetria, alerta de roubo, avarias | — | Por implementar |
| BR12 | Cada papel só vê e gere o seu âmbito: residente (os seus dados e os hubs da sua subfrota), gestor (a sua subfrota), franqueado (a sua franquia), franqueador (a rede, só leitura, e o registo de franquias). Sem token 401, fora do âmbito 403; a API está fechada por omissão | `AccessScopeTest`, `TokenIssuerTest` (incl. `decoderRefusesATokenOneSecondAfterItExpiresWithoutClockSkew`), `AccountTest.reInvitingADemoAccountToAnotherEmailMakesItAnOrdinaryAccount`, `DemoAccountsInitializerTest.aDemoAccountWithAPendingActivationLinkIsLeftAlone`, `AuthenticatedAccountTest`, `SecurityPropertiesTest`, `ProblemHandlersTest`, `AuthServiceTest`, `PasswordPolicyTest` | `br12_ambito_por_papel.feature` (4 cenários, um por papel), `@BR12` em US01, US09, US10, US11, US14 e US16, `AccessControlIT` (matriz completa: cada endpoint sem token 401, cada papel 403 nos endpoints que não pode usar, públicos sem token, caminho desconhecido em `/api` 401; a tarifa do hub, `GET /api/v1/hubs/{hubId}/tariff` (US03), é lida por todos os papéis com o hub no âmbito), `TariffControllerIT` (tarifa do hub: residente de outra subfrota 403), `AuthControllerIT` (incl. `loginWithAStaleBearerTokenStillLogsIn`, `otherPublicEndpointsWithAStaleBearerTokenReachTheirController`), `FranchiseeAccessIT`, `HubAccessIT`, `ResidentAccessIT`, `FleetControllerIT.transfersAreRefusedForAnotherCityAScooterNotAvailableTheSameHubOrAFullHub` (transferência para um hub de outra franquia: 403), `DemoAccountsInitializerIT`, `AccountRepositoryIT` (incl. `theDemoPasswordSkipsADemoAccountWithAPendingActivation`), `AccountsMigrationIT.residentDemoAccountsAreTheSeededEmailsNotTheirNames`, `OpenApiDocsIT.openApiDocumentDeclaresTheBearerScheme`; frontend (Vitest): `session.test.ts`, `api.test.ts` (cabeçalho Bearer, 401, 403), `LoginPage.test.tsx`, `ActivatePage.test.tsx`, `password.test.ts`, `App.test.tsx` (menus por papel, rotas protegidas, Sair) |

## Ainda em aberto

- BR7 com telemetria: hoje o residente indica o hub onde deixou a trotinete (no ecrã
  `/utilizacao` o botão «Devolver no <hub>» envia o hub do levantamento); falta confirmar com a
  localização enviada pelo simulador de frota, e a devolução fora do hub fica por testar até lá.
- Valores «proposta» em `application.properties` (`alocar.pricing.*`): 0,05 €/min, coima 0,20 € por
  minuto de atraso a partir de 10 min, duração entre 10 e 480 min. Confirmar com o grupo.
- US01: quem adere escolhe a password com que entra (15 a 64 caracteres, sem regras de composição,
  recusada se for comum; SCRUM-361). Códigos: link inexistente 404, link desativado 410, email já
  registado 409 (BR2).
- BR12 / login (SCRUM-361): toda a API pede um token JWT (`Authorization: Bearer ...`), exceto o
  login, a ativação, a adesão, `/actuator/health` e a documentação OpenAPI; um caminho desconhecido em
  `/api` também dá 401 e qualquer outro caminho é recusado. A matriz de acesso está na spec
  (`docs/superpowers/specs/2026-12-07-login-br12-design.md`, §5). No frontend há as páginas Entrar
  (`/entrar`), Ativar conta (`/ativar?token=`) e Criar conta (`/aderir?token=`, US01) e, para o residente, Levantar (`/levantar`, US03), Utilização em curso (`/utilizacao`, US04) e Histórico (`/historico`, US06), o token fica em `sessionStorage` e o menu depende do
  papel. O ecrã do franqueado para a tarifa (US14) e o do link de adesão (US08) ainda não existem; o residente vê a tarifa do hub antes de levantar (`GET /api/v1/hubs/{hubId}/tariff`, mesmo âmbito que as trotinetes do hub). US16 está só em parte: o franqueador regista
  a franquia e convida o titular; falta o resto da história (por exemplo, editar ou desativar franquias).
  Desvio conhecido: a validação do corpo (`@Valid`) corre antes do `@PreAuthorize`, por isso quem não
  tem permissão e envia um corpo inválido recebe 400 em vez de 403 (não revela dados do recurso).
  Contas: só as seis contas de demonstração documentadas (`demo = true` na V13; os residentes pelo
  email do seed, não pelo nome) recebem `DEMO_PASSWORD`, e só enquanto não têm password nem link de
  ativação pendente: mudar `DEMO_PASSWORD` depois não tem efeito (para o rodar, limpar esses hashes).
  Uma conta de demonstração convidada de novo para outro email deixa de o ser. Lacuna conhecida: os
  residentes não-demo que já existiam antes deste deploy ficam com conta sem password e sem nenhum
  caminho de ativação, até haver recuperação de password (os dados da VM são sintéticos).
  Nos endpoints públicos o cabeçalho `Authorization` é ignorado (um token antigo não dá 401). O nome
  da cidade da franquia é único sem distinguir maiúsculas (V14; 409 `CITY_TAKEN`). Os tokens expiram
  sem tolerância de relógio. `/actuator/info` não está exposto.
  Ativações ou convites concorrentes da mesma conta não se sobrepõem (`@Version`): a ativação que
  perde dá 410 (link inválido) e o convite que perde dá 409 `ACCOUNT_CHANGED`.
- US09: o horário é um conjunto de dias da semana com uma só janela de horas, igual em todos, em
  blocos de 15 min (sem horas: aberto 24 h nesses dias; os 7 dias sem horas: sempre aberto). Não há
  janelas que atravessem a meia-noite. Um horário inválido dá 400. Ao mudar o horário, as utilizações
  em curso no hub não são afetadas, mas ficam com `hubClosesBeforeExpectedEnd` se o hub fechar antes
  do fim previsto (só na API; ainda não há UI de residente). Sem autenticação: o âmbito do gestor
  (BR12) fica para a história de autenticação. A página do gestor só envia um horário sem horas com
  «Aberto 24 horas» marcado. A mudança de horário bloqueia a linha do hub, por isso duas mudanças em
  simultâneo deixam os avisos certos para o horário gravado em último lugar. Fica por resolver um caso
  raro: um levantamento que começa exatamente enquanto o horário muda é validado com o horário anterior
  e pode ficar sem aviso (fechá-lo obrigaria o `UseService.start` a ler o hub com um bloqueio partilhado).
- US10: a franquia existe na base de dados (V8, com a franquia de seed «Vale da Ria») mas ainda não se
  regista pela API (US16). Gerar um link novo substitui o anterior (o antigo passa a dar 404) e volta a
  abrir a adesão; desativar é idempotente e não afeta quem já aderiu. O nome da subfrota é único dentro
  da franquia (409 com `rule` = `SUBFLEET_NAME_TAKEN`), com até 100 caracteres. O token do link só é
  devolvido ao criar a subfrota, ao gerar um link novo e, com o link ativo, no `GET /subfleets/{id}` do
  gestor dessa subfrota e do franqueado (US08); nunca nas listas nem ao franqueador. Gerar e desativar o
  link leem a subfrota com bloqueio da linha, para dois pedidos ao mesmo tempo não perderem uma das
  alterações. BR12: só o franqueado da franquia cria subfrotas e gere os links (403 fora dela); o
  franqueador só lê e o gestor só lê a sua subfrota. Por decidir com o PO: nomes que só diferem em
  maiúsculas («Residência Central» e «RESIDÊNCIA CENTRAL») contam como duas subfrotas.
- US11: o nome do hub é único dentro da franquia, sem distinguir maiúsculas (409 `HUB_NAME_TAKEN`; a
  V11 tira a unicidade em toda a rede; não há restrição na base de dados que a substitua, porque a franquia está a dois joins: depende do bloqueio da franquia no registo, por isso seeds ou inserções manuais podem repetir um nome). A capacidade vai de 0 a 50 (400 fora disso). Um hub novo fica sempre aberto até o gestor definir o horário (US09). A capacidade conta
  todas as trotinetes do hub, em qualquer estado (409 `HUB_FULL`). O código da trotinete é gerado
  (`TR-007`, `TR-008`, …, sequência `scooter_code_seq`). Só se transferem trotinetes disponíveis (409
  `SCOOTER_NOT_AVAILABLE`, também quando um levantamento ou outra transferência mudou a trotinete
  entretanto), para outro hub (409 `SAME_HUB`) da mesma franquia (o serviço recusa com 409 `BR1`, mas
  pela API a BR12 já recusa antes com 403, porque a trotinete e o hub de destino têm de ser da franquia
  do franqueado); cada
  transferência fica em `scooter_transfers`. O hub de destino é bloqueado, por isso duas transferências
  para o último lugar não passam as duas. O seed da V11 junta «Condomínio Jardim do Rio» a Vale da Ria e
  a franquia «Porto Sereno» com «Residência Farol Azul», sem hubs. Não há edição nem remoção de hubs ou
  trotinetes. BR12: só o franqueado da franquia regista hubs e trotinetes e transfere; o franqueador
  só lê (frota da franquia e histórico de transferências).
- US14: cada franquia pode definir a tarifa por minuto e a coima por minuto de atraso
  (`PUT /api/v1/franchises/{id}/tariff`, em cêntimos inteiros, de 0 a 10000 «proposta»); sem valores próprios usa os
  de `alocar.pricing.*`. O limiar de 10 min (BR8) e os limites de duração são iguais em todas. Uma utilização já
  começada mantém a coima que tinha no início («proposta»). BR12 (critério «Só altera a sua franquia»): só o
  franqueado da franquia muda a tarifa (403 para os outros); o franqueador só a lê.
- Pagamento: `SandboxPaymentGateway` aprova tudo. Desde a US06 cada cobrança fica em `payments`
  (duração paga no levantamento e coima cobrada na devolução); uma coima recusada termina na mesma a
  utilização e fica registada como `DECLINED` (em dívida); o mesmo se o serviço de pagamentos falhar. Falta decidir com o grupo o que acontece a
  quem tem coimas em dívida (por exemplo, impedir nova utilização).
