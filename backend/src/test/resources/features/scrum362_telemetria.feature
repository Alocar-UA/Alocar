# language: pt
@REQ_SCRUM-362
Funcionalidade: Receber a telemetria das trotinetes (SCRUM-362, BR9)
  Cada trotinete envia a sua posição de 5 em 5 segundos pelo broker MQTT (simulador de frota). O backend
  guarda as leituras e a última posição de cada trotinete; uma avaria que a trotinete deteta abre um
  ticket de manutenção, como uma avaria reportada por um residente (US07, BR11).

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E que são 08:35 de segunda-feira

  @SCRUM-362 @BR9
  Cenário: A leitura de uma trotinete fica guardada e passa a ser a sua última posição
    Quando a trotinete "RN-01" envia uma leitura às 08:35
    Então a última posição da trotinete "RN-01" é a das 08:35
    E a trotinete "RN-01" tem 1 leitura guardada

  @SCRUM-362 @BR9
  Cenário: Uma leitura repetida ou mais antiga não muda a posição
    Dado que a trotinete "RN-01" enviou uma leitura às 08:36
    Quando a trotinete "RN-01" envia uma leitura às 08:36
    E a trotinete "RN-01" envia uma leitura às 08:35
    Então a última posição da trotinete "RN-01" é a das 08:36
    E a trotinete "RN-01" tem 1 leitura guardada

  @SCRUM-362 @BR11
  Cenário: Uma avaria detetada pela trotinete abre um ticket de manutenção
    Quando a trotinete "RN-01" deteta a avaria "BRAKE_WEAR"
    Então a trotinete "RN-01" fica em manutenção
    E o franqueado vê o ticket da trotinete "RN-01" nos tickets abertos

  @SCRUM-362 @BR11
  Cenário: Uma avaria detetada durante a utilização deixa a trotinete em manutenção quando é devolvida
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    Quando a trotinete "RN-01" deteta a avaria "BRAKE_WEAR"
    Então a trotinete "RN-01" fica em uso
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 09:00
    Então a trotinete "RN-01" fica em manutenção
    E o franqueado vê o ticket da trotinete "RN-01" nos tickets abertos

  @SCRUM-362 @BR11
  Cenário: A mesma avaria não abre um segundo ticket
    Dado que a trotinete "RN-01" detetou a avaria "BRAKE_WEAR"
    Quando a trotinete "RN-01" deteta a avaria "BRAKE_WEAR"
    Então a trotinete "RN-01" tem 1 ticket aberto
