# Rastreabilidade requisitos × testes

Liga as histórias e regras de negócio do Product Specs (secções 2.3 e 3.2) aos testes que as cobrem.
Atualizar no mesmo PR que adiciona ou altera um teste. Os cenários Gherkin têm as mesmas tags
(`@US03`, `@BR6`, …), por isso `grep -r "@BR6" backend/src/test/resources/features` encontra-os.

Cada método de teste JUnit tem `@Requirement("SCRUM-n")` (xray-junit-extensions) com a chave da história
que cobre, para o Xray ligar o Test à história quando o CI importa os resultados. A anotação vai no método:
a biblioteca não a lê na classe. Só se põem chaves de Stories: o Xray recusa a importação inteira se
`@Requirement` nomear uma Task («is not a requirement»). Por isso os testes que só cobrem a Task
SCRUM-361 (login, tokens, matriz de acesso, contas de demonstração, ativação) não têm `@Requirement`;
os testes de âmbito BR12 de um endpoint apontam para a Story desse endpoint (ex.: horário → SCRUM-97).
Exceção: os testes de `OpenApiDocsIT`, que não cobrem nenhuma história. Os cenários
Gherkin não levam `@Requirement`: cada cenário tem a etiqueta `@SCRUM-n` da sua história (QA Manual §2.3) e a
funcionalidade tem `@REQ_SCRUM-n`, que é a etiqueta que o Xray documenta para criar a ligação à história.
Duas exceções, pela regra de só ligar às histórias: o `br12_ambito_por_papel.feature` não tem etiqueta de
história, porque prova o login (tarefa SCRUM-361); o `scrum362_telemetria.feature` não tem `@REQ_SCRUM-n`,
porque os seus cenários são de duas histórias (BR9 do mapa, `@SCRUM-100`; BR11 da avaria, `@SCRUM-101`).

Os cenários ainda chegam ao Xray pelo import JUnit, como Tests Generic. A sincronização dos `.feature` como
Tests Cucumber, a etiqueta `@TEST_SCRUM-n` e a importação do `cucumber.json` (QA Manual §2.3) ficam para a
SCRUM-745: o Xray recusa atualizar como Cucumber os Tests Generic que já existem.

## Histórias

