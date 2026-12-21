# language: pt
@US13 @REQ_SCRUM-101
Funcionalidade: Abrir ticket de manutenção a partir das avarias (US13, UC9)
  Como franqueado, quero que as avarias reportadas abram um ticket de manutenção, para reparar as
  trotinetes a tempo.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E que são 08:35 de segunda-feira

  @SCRUM-101 @BR11
  Cenário: Avaria abre ticket com prazo
    Quando o residente "Tiago" reporta uma avaria na trotinete "RN-01": "Travão traseiro não trava"
    Então é aberto um ticket de manutenção com prazo de 48 horas
    E o franqueado vê o ticket da trotinete "RN-01" nos tickets abertos

  @SCRUM-101 @BR11
  Cenário: Fechar o ticket
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    Quando o técnico repara a trotinete e fecha o ticket
    Então a trotinete "RN-01" fica disponível
    E o franqueado já não vê o ticket da trotinete "RN-01" nos tickets abertos

  @SCRUM-101 @BR11
  Cenário: Trotinete só volta a ser usada com o ticket fechado
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    Quando o residente "Tiago" levanta a trotinete "RN-01" por 30 minutos
    Então o pedido é recusado pela BR3

  @SCRUM-101 @BR11
  Cenário: Com o ticket fechado, a trotinete volta a ser levantada
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    E que o técnico fechou o ticket
    Quando o residente "Tiago" levanta a trotinete "RN-01" por 30 minutos
    Então a utilização começa com fim previsto às 09:05

  @SCRUM-101
  Cenário: Um ticket fechado não volta a ser fechado
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    E que o técnico fechou o ticket
    Quando o técnico repara a trotinete e fecha o ticket
    Então o pedido é recusado pela TICKET_CLOSED

  @SCRUM-101 @BR11
  Cenário: O ticket de uma trotinete perdida fecha-se e ela continua fora da frota
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    E que a trotinete "RN-01" detetou a avaria "BRAKE_WEAR"
    E que a trotinete "RN-01" do residente "Tiago" foi dada como perdida ao fim de 48 horas
    Quando o franqueado fecha o ticket da trotinete "RN-01"
    Então o pedido é aceite
    E a trotinete "RN-01" fica retirada
    E o franqueado já não vê o ticket da trotinete "RN-01" nos tickets abertos

  @SCRUM-101 @BR12
  Cenário: O gestor acompanha os tickets da sua residência, mas não os fecha
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    Quando o gestor da residência "Residência Ria Nova" tenta fechar o ticket
    Então o ticket não é fechado por falta de permissão
    E o gestor da residência "Residência Ria Nova" vê o ticket da trotinete "RN-01" nos tickets abertos
    E a trotinete "RN-01" fica em manutenção

  @SCRUM-101 @BR12
  Cenário: Um franqueado não fecha os tickets de outra cidade
    Dado que o residente "Tiago" reportou uma avaria na trotinete "RN-01"
    Quando o franqueado de outra cidade tenta fechar o ticket
    Então o ticket não é fechado por falta de permissão
    E a trotinete "RN-01" fica em manutenção
