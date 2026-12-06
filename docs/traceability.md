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
| US09 Definir o horário do hub | SCRUM-97 | Por implementar (só testes de domínio: `HubOpeningHoursTest.hubIsClosedFromClosingTime`, `hubWithoutHoursIsAlwaysOpen`, `hoursMustHaveBothEndsAndOpenBeforeClosing`) | — | — |
| US11 Registar hubs e trotinetes e transferir | SCRUM-99 | Por implementar (só testes de domínio: `HubTest`) | — | — |
| US14 Definir a tarifa por minuto e a coima | SCRUM-102 | Por implementar (só testes de domínio: `TariffTest.invalidTariffsAreRejected`) | — | — |

## Regras de negócio

| Regra | Resumo | Testes unitários | Aceitação / integração |
| ----- | ------ | ---------------- | ---------------------- |
| BR2 | Fica na subfrota do link de adesão (uma conta por email, uma subfrota) e só usa trotinetes dessa subfrota | `ResidentServiceTest.br2EmailAlreadyRegisteredIsRefused`, `ResidentServiceTest.br2ConcurrentSignUpWithTheSameEmailIsRefused`, `ResidentTest`, `SubfleetTest`, `UseServiceTest.br2ScooterOfAnotherSubfleetIsRefused` | `@BR2` em US01 e US03, `ResidentControllerIT.br2SecondAccountWithTheSameEmailIsRefused` |
| BR3 | Trotinete disponível, hub aberto (6:59 recusado, 7:00 aceite; fechado a partir das 23:00) | `HubOpeningHoursTest.br3StartAt659IsRefusedAndAt700IsAccepted`, `HubOpeningHoursTest.hubIsClosedFromClosingTime`, `UseServiceTest.br3*` | `@BR3` em US03, `UseControllerIT.br3*` |
| BR4 | Paga duração × tarifa; duração entre o mínimo e o máximo | `TariffTest.br4*`, `UseServiceTest.br4DurationOutsideTheLimitsIsRefused` | `@BR4` em US03 |
| BR5 | A utilização acaba antes de o hub fechar (22:00 + 60 aceite, 61 recusado) | `HubOpeningHoursTest.br5*`, `UseServiceTest.br5UseMustEndBeforeTheHubCloses` | `@BR5` em US03 |
| BR6 | Uma utilização ativa por residente | `UseServiceTest.br6SecondActiveUseIsRefused` | `@BR6` em US03, `UseControllerIT.br6SecondActiveUseIsRefused` |
| BR7 | Devolução no hub de levantamento | `UseServiceTest.br7ReturnAtAnotherHubIsRefused` | `@BR7` em US04, `UseControllerIT.br7ReturnAtAnotherHubIsRefused` |
| BR8 | Sem coima abaixo de 10 min; coima por minuto a partir de 10 min, cobrada na devolução | `TariffTest.br8*`, `UseServiceTest.br8*`, `UseServiceTest.declinedFineEndsTheUseAndIsRecordedAsDeclined`, `UseServiceTest.paymentServiceOutageEndsTheUseAndRecordsTheFineAsOwed` | `@BR8` em US04 e US06 |
| BR1, BR9–BR12 | Transferências, telemetria, alerta de roubo, avarias, âmbito por papel | — | Por implementar |

## Ainda em aberto

- BR7 com telemetria: hoje o residente indica o hub onde deixou a trotinete; falta confirmar com a
  localização enviada pelo simulador de frota.
- Valores «proposta» em `application.properties` (`alocar.pricing.*`): 0,05 €/min, coima 0,20 € por
  minuto de atraso a partir de 10 min, duração entre 10 e 480 min. Confirmar com o grupo.
- US01: ainda sem autenticação (palavra-passe/login fica para a história de autenticação); o
  franqueado ainda não tem endpoint para gerar ou desativar o link (US10). Códigos: link inexistente
  404, link desativado 410, email já registado 409 (BR2).
- Pagamento: `SandboxPaymentGateway` aprova tudo. Desde a US06 cada cobrança fica em `payments`
  (duração paga no levantamento e coima cobrada na devolução); uma coima recusada termina na mesma a
  utilização e fica registada como `DECLINED` (em dívida); o mesmo se o serviço de pagamentos falhar. Falta decidir com o grupo o que acontece a
  quem tem coimas em dívida (por exemplo, impedir nova utilização).
