# Rastreabilidade requisitos × testes

Liga as histórias e regras de negócio do Product Specs (secções 2.3 e 3.2) aos testes que as cobrem.
Atualizar no mesmo PR que adiciona ou altera um teste. Os cenários Gherkin têm as mesmas tags
(`@US03`, `@BR6`, …), por isso `grep -r "@BR6" backend/src/test/resources/features` encontra-os.

Cada método de teste JUnit tem `@Requirement("SCRUM-n")` (xray-junit-extensions) com a chave da história
que cobre, para o Xray ligar o Test à história quando o CI importa os resultados. A anotação vai no método:
a biblioteca não a lê na classe. Exceção: `OpenApiDocsIT`, que não cobre nenhuma história. Os cenários
Gherkin não levam `@Requirement`: o QA Manual (§2.3) prevê a etiqueta `@SCRUM-n` em cada cenário, ainda por fazer.

## Histórias

| História | Jira | Estado | Testes de aceitação (Gherkin) | Testes de integração |
| -------- | ---- | ------ | ----------------------------- | -------------------- |
| US01 Criar conta pelo link de adesão da residência | SCRUM-89 | Feito (API) | `us01_criar_conta.feature` (4 cenários) | `ResidentControllerIT` |
| US02 Ver trotinetes livres e horário do hub | SCRUM-90 | Feito (API) | — | `HubControllerIT.listHubsShowsOpeningHoursAndFreeScooters`, `UseControllerIT.hubListsItsScootersWithStatus` |
| US03 Levantar trotinete e pagar a duração | SCRUM-91 | Feito (API) | `us03_levantar_trotinete.feature` (6 cenários) | `UseControllerIT` |
| US04 Devolver no hub e ver a coima | SCRUM-92 | Feito (API) | `us04_devolver_trotinete.feature` (5 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory` |
| US06 Histórico de utilizações e pagamentos | SCRUM-94 | Feito (API) | `us06_historico.feature` (3 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory`, `UseControllerIT.residentSeesTheDurationAndTheFineInThePayments` |
| US07 Reportar uma avaria | SCRUM-95 | Feito (API) | `us07_reportar_avaria.feature` (4 cenários) | `FaultControllerIT` |
| US09 Gestor define os dias e horas de funcionamento do hub | SCRUM-97 | Feito (API + UI) | `us09_horario_hub.feature` (8 cenários) | `HubControllerIT` (PUT `/api/v1/hubs/{id}/opening-hours`) |
| US10 Criar subfrota e gerar o link de adesão | SCRUM-98 | Feito (API; BR12 por fazer) | `us10_criar_subfrota.feature` (6 cenários) | `SubfleetControllerIT` |
| US11 Registar hubs e trotinetes e transferir trotinetes entre subfrotas | SCRUM-99 | Feito (API + UI; BR12 por fazer) | `us11_gerir_frota.feature` (8 cenários) | `FleetControllerIT` |
| US13 Abrir ticket de manutenção a partir das avarias | SCRUM-101 | Feito (API + UI; BR12 por fazer) | `us13_ticket_manutencao.feature` (5 cenários) | `MaintenanceControllerIT`, `FaultControllerIT.residentReportsAFaultAndTheScooterGoesToMaintenance` (`Location` e prazo) |
| US14 Definir a tarifa por minuto e a coima por atraso | SCRUM-102 | Feito (API; BR12 por fazer) | `us14_definir_tarifa.feature` (4 cenários) | `TariffControllerIT` |
| US15 Ver a utilização e a receita por subfrota | SCRUM-103 | Feito (API + UI; BR12 por fazer) | `us15_indicadores.feature` (5 cenários) | `IndicatorsControllerIT` |

## Regras de negócio

| Regra | Resumo | Testes unitários | Aceitação / integração |
| ----- | ------ | ---------------- | ---------------------- |
| BR1 | Só se transferem trotinetes entre subfrotas da mesma franquia (cidade) | `HubTest.br1*`, `ScooterTransferTest.br1*`, `FleetServiceTest.br1*` | `@BR1` em US11, `FleetControllerIT.br1ScooterMovesToAnotherSubfleetOfTheCityAndTheTransferIsKept`, `FleetControllerIT.transfersAreRefusedForAnotherCityAScooterNotAvailableTheSameHubOrAFullHub` |
| BR2 | Fica na subfrota do link de adesão (uma conta por email, uma subfrota) e só usa trotinetes dessa subfrota | `ResidentServiceTest.br2EmailAlreadyRegisteredIsRefused`, `ResidentServiceTest.br2ConcurrentSignUpWithTheSameEmailIsRefused`, `ResidentTest`, `SubfleetTest`, `UseServiceTest.br2ScooterOfAnotherSubfleetIsRefused`, `FaultServiceTest.br2ScooterOfAnotherSubfleetIsRefused` | `@BR2` em US01, US03 e US07, `ResidentControllerIT.br2SecondAccountWithTheSameEmailIsRefused` |
| BR3 | Trotinete disponível, hub aberto num dia e hora de funcionamento (6:59 recusado, 7:00 aceite; dia fechado recusado) | `HubOpeningHoursTest.br3*`, `UseServiceTest.br3*` | `@BR3` em US03, US09 e US15, `UseControllerIT.br3*` |
| BR4 | Paga duração × tarifa; duração entre o mínimo e o máximo | `TariffTest.br4*`, `UseServiceTest.br4DurationOutsideTheLimitsIsRefused`, `UseServiceTariffTest.br4*` | `@BR4` em US03 e US14 |
| BR5 | A utilização acaba antes de o hub fechar (22:00 + 60 aceite, 61 recusado); aberto 24 h só em alguns dias: não passa para um dia fechado | `HubOpeningHoursTest.br5*`, `UseServiceTest.br5UseMustEndBeforeTheHubCloses` | `@BR5` em US03 e US09 |
| BR6 | Uma utilização ativa por residente | `UseServiceTest.br6SecondActiveUseIsRefused` | `@BR6` em US03, `UseControllerIT.br6SecondActiveUseIsRefused` |
| BR7 | Devolução no hub de levantamento | `UseServiceTest.br7ReturnAtAnotherHubIsRefused` | `@BR7` em US04, `UseControllerIT.br7ReturnAtAnotherHubIsRefused` |
| BR8 | Sem coima abaixo de 10 min; coima por minuto a partir de 10 min, cobrada na devolução | `TariffTest.br8*`, `UseServiceTest.br8*`, `UseServiceTest.declinedFineEndsTheUseAndIsRecordedAsDeclined`, `UseServiceTest.paymentServiceOutageEndsTheUseAndRecordsTheFineAsOwed`, `UseServiceTariffTest.br8*` | `@BR8` em US04, US06 e US14 |
| BR11 | Avaria reportada (ou detetada pela própria trotinete, SCRUM-362): a trotinete disponível passa a «em manutenção» e abre-se um ticket com prazo (48 h); não pode ser levantada até o ticket fechar; fechar o ticket volta a pô-la disponível. Uma trotinete em uso com ticket aberto fica em manutenção quando é devolvida | `ScooterFaultTest`, `FaultServiceTest`, `ScooterRepairTest`, `MaintenanceTicketTest`, `MaintenancePolicyTest`, `MaintenanceServiceTest`, `MaintenanceServiceDetectedFaultTest`, `ScooterReturnForRepairTest`, `UseServiceTest.aScooterWithAnOpenTicketGoesToMaintenanceWhenReturned` | `@BR11` em US07, US13 e `scrum362_telemetria.feature`, `FaultControllerIT.br11ScooterWithAReportedFaultCannotBePickedUp`, `MaintenanceControllerIT.br11ScooterStaysUnavailableWhileTheTicketIsOpen`, `MaintenanceControllerIT.closingTheTicketMakesTheScooterAvailableAgain`, `MqttTelemetryIT.aFaultRaisedOnTheBrokerOpensATicketAndTakesTheScooterToMaintenance` |
| BR9 | Telemetria (posição e velocidade) de 5 em 5 s pelo broker MQTT; o backend guarda as leituras (7 dias) e a última posição, e ignora leituras repetidas ou mais antigas | `TelemetryReadingTest`, `TelemetryServiceTest`, `TelemetryRetentionTest`, `TelemetryRetentionJobTest`, `TelemetryContractTest` (exemplos do contrato 1.0.0), `TelemetryMessageReaderTest`, `TelemetryMessageHandlerTest` | `@BR9` em `scrum362_telemetria.feature`, `TelemetryPersistenceIT`, `MqttTelemetryIT` (Mosquitto 2.0.22). O mapa é da US12 |
| BR10, BR12 | Alerta de roubo, âmbito por papel | — | Por implementar (BR12 precisa da história de autenticação; os indicadores da US15 só mostram as subfrotas da franquia do URL, com `@BR12` em US15 e `IndicatorsControllerIT.br12SubfleetsOfAnotherFranchiseAreNotShown`; na US10, criar e listar recebem a franquia no URL, mas ver uma subfrota e mudar o link só recebem a subfrota, por isso a verificação tem de a carregar; a tarifa da US14 recebe a franquia no URL) |

## Ainda em aberto

- SCRUM-362 (telemetria): o backend subscreve `fleet/alocar/vehicles/+/telemetry` e `.../events` (contrato
  1.0.0 do simulador, `simulator/contract`) com o cliente Eclipse Paho (MQTT 5), em `adapters/telemetry`.
  Cada leitura com posição fica em `telemetry_readings` (V16) e passa a ser a última posição da trotinete
  (`scooter_positions`, separada de `scooters` para não mexer no optimistic lock dos levantamentos). Leituras
  com a mesma hora ou mais antigas que a última (entregas repetidas do QoS 1, mensagens retidas antigas),
  sem posição ou de trotinetes desconhecidas (por exemplo `LOAD-0001` do teste de carga) são ignoradas.
  As leituras são apagadas ao fim de 7 dias, todas as noites às 03:00 (`alocar.telemetry.retention`,
  «proposta», RGPD). Um `FAULT_RAISED`, de qualquer severidade, abre um ticket de manutenção (BR11), a não
  ser que a trotinete já tenha um aberto ou que a avaria seja anterior à última reparação; um
  `FAULT_CLEARED` não fecha o ticket, porque é o técnico que o fecha. Falta dar ao backend
  `MQTT_URL=tcp://mqtt:1883` no docker compose, quando a importação do simulador estiver no `main`.

- US07 / US13: reportar uma avaria (`POST /api/v1/scooters/{id}/faults`) passa a trotinete a «em manutenção» e
  guarda um ticket na base de dados (V15, `maintenance_tickets`) com prazo de 48 h depois da abertura
  (`alocar.maintenance.ticket-deadline`, «proposta»); o 201 traz o `Location` do ticket. Só há um ticket
  aberto por trotinete (índice único parcial). O franqueado vê os tickets abertos da franquia, o prazo mais
  próximo primeiro (`GET /api/v1/franchises/{id}/maintenance-tickets`), e o técnico fecha-os
  (`POST /api/v1/maintenance-tickets/{id}/close`): a trotinete volta a disponível. Fechar um ticket já fechado
  dá 409 `TICKET_CLOSED`; fechar com a trotinete fora de manutenção (por exemplo em uso) dá 409
  `SCOOTER_NOT_IN_MAINTENANCE`. O levantamento de uma trotinete em manutenção continua recusado com `BR3`.
  Não há atribuição de técnico nem aviso de prazo ultrapassado. A V15 abre um ticket para cada trotinete
  que já estava em manutenção (TR-003 no seed). Só se reporta uma trotinete disponível (Product Specs §3.3):
  uma em uso é recusada com `SCOOTER_NOT_AVAILABLE`, por isso o residente devolve-a primeiro. Falta a BR12
  nos endpoints dos tickets (`TODO(SCRUM-361, BR12)`).
- BR13 «proposta» (US07 / US13 / US04, por decidir com o PO; não implementada): o residente pode reportar
  uma avaria durante a sua utilização. Na devolução, a trotinete vai para manutenção e o pagamento da
  utilização fica pendente. Ao fechar o ticket, o técnico indica se havia avaria: se havia, o residente é
  reembolsado da utilização e não paga a coima de atraso (BR8); se não havia, mantém-se a cobrança da
  utilização e cobra-se uma multa fixa por report falso (`alocar.maintenance.false-report-fine-cents`,
  valor «proposta»). Tickets sem utilização associada (reportados no hub ou pela telemetria) não cobram
  nada. Os pontos a mudar têm `TODO(US07, SCRUM-95)` no `FaultService`, `TODO(US04, SCRUM-92)` no
  `UseService.returnScooter` e `TODO(US13, SCRUM-101)` no `MaintenanceService.close`; falta também um
  reembolso no `PaymentGateway` e um estado de pagamento pendente.

- BR7 com telemetria: hoje o residente indica o hub onde deixou a trotinete; falta confirmar com a
  localização enviada pelo simulador de frota.
- Valores «proposta» em `application.properties` (`alocar.pricing.*`): 0,05 €/min, coima 0,20 € por
  minuto de atraso a partir de 10 min, duração entre 10 e 480 min. Confirmar com o grupo.
- US01: ainda sem autenticação (palavra-passe/login fica para a história de autenticação). Códigos:
  link inexistente 404, link desativado 410, email já registado 409 (BR2).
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
  devolvido ao criar a subfrota e ao gerar um link novo, nunca nos `GET`. Gerar e desativar o link leem a
  subfrota com bloqueio da linha, para dois pedidos ao mesmo tempo não perderem uma das alterações.
  Falta a BR12: hoje qualquer pedido pode criar subfrotas e mudar os links de qualquer franquia; os
  endpoints ficam abertos até haver autenticação. Por decidir com o PO: nomes que só diferem em
  maiúsculas («Residência Central» e «RESIDÊNCIA CENTRAL») contam como duas subfrotas.
- US11: o nome do hub é único dentro da franquia, sem distinguir maiúsculas (409 `HUB_NAME_TAKEN`; a
  V11 tira a unicidade em toda a rede; não há restrição na base de dados que a substitua, porque a franquia está a dois joins: depende do bloqueio da franquia no registo, por isso seeds ou inserções manuais podem repetir um nome). A capacidade vai de 0 a 50 (400 fora disso). Um hub novo fica sempre aberto até o gestor definir o horário (US09). A capacidade conta
  todas as trotinetes do hub, em qualquer estado (409 `HUB_FULL`). O código da trotinete é gerado
  (`TR-007`, `TR-008`, …, sequência `scooter_code_seq`). Só se transferem trotinetes disponíveis (409
  `SCOOTER_NOT_AVAILABLE`, também quando um levantamento ou outra transferência mudou a trotinete
  entretanto), para outro hub (409 `SAME_HUB`) da mesma franquia (409 `BR1`); cada
  transferência fica em `scooter_transfers`. O hub de destino é bloqueado, por isso duas transferências
  para o último lugar não passam as duas. O seed da V11 junta «Condomínio Jardim do Rio» a Vale da Ria e
  a franquia «Porto Sereno» com «Residência Farol Azul», sem hubs. Não há edição nem remoção de hubs ou
  trotinetes. Falta a BR12, como na US10.
- US14: cada franquia pode definir a tarifa por minuto e a coima por minuto de atraso
  (`PUT /api/v1/franchises/{id}/tariff`, em cêntimos inteiros, de 0 a 10000 «proposta»); sem valores próprios usa os
  de `alocar.pricing.*`. O limiar de 10 min (BR8) e os limites de duração são iguais em todas. Uma utilização já
  começada mantém a coima que tinha no início («proposta»). Falta a BR12 (critério «Só altera a sua franquia»), que
  precisa da história de autenticação.
- US15: `GET /api/v1/franchises/{id}/indicators?from=&to=` (dias `yyyy-MM-dd`, ambos incluídos, hora
  de Lisboa; sem `to` acaba hoje, sem `from` começa no dia 1 desse mês; fim antes do início dá 400).
  Uma linha por subfrota da franquia, por nome, também sem atividade. As trotinetes são as de agora; as
  utilizações contam pelo dia em que começaram, com os minutos reais (até à devolução, ou até agora se
  ainda em curso); a receita (durações pagas) e as coimas (pagas e em dívida) contam pelo dia da
  cobrança. Um «pedido recusado por falta de trotinetes» é um levantamento recusado porque a trotinete
  escolhida já não está disponível (em uso ou em manutenção), guardado em `pick_up_refusals` (V12) só
  com o hub e a hora, sem o residente; recusas por outras regras não contam. A confirmar com o PO. Não
  contam: quem vê a lista sem trotinetes livres e desiste, e o segundo de dois levantamentos da mesma
  trotinete exatamente ao mesmo tempo, que ainda a viu disponível (esse caso termina hoje com erro 500
  por um problema anterior à US15 no `UseService.start`, a tratar à parte). Falta a BR12: o endpoint
  está aberto até haver autenticação. Os indicadores do gestor (subfrota) e da rede (US17) ficam
  para as suas histórias.
- Pagamento: `SandboxPaymentGateway` aprova tudo. Desde a US06 cada cobrança fica em `payments`
  (duração paga no levantamento e coima cobrada na devolução); uma coima recusada termina na mesma a
  utilização e fica registada como `DECLINED` (em dívida); o mesmo se o serviço de pagamentos falhar. Falta decidir com o grupo o que acontece a
  quem tem coimas em dívida (por exemplo, impedir nova utilização).
