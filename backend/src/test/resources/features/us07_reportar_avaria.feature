# language: pt
@US07 @REQ_SCRUM-95
Funcionalidade: Reportar uma avaria (US07, UC5)
  Como residente, quero reportar uma avaria, para que a trotinete seja reparada.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E que são 08:35 de segunda-feira

  @SCRUM-95 @BR11
  Cenário: Reportar a avaria de uma trotinete disponível
    Quando o residente "Tiago" reporta uma avaria na trotinete "RN-01": "Travão traseiro não trava"
    Então a avaria fica registada num ticket de manutenção
    E a trotinete "RN-01" fica em manutenção

  @SCRUM-95 @BR11
  Cenário: Uma trotinete em manutenção não pode ser levantada
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    Quando o residente "Tiago" levanta a trotinete "RN-01" por 30 minutos
    Então o pedido é recusado pela BR3

  @SCRUM-95
  Cenário: Só se reporta a avaria de uma trotinete disponível
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    Quando o residente "Tiago" reporta uma avaria na trotinete "RN-01": "Pneu furado"
    Então o pedido é recusado pela SCOOTER_NOT_AVAILABLE
    E a trotinete "RN-01" fica em uso

  @SCRUM-95 @BR2
  Cenário: Não se reporta a avaria de uma trotinete de outra residência
    Dado a residência "Residência Salinas" com o hub "Hub Salinas" aberto das 07:00 às 23:00
    E a trotinete "SA-01" disponível no hub "Hub Salinas"
    Quando o residente "Tiago" reporta uma avaria na trotinete "SA-01": "Guiador solto"
    Então o pedido é recusado pela BR2
    E a trotinete "SA-01" fica disponível