| História | Jira | Estado | Testes de aceitação (Gherkin) | Testes de integração |
| -------- | ---- | ------ | ----------------------------- | -------------------- |
| US01 Criar conta pelo link de adesão da residência (com a password de entrada, SCRUM-361) | SCRUM-89 | Feito (API + UI, ecrã `/aderir`) | `us01_criar_conta.feature` (5 cenários) | `ResidentControllerIT` (incl. `residentWhoSignsUpLogsInWithTheirPassword`, `passwordShorterThanThePolicyIsABadRequestWithItsMessage`, `aNamesakeOfADemoResidentWhoSignsUpIsNotADemoAccount`), `PasswordPolicyTest`, `SignUpRequestTest`; frontend: `JoinPage.test.tsx`, `api.test.ts` (`signUp`), `App.test.tsx` (`/aderir` com e sem sessão); E2E: `resident-signup.spec.ts` |
| US02 Ver trotinetes livres e horário do hub | SCRUM-90 | Feito (API + UI, ecrãs `/` e `/levantar`) | — | `HubControllerIT.listHubsShowsOpeningHoursAndFreeScooters`, `UseControllerIT.hubListsItsScootersWithStatus` |
| US03 Levantar trotinete e pagar a duração | SCRUM-91 | Feito (API + UI, ecrã `/levantar`) | `us03_levantar_trotinete.feature` (6 cenários) | `UseControllerIT`, `ConcurrentPickUpIT` (SCRUM-1150: dois levantamentos ao mesmo tempo), `TariffServiceTest` (`forHub`), `TariffControllerIT` (`GET /api/v1/hubs/{hubId}/tariff`: residente da subfrota 200, de outra subfrota 403, sem token 401, hub inexistente 404), `AccessControlIT`; frontend: `PickUpPage.test.tsx`, `format.test.ts`, `api.test.ts` (`fetchHubScooters`, `fetchHubTariff`, `startUse`), `App.test.tsx` (menu e rota `/levantar`); E2E: `pick-up.spec.ts` |
| US04 Devolver no hub e ver a coima | SCRUM-92 | Feito (API + UI, ecrã `/utilizacao`) | `us04_devolver_trotinete.feature` (12 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory`; devolução pela tranca: `UseSignalTest`, `DockingServiceTest`, `MqttTelemetryIT.lockingTheScooterBackAtItsHubEndsTheUse`; transferida e levantada logo a seguir: `FleetControllerIT.aLateReadingFromTheOldHubIsNotTakenForTheNewOne`; sem sinal: `LostSignalJobTest`, `FleetSignalTest`, `DockingServiceTest.withoutSignalTheUseEndsAndTheFranchiseeGetsATicketForTheScooter`; frontend: `CurrentUsePage.test.tsx` (sem utilização ativa, detalhes, trancar para terminar e nenhum botão, fim sem atraso, atraso abaixo de 10 min, coima, fim por falta de sinal), `HistoryPage.test.tsx` («Terminada sem sinal»), `api.test.ts` (`fetchUses`), `PickUpPage.test.tsx` (link «Ver utilização em curso»), `App.test.tsx` (menu e rota `/utilizacao`); E2E: `return.spec.ts` |
| US05 Ser avisado antes de acabar o tempo escolhido | SCRUM-93 | Feito (API + UI, avisos no ecrã `/utilizacao`) | `us05_aviso_fim.feature` (4 cenários) | `UseControllerIT.us05ResidentIsWarnedTenMinutesBeforeTheEndAndWhenLate`; frontend: `CurrentUsePage.test.tsx` (avisos `ENDS_SOON`, `LATE` e hub a fechar; atualização de 5 em 5 s) |
| US06 Histórico de utilizações e pagamentos | SCRUM-94 | Feito (API + UI, ecrã `/historico`) | `us06_historico.feature` (3 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory`, `UseControllerIT.residentSeesTheDurationAndTheFineInThePayments`; frontend: `HistoryPage.test.tsx` (coima por perda da US12 «Reembolsado» / «Perdoado», tabelas «Utilizações» e «Pagamentos» com cabeçalhos, estados «Em curso» / «Devolvida» com atraso e coima, «Utilização» / «Coima», «Pago» / «Recusado», vazios, pedidos em paralelo com o token, erros), `format.test.ts` (`formatDateTime`), `api.test.ts` (`fetchPayments`), `App.test.tsx` (menu e rota `/historico`); E2E: `history.spec.ts` |
| US07 Reportar uma avaria | SCRUM-95 | Feito (API + UI, ecrã `/avaria`, SCRUM-1149) | `us07_reportar_avaria.feature` (4 cenários) | `FaultControllerIT`; frontend: `ReportFaultPage.test.tsx` (só trotinetes disponíveis, confirmação, descrição em branco, recusa do servidor), `App.test.tsx` (menu e BR12) |
| US08 Ter o link de adesão da minha residência | SCRUM-96 | Feito (API + UI) | `us08_link_adesao.feature` (4 cenários, um `@BR12`); UI: `JoinLinkPage.test.tsx`, `App.test.tsx` | `FranchiseeAccessIT.managerReadsTheirSubfleetWithTheJoinLink`, `SubfleetControllerIT` (o token só ao gestor e ao franqueado; API da SCRUM-361) |
| US09 Gestor define os dias e horas de funcionamento do hub | SCRUM-97 | Feito (API + UI) | `us09_horario_hub.feature` (8 cenários) | `HubControllerIT` (PUT `/api/v1/hubs/{id}/opening-hours`) |
| US10 Criar subfrota e gerar o link de adesão | SCRUM-98 | Feito (API + UI, ecrã `/franqueado/frota`, SCRUM-1148) | `us10_criar_subfrota.feature` (7 cenários) | `SubfleetControllerIT`, `FranchiseeAccessIT` (BR12); frontend: `FleetPage.test.tsx` (primeira subfrota de uma franquia nova, nome recusado, ver, gerar e desativar o link), `App.test.tsx` |
| US11 Registar hubs e trotinetes e transferir trotinetes entre subfrotas | SCRUM-99 | Feito (API + UI) | `us11_gerir_frota.feature` (8 cenários) | `FleetControllerIT`, `FranchiseeAccessIT` (BR12) |
| US12 Mapa das trotinetes em tempo real e alertas | SCRUM-100 | Feito (API + UI, ecrãs `/franqueado/mapa` e `/gestor/mapa`) | `us12_mapa_alertas.feature` (22 cenários) | `LiveMapControllerIT` (mapa, alertas, ações, percurso, trotinete não devolvida; BR12: gestor, franqueador, franqueado de outra cidade e residente), `AlertPersistenceIT`, `LostUsePersistenceIT`, `FleetControllerIT.aHubIsRegisteredWithItsPlaceOnTheMap`, `FleetControllerIT.theHubListShowsWhereEachHubIs`, `FleetControllerIT.aRetiredScooterNoLongerTakesAPlaceAtItsHub`, `MqttTelemetryIT.slo4APossibleTheftIsInTheFranchiseesAlertsWithin10SecondsOfTheMessage` (SLO4), `PrometheusEndpointIT.alertDetectionHasTheSlo4Bucket`, `AccessControlIT` (BR12); frontend: `MapPage.test.tsx`, `FleetPage.test.tsx` (coordenadas do hub, estados novos), `App.test.tsx`; E2E: `live-map.spec.ts` |
| US13 Abrir ticket de manutenção a partir das avarias | SCRUM-101 | Feito (API + UI) | `us13_ticket_manutencao.feature` (7 cenários) | `MaintenanceControllerIT` (incl. BR12: gestor, franqueador, franqueado de outra cidade e residente), `FaultControllerIT.residentReportsAFaultAndTheScooterGoesToMaintenance` (`Location` e prazo), `AccessControlIT` (BR12); frontend: `MaintenancePage.test.tsx`, `App.test.tsx` |
| US14 Definir a tarifa por minuto e a coima por atraso | SCRUM-102 | Feito (API + UI, ecrã `/franqueado/tarifa`) | `us14_definir_tarifa.feature` (5 cenários) | `TariffControllerIT`, `FranchiseeAccessIT` (BR12); frontend: `TariffPage.test.tsx`, `App.test.tsx` (menu e BR12); E2E: `tariff.spec.ts`, `a11y.spec.ts` (axe no ecrã) |
| US16 Registar uma franquia para uma cidade e o seu titular (API e convites da SCRUM-361) | SCRUM-104 | Feito (API + UI) | `us16_registar_franquia.feature` (6 cenários) | `AccountInvitationControllerIT` (incl. `registeringAnExistingCityInAnotherCaseIsAConflict`, `reInvitingTheDemoManagerWithARealEmailMakesItAnOrdinaryAccount`), `AccountsMigrationIT.franchiseCityIsUniqueIgnoringCase`, `AccessControlIT`; frontend: `FranchisesPage.test.tsx` (incl. voltar a convidar o titular, SCRUM-1157), `InviteManager.test.tsx`, `ActivationLink.test.tsx` |
| US15 Ver a utilização e a receita por subfrota | SCRUM-103 | Feito (API + UI) | `us15_indicadores.feature` (6 cenários) | `IndicatorsControllerIT`, `AccessControlIT` (BR12, incl. `franchiseeOfTheFranchiseAndFranchisorReadTheIndicators`); frontend: `IndicatorsPage.test.tsx` |
| US17 Comparar a utilização entre franquias | SCRUM-105 | Feito (API + UI, ecrã `/franqueador/rede`) | `us17_comparar_franquias.feature` (2 cenários, um `@BR12`) | `IndicatorsControllerIT` (rede: uma linha por franquia, com e sem subfrotas, dentro e fora do período; mês corrente sem datas; período ao contrário 400), `AccessControlIT` (BR12: só o franqueador, incl. `franchisorReadsTheIndicatorsOfTheNetwork`), `IndicatorsServiceTest`, `FranchiseTotalsTest`; frontend: `NetworkPage.test.tsx`, `format.test.ts`, `App.test.tsx` (menu «Rede» e BR12); E2E: `network.spec.ts` |

## Testes end-to-end (Playwright, `e2e/`)

Correm no browser contra o staging da VM (job «e2e on staging» do workflow `staging.yml`). Cada teste que comprova uma Story tem
`story('SCRUM-n')`, que dá a etiqueta `@SCRUM-n` e a propriedade `requirements` usada pelo Xray para o
ligar à Story. Os que só pertencem a uma Task (login SCRUM-361, axe SCRUM-359, aspeto visual SCRUM-1113) têm `task('SCRUM-n')`:
só a etiqueta, porque o Xray recusa Tasks como requisito.

| História / regra | Jira | Testes E2E |
| ---------------- | ---- | ---------- |
| US01 Criar conta pelo link de adesão | SCRUM-89 | `resident-signup.spec.ts` (criar conta com o link, entrar e ver o menu do residente; link inexistente) |
| US02 Ver trotinetes livres e horário do hub | SCRUM-90 | `hubs.spec.ts`, `hub-hours.spec.ts` (o residente vê o horário novo) |
| US03 Levantar trotinete e pagar a duração | SCRUM-91 | `pick-up.spec.ts` (residente novo escolhe o hub e a trotinete, vê o total e a coima antes de pagar, paga e vê a confirmação; a trotinete deixa de estar livre) |
| US04 Devolver no hub e ver a coima | SCRUM-92 | `return.spec.ts` (residente novo levanta pela UI, segue «Ver utilização em curso», vê a utilização e nenhum botão para devolver; o simulador faz a viagem e tranca a trotinete no hub, e a página diz «Sem coima» e passa a não ter utilização em curso; a trotinete volta a estar livre. Com leituras publicadas pelo teste, trancada noutro hub a utilização continua, e no hub dela termina). O fim por falta de sinal só é testado no backend e no Vitest, porque demora 5 min. O caminho da coima só é testado no Vitest (`CurrentUsePage.test.tsx`) e no backend (`UseServiceTest.br8*`, `UseControllerIT`): o E2E não consegue adiantar o relógio do servidor |
| US06 Histórico de utilizações e pagamentos | SCRUM-94 | `history.spec.ts` (residente novo vê «Ainda não fez nenhuma utilização.» e «Ainda não tem pagamentos.»; levanta e devolve pela UI; vê a utilização «Devolvida» e o pagamento «Utilização» «Pago» de 1,50 €). Coimas e pagamentos recusados só no Vitest (`HistoryPage.test.tsx`) e no backend: o E2E não consegue adiantar o relógio do servidor nem recusar pagamentos na sandbox |
| US07 Reportar uma avaria | SCRUM-95 | `report-fault.spec.ts` (residente novo reporta a avaria da trotinete do seu hub, vê a confirmação e deixa de a poder levantar); axe do ecrã em `a11y.spec.ts` |
| US09 Horário do hub | SCRUM-97 | `hub-hours.spec.ts` (guardar dias e horas; pedir as horas sem «Aberto 24 horas») |
| US10 Criar subfrota e gerar o link de adesão | SCRUM-98 | `subfleet.spec.ts` (o titular de uma franquia nova cria a primeira subfrota e regista um hub; o link substituído é recusado, um residente adere com o novo, e o link desativado é recusado) |
| US11 Registar hubs e trotinetes e transferir | SCRUM-99 | `fleet.spec.ts` (registar hub, adicionar trotinete, transferir e ver o histórico) |
| US12 Mapa e alertas | SCRUM-100 | `live-map.spec.ts` (leituras publicadas no broker MQTT: possível roubo com percurso e «Recuperada»; possível roubo com avaria, que ao recuperar fica em manutenção; excesso de velocidade com «Abrir ticket»; o gestor só lê; axe do mapa) |
| US16 Voltar a convidar o titular de uma franquia (SCRUM-1157) | SCRUM-104 | `franchises.spec.ts` (o franqueador corrige o email do titular; o primeiro link deixa de funcionar, o titular ativa a conta com o novo e entra; com a conta ativa, novo convite é recusado); axe do ecrã em `a11y.spec.ts` |
| Login, ativação e BR12 (inclui US16) | SCRUM-361 | `login.spec.ts` (cada papel e o seu menu, password errada, rota protegida, «Sem permissão», Sair), `franchises.spec.ts` (registar franquia e ativar o titular), `manager.spec.ts` (convidar gestor e ativar) |
| Acessibilidade (WCAG 2 A/AA, axe) | SCRUM-359 | `a11y.spec.ts` (entrar, criar conta, hubs, levantar, utilização em curso, reportar avaria, histórico, horário, frota, franquias) |
| Aspeto visual: folha de estilos, cabeçalho e telemóvel | SCRUM-1113 | `layout.spec.ts` (num telemóvel de 375 px, entrar, hubs, levantar, utilização em curso, reportar avaria e histórico não alargam a página), `a11y.spec.ts` (axe, incluindo o contraste das cores novas, também em indicadores, tickets de manutenção e link de adesão); frontend: `App.test.tsx` (marca, conta e menu no cabeçalho da página, fora do conteúdo) |
| US17 Comparar franquias | SCRUM-105 | `network.spec.ts` (o franqueador regista uma franquia e vê a sua linha a zeros ao lado das franquias de demonstração); axe do ecrã «Rede» em `a11y.spec.ts` |

As histórias do residente com ecrã (US01, US03, US04, US06 e US07) têm todas o seu teste E2E.

## Regras de negócio

| Regra | Resumo | Testes unitários | Aceitação / integração |
| ----- | ------ | ---------------- | ---------------------- |
| BR1 | Só se transferem trotinetes entre subfrotas da mesma franquia (cidade) | `HubTest.br1*`, `ScooterTransferTest.br1*`, `FleetServiceTest.br1*` | `@BR1` em US11, `FleetControllerIT.br1ScooterMovesToAnotherSubfleetOfTheCityAndTheTransferIsKept`; a recusa entre cidades é coberta por `FleetServiceTest.br1*` e pela verificação ao nível do serviço (`fleetService.transfer`) em `FleetControllerIT.transfersAreRefusedForAnotherCityAScooterNotAvailableTheSameHubOrAFullHub` (pela API essa transferência dá 403, ver BR12) |
| BR2 | Fica na subfrota do link de adesão (uma conta por email, uma subfrota) e só usa trotinetes dessa subfrota | `ResidentServiceTest.br2EmailAlreadyRegisteredIsRefused`, `ResidentServiceTest.br2ConcurrentSignUpWithTheSameEmailIsRefused`, `ResidentTest`, `SubfleetTest`, `UseServiceTest.br2ScooterOfAnotherSubfleetIsRefused`, `FaultServiceTest.br2ScooterOfAnotherSubfleetIsRefused` | `@BR2` em US01, US03 e US07, `ResidentControllerIT.br2SecondAccountWithTheSameEmailIsRefused` |
| BR3 | Trotinete disponível, hub aberto num dia e hora de funcionamento (6:59 recusado, 7:00 aceite; dia fechado recusado) | `HubOpeningHoursTest.br3*`, `UseServiceTest.br3*` | `@BR3` em US03, US09 e US15, `UseControllerIT.br3*`, `ConcurrentPickUpIT.br3*` (dois residentes, a mesma trotinete, ao mesmo tempo) |
| BR4 | Paga duração × tarifa; duração entre o mínimo e o máximo | `TariffTest.br4*`, `UseServiceTest.br4DurationOutsideTheLimitsIsRefused`, `UseServiceTariffTest.br4*` | `@BR4` em US03 e US14 |
| BR5 | A utilização acaba antes de o hub fechar (22:00 + 60 aceite, 61 recusado); aberto 24 h só em alguns dias: não passa para um dia fechado | `HubOpeningHoursTest.br5*`, `UseServiceTest.br5UseMustEndBeforeTheHubCloses` | `@BR5` em US03 e US09 |
| BR6 | Uma utilização ativa por residente | `UseServiceTest.br6SecondActiveUseIsRefused` | `@BR6` em US03, `UseControllerIT.br6SecondActiveUseIsRefused`, `ConcurrentPickUpIT.br6*` (o mesmo residente, duas trotinetes ou duas vezes a mesma, ao mesmo tempo) |
| BR7 («proposta», `docs/po-decisions.md`, pergunta 9) | Devolução no hub de levantamento: depois de destrancada, trancar a trotinete nesse hub termina a utilização; trancada noutro hub, não termina. Conta o hub que a trotinete indica, não a posição. Sem sinal há 5 min, com as outras trotinetes a dar sinal, a utilização termina à hora da última leitura e abre-se um ticket (BR11). A API recusa a devolução noutro hub e de uma trotinete que já saiu | `UseSignalTest`, `DockingServiceTest`, `LostSignalJobTest`, `FleetSignalTest`, `UseServiceTest.br7*` | `@BR7` em US04, `UseControllerIT.br7ReturnAtAnotherHubIsRefused`, `MqttTelemetryIT.lockingTheScooterBackAtItsHubEndsTheUse` |
| BR8 | Sem coima abaixo de 10 min; coima por minuto a partir de 10 min, cobrada na devolução. US12 (decidido pelo PO a 13/12/2026): a coima por atraso tem um teto de 50 €; com 48 h de atraso o franqueado pode dar a trotinete como perdida (coima por atraso até aí e coima por perda de 300 €) e perdoar a coima por perda até 14 dias depois (devolvida, se foi paga; anulada, se ficou por pagar). SCRUM-1019: com o hub cheio, a coima é perdoada na mesma e a trotinete fica retirada até o franqueado a pôr de volta, quando houver lugar | `TariffTest.br8*`, `UseServiceTest.br8*`, `UseServiceTest.declinedFineEndsTheUseAndIsRecordedAsDeclined`, `UseServiceTest.paymentServiceOutageEndsTheUseAndRecordsTheFineAsOwed`, `UseServiceTariffTest.br8*`, `LateReturnPolicyTest` (47 h 59 min 59 s / 48 h; 14 dias / 14 dias e 1 s), `UseServiceLossTest` | `@BR8` em US04, US06, US12 e US14, `LostUsePersistenceIT`, `LiveMapControllerIT.aScooterNotReturnedFor48HoursIsDeclaredLostAndItsLossFineWaivedWhenItComesBack`, `LiveMapControllerIT.aLostScooterWhoseLossFineWasDeclinedComesBackWithTheDebtWaived`, `LiveMapControllerIT.aLossFineIsWaivedEvenWhenTheHubIsFull` (SCRUM-1019), `OverdueUseServiceTest` |
| BR9 | Telemetria (posição e velocidade) de 5 em 5 s pelo broker MQTT; o backend guarda as leituras (7 dias) e a última posição, e ignora leituras repetidas ou mais antigas | `TelemetryReadingTest`, `TelemetryServiceTest`, `TelemetryRetentionTest`, `TelemetryRetentionJobTest`, `TelemetryContractTest` (exemplos do contrato 1.0.0), `TelemetryMessageReaderTest`, `TelemetryMessageHandlerTest` | `@BR9` em `scrum362_telemetria.feature`, `TelemetryPersistenceIT`, `MqttTelemetryIT` (Mosquitto 2.0.22), `@BR9` em `us12_mapa_alertas.feature` (o mapa), `LiveMapControllerIT`, `LiveMapServiceTest`, `MapPage.test.tsx` (atualiza de 5 em 5 s) |
| BR10 (revista com o Pedro, decidida pelo PO a 13/12/2026) | Acima de 35 km/h abre-se um alerta de excesso de velocidade, em qualquer estado (o franqueado descarta-o ou abre um ticket, BR11). Uma trotinete disponível a mais de 50 m do seu hub (só hubs com coordenadas) passa a «possível roubo» e abre-se um alerta de roubo; de volta ao raio, fecha sozinho; o franqueado marca-a recuperada (disponível) ou perdida (retirada). Um alerta aberto de cada tipo por trotinete | `GeoPointTest`, `HubLocationTest`, `AlertPolicyTest` (35,0 / 35,1 km/h; 50 / 50,1 m), `ScooterAlertTest`, `ScooterTheftTest`, `AlertServiceTest`, `TelemetryServiceTest`, `LiveMapServiceTest` (percurso só para roubo) | `@BR10` em `us12_mapa_alertas.feature`, `AlertPersistenceIT`, `LiveMapControllerIT`, `MqttTelemetryIT.slo4APossibleTheftIsInTheFranchiseesAlertsWithin10SecondsOfTheMessage` |
| BR11 | Avaria reportada (ou detetada pela própria trotinete, SCRUM-362): a trotinete disponível passa a «em manutenção» e abre-se um ticket com prazo (48 h); não pode ser levantada até o ticket fechar; fechar o ticket volta a pô-la disponível. Uma trotinete em uso com ticket aberto fica em manutenção quando é devolvida; o mesmo para uma perdida ou em possível roubo que volta com ticket aberto (SCRUM-1174) | `ScooterFaultTest`, `FaultServiceTest`, `ScooterRepairTest`, `MaintenanceTicketTest`, `MaintenancePolicyTest`, `MaintenanceServiceTest`, `MaintenanceServiceDetectedFaultTest`, `ScooterReturnForRepairTest`, `UseServiceTest.aScooterWithAnOpenTicketGoesToMaintenanceWhenReturned`, `UseServiceLossTest.br11*`, `AlertServiceTest.br11*`, `ConcurrentPickUpIT.br11*` e `ConcurrentReturnIT` (avaria detetada durante o pagamento do levantamento e da devolução; SCRUM-1150 e SCRUM-1170) | `@BR11` em US07, US12 (alerta de velocidade que abre um ticket), US13 e `scrum362_telemetria.feature`, `FaultControllerIT.br11ScooterWithAReportedFaultCannotBePickedUp`, `MaintenanceControllerIT.br11ScooterStaysUnavailableWhileTheTicketIsOpen`, `MaintenanceControllerIT.closingTheTicketMakesTheScooterAvailableAgain`, `MqttTelemetryIT.aFaultRaisedOnTheBrokerOpensATicketAndTakesTheScooterToMaintenance` |
| BR12 | Cada papel só vê e gere o seu âmbito: residente (os seus dados e os hubs da sua subfrota), gestor (a sua subfrota), franqueado (a sua franquia), franqueador (a rede, só leitura, e o registo de franquias). Sem token 401, fora do âmbito 403; a API está fechada por omissão | `AccessScopeTest`, `TokenIssuerTest` (incl. `decoderRefusesATokenOneSecondAfterItExpiresWithoutClockSkew`), `AccountTest.reInvitingADemoAccountToAnotherEmailMakesItAnOrdinaryAccount`, `DemoAccountsInitializerTest.aDemoAccountWithAPendingActivationLinkIsLeftAlone`, `AuthenticatedAccountTest`, `SecurityPropertiesTest`, `ProblemHandlersTest`, `AuthServiceTest`, `PasswordPolicyTest` | `br12_ambito_por_papel.feature` (4 cenários, um por papel), `@BR12` em US01, US09, US10, US11, US13 (o gestor só acompanha os tickets, um franqueado não fecha os de outra cidade), US14, US15 (incl. «Um franqueado não vê os indicadores de outra franquia») e US16, `AccessControlIT` (matriz completa: cada endpoint sem token 401, cada papel 403 nos endpoints que não pode usar, públicos sem token, caminho desconhecido em `/api` 401; indicadores da US15: residente, gestor e franqueado de outra franquia 403, avaria da US07: só o residente, como ele próprio (gestor, franqueado e franqueador 403), tickets da US13: só o franqueado da franquia fecha, tarifa do hub da US03, `GET /api/v1/hubs/{hubId}/tariff`: lida por todos os papéis com o hub no âmbito, mapa, alertas e trotinetes não devolvidas da US12: só o franqueado da franquia age e vê o percurso, `franchiseeOfTheFranchiseAndFranchisorReadTheIndicators`), `MaintenanceControllerIT` (gestor lê os tickets da sua residência, franqueador lê, nenhum dos dois fecha; franqueado de outra cidade e residente 403), `LiveMapControllerIT` (US12: o gestor e o franqueador leem o mapa e os alertas, não agem nem veem o percurso), `AccessScopeTest$Alerts`, `AccessScopeTest$ScooterLoss`, `TariffControllerIT` (tarifa do hub: residente de outra subfrota 403), `AuthControllerIT` (incl. `loginWithAStaleBearerTokenStillLogsIn`, `otherPublicEndpointsWithAStaleBearerTokenReachTheirController`), `FranchiseeAccessIT`, `HubAccessIT`, `ResidentAccessIT`, `FleetControllerIT.transfersAreRefusedForAnotherCityAScooterNotAvailableTheSameHubOrAFullHub` (transferência para um hub de outra franquia: 403), `DemoAccountsInitializerIT`, `AccountRepositoryIT` (incl. `theDemoPasswordSkipsADemoAccountWithAPendingActivation`), `AccountsMigrationIT.residentDemoAccountsAreTheSeededEmailsNotTheirNames`, `OpenApiDocsIT.openApiDocumentDeclaresTheBearerScheme`; frontend (Vitest): `session.test.ts`, `api.test.ts` (cabeçalho Bearer, 401, 403), `LoginPage.test.tsx`, `ActivatePage.test.tsx`, `password.test.ts`, `IndicatorsPage.test.tsx` (franqueado sem seletor de franquia e sem pedir `/franchises`), `MaintenancePage.test.tsx` (tickets da franquia do franqueado; os do gestor sem «Fechar ticket»), `MapPage.test.tsx` (o gestor vê o mapa da residência sem ações), `App.test.tsx` (menus por papel, rotas protegidas, indicadores só para franqueado e franqueador, Sair) |

## Ainda em aberto

- US05: as respostas de uma utilização têm `returnWarning`: `ENDS_SOON` a partir de 10 minutos antes do fim
  previsto, `LATE` depois dele e `null` antes disso ou depois de devolver (`UseReturnWarningTest`: 12:24:59 sem
  aviso, 12:25:00 `ENDS_SOON`, 12:35:00 `LATE`). O aviso é calculado quando a aplicação lê a utilização; não há
  notificações enviadas. A antecedência é `alocar.uses.return-warning-before` (10 min, decidido pelo PO a 13/12/2026).
  SCRUM-1014: o ecrã «Utilização em curso» mostra os avisos numa secção «Avisos» (`ENDS_SOON`, `LATE` e o hub
  que passou a fechar antes do fim previsto, US09) e volta a pedir a utilização de 5 em 5 s enquanto ela está
  em curso, para o aviso mudar e o fim pela tranca aparecer (SCRUM-92) sem recarregar a
  página; um pedido que falhe deixa o ecrã como estava. O texto
  do aviso não diz os 10 min de antecedência (são configuráveis); o do atraso diz os 10 min da coima (BR8).
  Os avisos não se contradizem: se o hub fecha antes do fim previsto, o aviso de fim não diz «até às …»;
  depois do fim (`LATE`), o aviso do hub já não aparece (UC6).
  Sem E2E: o aviso só aparece perto do fim da utilização, e a stack do E2E não avança o relógio.
- SCRUM-362 (telemetria): o backend subscreve `fleet/alocar/vehicles/+/telemetry` e `.../events` (contrato
  1.0.0 do simulador, `simulator/contract`) com o cliente Eclipse Paho (MQTT 5), em `adapters/telemetry`.
  Cada leitura com posição fica em `telemetry_readings` (V16) e passa a ser a última posição da trotinete
  (`scooter_positions`, separada de `scooters` para não mexer no optimistic lock dos levantamentos). Leituras
  com a mesma hora ou mais antigas que a última (entregas repetidas do QoS 1, mensagens retidas antigas),
  ou de trotinetes desconhecidas (por exemplo `LOAD-0001` do teste de carga) são ignoradas. Uma leitura sem
  posição não se guarda, mas diz em que hub a trotinete está trancada (SCRUM-92).
  As leituras são apagadas ao fim de 7 dias, todas as noites às 03:00 (`alocar.telemetry.retention`,
  decidido pelo PO a 13/12/2026, RGPD). Um `FAULT_RAISED`, de qualquer severidade, abre um ticket de manutenção (BR11), a não
  ser que a trotinete já tenha um aberto ou que a avaria seja anterior à última reparação; um
  `FAULT_CLEARED` não fecha o ticket, porque é o técnico que o fecha. No docker compose o backend
  recebe `MQTT_URL=tcp://mqtt:1883`, o broker do simulador.
- US07 / US13: reportar uma avaria (`POST /api/v1/scooters/{id}/faults`) passa a trotinete a «em manutenção» e
  guarda um ticket na base de dados (V15, `maintenance_tickets`) com prazo de 48 h depois da abertura
  (`alocar.maintenance.ticket-deadline`, decidido pelo PO a 13/12/2026); o 201 traz o `Location` do ticket. Só há um ticket
  aberto por trotinete (índice único parcial). O franqueado vê os tickets abertos da franquia, o prazo mais
  próximo primeiro (`GET /api/v1/franchises/{id}/maintenance-tickets`), e o técnico fecha-os
  (`POST /api/v1/maintenance-tickets/{id}/close`): a trotinete volta a disponível. Fechar um ticket já fechado
  dá 409 `TICKET_CLOSED`; fechar com a trotinete fora de manutenção (por exemplo em uso) dá 409
  `SCOOTER_NOT_IN_MAINTENANCE`. O levantamento de uma trotinete em manutenção continua recusado com `BR3`.
  Não há atribuição de técnico; o prazo ultrapassado só aparece marcado no ecrã «Manutenção» («(prazo
  ultrapassado)»), sem notificação. A V15 abre um ticket para cada trotinete
  que já estava em manutenção (TR-003 no seed). Só se reporta uma trotinete disponível (Product Specs §3.3):
  uma em uso é recusada com `SCOOTER_NOT_AVAILABLE`, por isso o residente devolve-a primeiro. O ecrã
  «Reportar avaria» (`/avaria`, SCRUM-1149) só mostra as trotinetes disponíveis do hub escolhido. BR12: só o
  franqueado da franquia da trotinete fecha o ticket; o franqueador lê os tickets de qualquer franquia; o
  gestor lê os da sua residência (`GET /api/v1/subfleets/{id}/maintenance-tickets`, ecrã «Manutenção» sem
  «Fechar ticket»). O residente que reportou não lê o ticket (403), embora o 201 lhe dê o `Location`. O ecrã
  do franqueado mostra só a sua franquia (já não pede `/api/v1/franchises`, que é do franqueador).
- US12 (SCRUM-100): os hubs passam a ter latitude e longitude opcionais (V17; as duas ou nenhuma; o seed
  põe os três hubs das Acácias). O ecrã pede as últimas posições, os alertas abertos e as trotinetes não
  devolvidas de 5 em 5 s (polling, não SSE nem WebSocket); o mapa é Leaflet 1.9 com mosaicos do
  OpenStreetMap, que precisam de internet (os testes E2E bloqueiam-nos). A página não manda `Referer`
  (`index.html`), mas o OpenStreetMap recusa mosaicos sem ele, por isso a camada do mapa manda só a origem.
  O raio de 50 m e o limite de 35 km/h são globais (`alocar.telemetry.speeding-threshold-kmh` e `hub-radius-meters`, decididos pelo PO a 13/12/2026). O percurso só existe
  para um alerta de roubo, desde que abriu até fechar, e só o franqueado o vê (RGPD). O mapa abre a
  mostrar todos os hubs e trotinetes que conhece (perto, se só conhecer um sítio; Portugal continental, se
  não conhecer nenhum) e as atualizações não o mexem. «Dar como perdida» (trotinete não devolvida) e
  «Perdida» (alerta de roubo) pedem confirmação no browser (`window.confirm`): a primeira cobra ao
  residente a coima por perda (300 €), a segunda tira de vez da frota uma trotinete que pode só estar fora
  da área; as outras ações não pedem. Uma trotinete retirada deixa de ocupar lugar no hub (US11), para o
  franqueado poder pôr outra no lugar dela. Uma coima por perda que o residente não conseguiu pagar fica
  em dívida (`DECLINED`); se a trotinete voltar a tempo, «Perdoar coima» anula a dívida (`WAIVED`, V19)
  em vez de devolver dinheiro. SCRUM-1019: se entretanto entrou uma substituta e o hub está cheio, a
  coima é perdoada na mesma (o residente não perde o perdão por causa da lotação, que não depende dele) e
  a trotinete fica retirada, na lista «Trotinetes não devolvidas», como «Coima perdoada; à espera de lugar
  no hub», sem prazo; «Pôr de volta no hub» (`POST /uses/{id}/lost-scooter-return`) põe-na disponível
  quando houver lugar e dá 409 `HUB_FULL` antes disso. O E2E não cobre este caminho, porque não consegue
  avançar 48 h no relógio da stack: fica coberto por `MapPage.test.tsx`, `LiveMapControllerIT` e o
  Gherkin. «Recuperada» com a trotinete ainda longe do hub deixa-a disponível, e a
  leitura seguinte abre outro alerta de roubo, que fecha sozinho quando ela chega ao hub; a ajuda do ecrã
  diz para a usar com a trotinete já no hub. Uma trotinete perdida ou em possível roubo que volta com um
  ticket aberto fica em manutenção até o ticket fechar (BR11, SCRUM-1174), nos quatro caminhos: «Perdoar
  coima», «Pôr de volta no hub», «Recuperada» e o regresso sozinha ao hub. O círculo de 50 m e os textos «48 horas» e «14 dias» do ecrã
  estão escritos em `MapPage.tsx`: se mudar `alocar.telemetry.hub-radius-meters`,
  `alocar.pricing.lost-after` ou `alocar.pricing.loss-waiver-window`, muda-se também o ecrã. Limitação:
  o percurso é pedido inteiro de 5 em 5 s enquanto está aberto (um alerta aberto há 2 dias tem cerca de
  34 000 leituras); à escala do projeto chega, e se crescer passa a pedir só as leituras novas. Uma trotinete
  roubada durante uma utilização não abre alerta de roubo: fica coberta pela coima da BR8 e, com 48 h, pode
  ser dada como perdida. SLO4: o alerta tem de chegar ao ecrã em 15 s; como o ecrã atualiza de 5 em 5 s, o
  backend tem 10 s (métrica `alocar_alerts_detection_seconds`, regra `AlocarSLO4AlertDetection`, painel no
  Grafana, `docs/observability.md`). A revisão da BR10 e a regra da trotinete perdida foram decididas pelo PO a 13/12/2026
  (`docs/po-decisions.md`); o perdão passou de 7 para 14 dias.
- BR13 (US07 / US13 / US04; não implementada, decidido pelo PO a 13/12/2026: fica só como ideia, Product Specs §1.2): o residente poderia reportar
  uma avaria durante a sua utilização. Na devolução, a trotinete iria para manutenção e o pagamento da
  utilização ficaria pendente. Ao fechar o ticket, o técnico indicaria se havia avaria: se havia, o residente
  seria reembolsado da utilização e não pagaria a coima de atraso (BR8); se não havia, mantinha-se a cobrança
  da utilização e cobrava-se uma multa fixa por report falso. Tickets sem utilização associada (reportados no
  hub ou pela telemetria) não cobrariam nada. Os comentários no `FaultService`, no `UseService.returnScooter`
  e no `MaintenanceService.close` dizem o que mudar se um dia se fizer; falta também um estado de pagamento
  pendente.

- BR7 com telemetria (SCRUM-92; «proposta», `docs/po-decisions.md`, pergunta 9): só a tranca devolve a trotinete
  (`DockingService`), com o atraso contado até à hora da leitura. Cada trotinete guarda o hub onde disse pela
  última vez que estava trancada (`scooters.docked_at`, V21, com o id que a frota lhe dá); a utilização fica com
  esse id (`uses.pick_up_dock`) e termina quando, depois de destrancada (`uses.left_hub`), a trotinete volta a
  dizer que está trancada lá. Não há ids para configurar nem raio, e funciona num hub sem coordenadas ou com a
  posição errada. Se a trotinete nunca disse em que hub estava, conta o primeiro onde for trancada. Uma leitura
  «trancada» sem hub (o contrato permite-a) não conta como saída nem como devolução.
  Transferida (US11), a trotinete esquece o hub onde estava trancada, e uma leitura atrasada que ainda o indique
  não conta (`scooters.moved_from_dock`), até ser destrancada ou trancada noutro.
  Sem sinal (`uses.last_signal_at`, relógio do servidor) há 5 min (`alocar.uses.signal-lost-after`),
  `LostSignalJob` termina a utilização à hora da última leitura e abre um ticket (BR11); a aplicação só decide
  isso se nesses 5 min tiver recebido leituras de alguma trotinete sem falhas de mais de 1 min (`FleetSignal`):
  com o broker ou o simulador parados não termina nenhuma. Se o sinal voltar mais tarde, a utilização continua terminada
  e a trotinete em manutenção até o franqueado fechar o ticket.
  `POST /api/v1/uses/{id}/return` fica sem ecrã que o use: só serve para uma trotinete que ainda não saiu do hub
  (o k6 mede com ele a SLO5) e recusa com `BR7` as outras. O grupo pode decidir tirá-lo.
- US11 e SCRUM-362: o backend diz ao simulador que trotinetes há (`FleetAnnouncer`), com uma mensagem retida por
  trotinete em `fleet/alocar/vehicles/{code}/assignment` (o hub, a posição dele e se está em uso; vazia quando é
  retirada), por isso uma trotinete adicionada na aplicação passa a dar sinal sem mexer em ficheiros. Levantada,
  o simulador faz a viagem de um minuto e tranca-a no mesmo hub (`simulator/README.md`). Este tópico é do Alocar
  e não faz parte do contrato do simulador dos professores. Testes: `FleetAnnouncerTest`,
  `MqttTelemetryIT.theFleetIsAnnouncedOnTheBrokerForTheSimulator` e, no simulador, `AssignedFleetTest`,
  `AssignmentMessageReaderTest`, `AssignmentSubscriberTest` e `AlocarFleetConfigurationIT`; E2E:
  `live-map.spec.ts` e `return.spec.ts`.
- Valores «proposta» em `application.properties` (`alocar.pricing.*`): 0,05 €/min, coima 0,20 € por
  minuto de atraso a partir de 10 min, duração entre 10 e 480 min. Confirmar com o grupo.
- US01: quem adere escolhe a password com que entra (15 a 64 caracteres, sem regras de composição,
  recusada se for comum; SCRUM-361). Códigos: link inexistente 404, link desativado 410, email já
  registado 409 (BR2).
- BR12 / login (SCRUM-361): toda a API pede um token JWT (`Authorization: Bearer ...`), exceto o
  login, a ativação, a adesão, `/actuator/health` e a documentação OpenAPI; um caminho desconhecido em
  `/api` também dá 401 e qualquer outro caminho é recusado. A matriz de acesso está na spec
  (`docs/superpowers/specs/2026-12-07-login-br12-design.md`, §5). No frontend há as páginas Entrar
  (`/entrar`), Ativar conta (`/ativar?token=`) e Criar conta (`/aderir?token=`, US01) e, para o residente, Levantar (`/levantar`, US03), Utilização em curso (`/utilizacao`, US04), Histórico (`/historico`, US06) e Reportar avaria (`/avaria`, US07), o token fica em `sessionStorage` e o menu depende do
  papel. O franqueado vê e altera a tarifa da sua franquia em `/franqueado/tarifa` (US14, SCRUM-1013); o gestor vê o link de adesão da sua residência em `/gestor/link` (US08); o residente vê a tarifa do hub antes de levantar (`GET /api/v1/hubs/{hubId}/tariff`, mesmo âmbito que as trotinetes do hub). O franqueador regista
  a franquia e convida o titular (US16).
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
- US08: o gestor abre «Link de adesão» (`/gestor/link`, só o papel gestor) e vê o endereço
  `/aderir?token=...` da sua residência, com um botão Copiar quando o browser o permite. A página lê
  `GET /api/v1/subfleets/{id}` com a subfrota do `/me`; o backend só devolve o token ao gestor dessa
  subfrota e ao franqueado, e só com o link ativo (SCRUM-361). Com o link desativado, a página não mostra
  endereço e diz para pedir um link novo ao franqueado (o gestor não gera nem desativa links: isso é da
  US10). Quem abre o link vê «Criar conta» (US01): nome, email e password, sem precisar de sessão; o
  token sai da barra de endereço, fica guardado no separador (um reload ainda cria a conta) e o nginx não
  o escreve no access log (como `/ativar`). O cenário BR12 usa um
  gestor criado no próprio cenário, porque o gestor de demonstração é o da Quinta das Acácias.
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
- US10: a franquia existe na base de dados (V8, com a franquia de seed «Vale da Ria») e o franqueador
  regista as novas pela API (US16, SCRUM-361). Gerar um link novo substitui o anterior (o antigo passa a dar 404) e volta a
  abrir a adesão; desativar é idempotente e não afeta quem já aderiu. O nome da subfrota é único dentro
  da franquia (409 com `rule` = `SUBFLEET_NAME_TAKEN`), com até 100 caracteres. O token do link só é
  devolvido ao criar a subfrota, ao gerar um link novo e, com o link ativo, no `GET /subfleets/{id}` do
  gestor dessa subfrota e do franqueado (US08); nunca nas listas nem ao franqueador. Gerar e desativar o
  link leem a subfrota com bloqueio da linha, para dois pedidos ao mesmo tempo não perderem uma das
  alterações. BR12: só o franqueado da franquia cria subfrotas e gere os links (403 fora dela); o
  franqueador só lê e o gestor só lê a sua subfrota. Por decidir com o PO: nomes que só diferem em
  maiúsculas («Residência Central» e «RESIDÊNCIA CENTRAL») contam como duas subfrotas. O ecrã «Frota»
  (`/franqueado/frota`, SCRUM-1148) cria subfrotas e mostra, gera e desativa o link da subfrota escolhida;
  numa franquia ainda sem subfrotas só pede para criar a primeira.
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
- US16: os dois critérios de aceitação da SCRUM-104 têm cenário em `us16_registar_franquia.feature`: a
  franquia nova aparece na rede sem subfrotas nem hubs e o titular recebe um link de ativação válido por
  24 h (não entra antes de o usar); uma cidade que já tem franquia, mesmo com outras maiúsculas, dá 409
  `CITY_TAKEN` e o email do titular recusado fica livre. Na página «Franquias», «Convidar titular»
  (`POST /api/v1/franchises/{id}/holder`, SCRUM-1157) dá um link novo a uma franquia sem titular ativo,
  se o primeiro se perdeu, expirou ou foi para o email errado; o anterior deixa de funcionar e, com a
  conta já ativa, dá 409 `ACCOUNT_ALREADY_ACTIVE`. Só há uma franquia por cidade (V14); o rascunho
  do Jira ainda tem esta regra «a confirmar» com o PO. Editar ou desativar franquias não faz parte da
  história.
- US14: cada franquia pode definir a tarifa por minuto e a coima por minuto de atraso
  (`PUT /api/v1/franchises/{id}/tariff`, em cêntimos inteiros, de 0 a 10000 «proposta»); sem valores próprios usa os
  de `alocar.pricing.*`. O limiar de 10 min (BR8) e os limites de duração são iguais em todas. Uma utilização já
  começada mantém a coima que tinha no início («proposta»). BR12 (critério «Só altera a sua franquia»): só o
  franqueado da franquia muda a tarifa (403 para os outros); o franqueador só a lê. O ecrã
  (`/franqueado/tarifa`, SCRUM-1013) pede os dois valores em cêntimos inteiros e recusa, sem chamar o
  servidor, um valor vazio, negativo, com casas decimais ou acima de 10000; o texto «a partir de 10 min
  de atraso» está escrito no ecrã (o limiar não vem na resposta da API). O E2E usa uma franquia criada
  para o teste, para não mudar a tarifa da franquia de demonstração, que os testes de levantar e
  devolver esperam.
- US15: `GET /api/v1/franchises/{id}/indicators?from=&to=` (dias `yyyy-MM-dd`, ambos incluídos, hora
  de Lisboa; sem `to` acaba hoje, sem `from` começa no dia 1 desse mês; fim antes do início dá 400).
  Uma linha por subfrota da franquia, por nome, também sem atividade. As trotinetes são as de agora; as
  utilizações contam pelo dia em que começaram, com os minutos reais (até à devolução, ou até agora se
  ainda em curso); a receita (durações pagas) e as coimas (pagas e em dívida) contam pelo dia da
  cobrança. Um «pedido recusado por falta de trotinetes» é um levantamento recusado porque a trotinete
  escolhida já não está disponível (em uso ou em manutenção), guardado em `pick_up_refusals` (V12) só
  com o hub e a hora, sem o residente; recusas por outras regras não contam. A confirmar com o PO. Não
  contam: quem vê a lista sem trotinetes livres e desiste. O segundo de dois levantamentos da mesma
  trotinete exatamente ao mesmo tempo conta (SCRUM-1150): o `UseService.start` bloqueia o residente e a
  trotinete antes de verificar as regras, por isso o segundo pedido espera pelo primeiro, já a vê em uso e
  é recusado com 409 (`BR3`) antes de pagar. Se for o mesmo residente, mesmo a pedir a mesma trotinete
  (duplo clique), é recusado com `BR6`, verificada antes da disponibilidade, e não conta. Uma avaria que a
  trotinete deteta durante o pagamento espera pelo fim do levantamento e abre o ticket (BR11). BR12: só o franqueado da
  franquia e o franqueador leem os indicadores (403 para os outros papéis e outras franquias). Os indicadores do gestor (subfrota) e da rede (US17) ficam
  para as suas histórias.
- US17: `GET /api/v1/network/indicators?from=&to=` (só o franqueador, BR12; 403 para os outros papéis) dá
  uma linha por franquia, pela ordem das cidades, com o número de subfrotas e as colunas da US15 somadas
  das suas subfrotas, também para uma franquia ainda sem residências (a zeros). O período segue as regras
  da US15 (mês corrente sem datas, 400 se acabar antes de começar). Usa a consulta da US15 uma vez por
  franquia, para os dois ecrãs darem sempre os mesmos números; à escala da rede (poucas cidades) chega.
  O ecrã «Rede» (`/franqueador/rede`) mostra a tabela com o total da rede; o detalhe por subfrota de cada
  franquia continua em «Indicadores».
- Pagamento: `SandboxPaymentGateway` aprova tudo. Desde a US06 cada cobrança fica em `payments`
  (duração paga no levantamento e coima cobrada na devolução); uma coima recusada termina na mesma a
  utilização e fica registada como `DECLINED` (em dívida); o mesmo se o serviço de pagamentos falhar. Falta decidir com o grupo o que acontece a
  quem tem coimas em dívida (por exemplo, impedir nova utilização).
