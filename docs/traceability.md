# Rastreabilidade requisitos × testes

Liga as histórias e regras de negócio do Product Specs (secções 2.3 e 3.2) aos testes que as cobrem.
Atualizar no mesmo PR que adiciona ou altera um teste. Os cenários Gherkin têm as mesmas tags
(`@US03`, `@BR6`, …), por isso `grep -r "@BR6" backend/src/test/resources/features` encontra-os.

Quando as histórias existirem no Jira (projeto SCRUM), juntar a chave a cada linha e anotar os testes
JUnit com `@Requirement("SCRUM-n")` (xray-junit-extensions) para o Xray fazer esta ligação sozinho.

## Histórias

| História | Jira | Estado | Testes de aceitação (Gherkin) | Testes de integração |
| -------- | ---- | ------ | ----------------------------- | -------------------- |
| US01 Criar conta pelo link de adesão da residência | SCRUM-89 | Feito (API) | `us01_criar_conta.feature` (4 cenários) | `ResidentControllerIT` |
| US02 Ver trotinetes livres e horário do hub | SCRUM-90 | Feito (API) | — | `HubControllerIT.listHubsShowsOpeningHoursAndFreeScooters`, `UseControllerIT.hubListsItsScootersWithStatus` |
| US03 Levantar trotinete e pagar a duração | SCRUM-91 | Feito (API) | `us03_levantar_trotinete.feature` (6 cenários) | `UseControllerIT` |
| US04 Devolver no hub e ver a coima | SCRUM-92 | Feito (API) | `us04_devolver_trotinete.feature` (5 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory` |
| US06 Histórico de utilizações e pagamentos | SCRUM-94 | Feito (API) | `us06_historico.feature` (3 cenários) | `UseControllerIT.residentPicksUpReturnsLateAndSeesTheFineInTheHistory`, `UseControllerIT.residentSeesTheDurationAndTheFineInThePayments` |
| US10 Criar subfrota e gerar o link de adesão | SCRUM-98 | Feito (API; BR12 por fazer) | `us10_criar_subfrota.feature` (6 cenários) | `SubfleetControllerIT` |
| US14 Definir a tarifa por minuto e a coima por atraso | SCRUM-102 | Feito (API; BR12 por fazer) | `us14_definir_tarifa.feature` (4 cenários) | `TariffControllerIT` |

## Regras de negócio

| Regra | Resumo | Testes unitários | Aceitação / integração |
| ----- | ------ | ---------------- | ---------------------- |
| BR2 | Fica na subfrota do link de adesão (uma conta por email, uma subfrota) e só usa trotinetes dessa subfrota | `ResidentServiceTest.br2EmailAlreadyRegisteredIsRefused`, `ResidentServiceTest.br2ConcurrentSignUpWithTheSameEmailIsRefused`, `ResidentTest`, `SubfleetTest`, `UseServiceTest.br2ScooterOfAnotherSubfleetIsRefused` | `@BR2` em US01 e US03, `ResidentControllerIT.br2SecondAccountWithTheSameEmailIsRefused` |
| BR3 | Trotinete disponível, hub aberto (6:59 recusado, 7:00 aceite) | `HubOpeningHoursTest.br3StartAt659IsRefusedAndAt700IsAccepted`, `UseServiceTest.br3*` | `@BR3` em US03, `UseControllerIT.br3*` |
| BR4 | Paga duração × tarifa; duração entre o mínimo e o máximo | `TariffTest.br4*`, `UseServiceTest.br4DurationOutsideTheLimitsIsRefused`, `UseServiceTariffTest.br4*` | `@BR4` em US03 e US14 |
| BR5 | A utilização acaba antes de o hub fechar (22:00 + 60 aceite, 61 recusado) | `HubOpeningHoursTest.br5*`, `UseServiceTest.br5UseMustEndBeforeTheHubCloses` | `@BR5` em US03 |
| BR6 | Uma utilização ativa por residente | `UseServiceTest.br6SecondActiveUseIsRefused` | `@BR6` em US03, `UseControllerIT.br6SecondActiveUseIsRefused` |
| BR7 | Devolução no hub de levantamento | `UseServiceTest.br7ReturnAtAnotherHubIsRefused` | `@BR7` em US04, `UseControllerIT.br7ReturnAtAnotherHubIsRefused` |
| BR8 | Sem coima abaixo de 10 min; coima por minuto a partir de 10 min, cobrada na devolução | `TariffTest.br8*`, `UseServiceTest.br8*`, `UseServiceTest.declinedFineEndsTheUseAndIsRecordedAsDeclined`, `UseServiceTest.paymentServiceOutageEndsTheUseAndRecordsTheFineAsOwed`, `UseServiceTariffTest.br8*` | `@BR8` em US04, US06 e US14 |
| BR1, BR9–BR12 | Transferências, telemetria, alerta de roubo, avarias, âmbito por papel | — | Por implementar (BR12 precisa da história de autenticação; na US10, criar e listar recebem a franquia no URL, mas ver uma subfrota e mudar o link só recebem a subfrota, por isso a verificação tem de a carregar; a tarifa da US14 recebe a franquia no URL) |

## Ainda em aberto

- BR7 com telemetria: hoje o residente indica o hub onde deixou a trotinete; falta confirmar com a
  localização enviada pelo simulador de frota.
- Valores «proposta» em `application.properties` (`alocar.pricing.*`): 0,05 €/min, coima 0,20 € por
  minuto de atraso a partir de 10 min, duração entre 10 e 480 min. Confirmar com o grupo.
- US01: ainda sem autenticação (palavra-passe/login fica para a história de autenticação). Códigos:
  link inexistente 404, link desativado 410, email já registado 409 (BR2).
- US10: a franquia existe na base de dados (V8, com a franquia de seed «Vale da Ria») mas ainda não se
  regista pela API (US16). Gerar um link novo substitui o anterior (o antigo passa a dar 404) e volta a
  abrir a adesão; desativar é idempotente e não afeta quem já aderiu. O nome da subfrota é único dentro
  da franquia (409 com `rule` = `SUBFLEET_NAME_TAKEN`), com até 100 caracteres. O token do link só é
  devolvido ao criar a subfrota e ao gerar um link novo, nunca nos `GET`. Gerar e desativar o link leem a
  subfrota com bloqueio da linha, para dois pedidos ao mesmo tempo não perderem uma das alterações.
  Falta a BR12: hoje qualquer pedido pode criar subfrotas e mudar os links de qualquer franquia; os
  endpoints ficam abertos até haver autenticação. Por decidir com o PO: nomes que só diferem em
  maiúsculas («Residência Central» e «RESIDÊNCIA CENTRAL») contam como duas subfrotas.
- US14: cada franquia pode definir a tarifa por minuto e a coima por minuto de atraso
  (`PUT /api/v1/franchises/{id}/tariff`, em cêntimos inteiros, de 0 a 10000 «proposta»); sem valores próprios usa os
  de `alocar.pricing.*`. O limiar de 10 min (BR8) e os limites de duração são iguais em todas. Uma utilização já
  começada mantém a coima que tinha no início («proposta»). Falta a BR12 (critério «Só altera a sua franquia»), que
  precisa da história de autenticação.
- Pagamento: `SandboxPaymentGateway` aprova tudo. Desde a US06 cada cobrança fica em `payments`
  (duração paga no levantamento e coima cobrada na devolução); uma coima recusada termina na mesma a
  utilização e fica registada como `DECLINED` (em dívida); o mesmo se o serviço de pagamentos falhar. Falta decidir com o grupo o que acontece a
  quem tem coimas em dívida (por exemplo, impedir nova utilização).
