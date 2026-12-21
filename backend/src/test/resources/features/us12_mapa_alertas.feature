# language: pt
@US12 @REQ_SCRUM-100
Funcionalidade: Mapa das trotinetes em tempo real e alertas (US12, UC10)
  Como franqueado, quero ver as trotinetes no mapa e ser avisado quando algo corre mal, para agir a
  tempo. A BR10 foi revista com o Pedro (à espera do PO): a velocidade acima de 35 km/h abre um alerta
  de excesso de velocidade (avaria ou limitador alterado); o possível roubo é uma trotinete disponível
  a mais de 50 m do seu hub. Uma trotinete que o residente não devolve há 48 horas pode ser dada como
  perdida («proposta»). O gestor da residência só consulta (BR12).

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E o hub "Hub Ria Nova" está no mapa
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E que são 08:35 de segunda-feira

  @SCRUM-100 @BR9
  Cenário: O franqueado vê cada trotinete na posição da última leitura
    Quando a trotinete "RN-01" envia uma leitura a 20 metros do hub a 0 km/h
    Então o franqueado vê a trotinete "RN-01" no mapa a 20 metros do hub
    E o gestor da residência "Residência Ria Nova" vê a trotinete "RN-01" no mapa a 20 metros do hub

  @SCRUM-100 @BR10
  Cenário: Uma trotinete disponível a 49 metros do hub não gera alerta
    Quando a trotinete "RN-01" envia uma leitura a 49 metros do hub a 0 km/h
    Então a trotinete "RN-01" fica disponível
    E o franqueado não vê alertas da trotinete "RN-01"

  @SCRUM-100 @BR10
  Cenário: Uma trotinete disponível a 51 metros do hub é um possível roubo
    Quando a trotinete "RN-01" envia uma leitura a 51 metros do hub a 0 km/h
    Então a trotinete "RN-01" fica em possível roubo
    E o franqueado vê um alerta de possível roubo da trotinete "RN-01"

  @SCRUM-100 @BR10
  Cenário: De volta ao hub, o alerta de possível roubo fecha sozinho
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    Quando passam 5 segundos
    E a trotinete "RN-01" envia uma leitura a 10 metros do hub a 0 km/h
    Então a trotinete "RN-01" fica disponível
    E o franqueado não vê alertas da trotinete "RN-01"

  @SCRUM-100 @BR10
  Cenário: O franqueado segue o percurso da trotinete desde o alerta
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    Quando passam 5 segundos
    E a trotinete "RN-01" envia uma leitura a 400 metros do hub a 15 km/h
    Então o percurso do alerta da trotinete "RN-01" tem 2 leituras

  @SCRUM-100 @BR10
  Cenário: A trotinete encontrada volta a estar disponível
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    Quando o franqueado marca a trotinete "RN-01" como recuperada
    Então a trotinete "RN-01" fica disponível
    E o franqueado não vê alertas da trotinete "RN-01"

  @SCRUM-100 @BR10 @BR11
  Cenário: A trotinete encontrada com um ticket aberto fica em manutenção
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    E que a trotinete "RN-01" detetou a avaria "BRAKE_WEAR"
    Quando o franqueado marca a trotinete "RN-01" como recuperada
    Então a trotinete "RN-01" fica em manutenção
    E a trotinete "RN-01" tem 1 ticket aberto

  @SCRUM-100 @BR10 @BR11
  Cenário: De volta ao hub com um ticket aberto, a trotinete fica em manutenção
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    E que a trotinete "RN-01" detetou a avaria "BRAKE_WEAR"
    Quando passam 5 segundos
    E a trotinete "RN-01" envia uma leitura a 10 metros do hub a 0 km/h
    Então a trotinete "RN-01" fica em manutenção
    E o franqueado não vê alertas da trotinete "RN-01"

  @SCRUM-100 @BR10
  Cenário: A trotinete que não aparece é dada como perdida e sai da frota
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    Quando o franqueado marca a trotinete "RN-01" como perdida
    Então a trotinete "RN-01" fica retirada

  @SCRUM-100 @BR10
  Cenário: A 35 km/h não há alerta de velocidade
    Quando a trotinete "RN-01" envia uma leitura a 20 metros do hub a 35 km/h
    Então o franqueado não vê alertas da trotinete "RN-01"

  @SCRUM-100 @BR10
  Cenário: Acima de 35 km/h abre um alerta de excesso de velocidade
    Quando a trotinete "RN-01" envia uma leitura a 20 metros do hub a 36 km/h
    Então o franqueado vê um alerta de excesso de velocidade da trotinete "RN-01"
    E a trotinete "RN-01" fica disponível

  @SCRUM-100 @BR10 @BR11
  Cenário: O excesso de velocidade manda a trotinete para manutenção
    Dado que a trotinete "RN-01" enviou uma leitura a 36 km/h
    Quando o franqueado abre um ticket a partir do alerta da trotinete "RN-01"
    Então a trotinete "RN-01" fica em manutenção
    E o franqueado vê o ticket da trotinete "RN-01" nos tickets abertos

  @SCRUM-100 @BR12
  Cenário: O gestor vê os alertas da residência, mas não os trata
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    Quando o gestor da residência "Residência Ria Nova" tenta marcar a trotinete "RN-01" como recuperada
    Então a ação é recusada por falta de permissão
    E o gestor da residência "Residência Ria Nova" vê um alerta de possível roubo da trotinete "RN-01"
    E a trotinete "RN-01" fica em possível roubo

  @SCRUM-100 @BR12
  Cenário: Só o franqueado vê o percurso de um possível roubo
    Dado que a trotinete "RN-01" enviou uma leitura a 300 metros do hub
    Quando o gestor da residência "Residência Ria Nova" pede o percurso do alerta da trotinete "RN-01"
    Então a ação é recusada por falta de permissão
    Quando o franqueado de outra cidade pede o percurso do alerta da trotinete "RN-01"
    Então a ação é recusada por falta de permissão

  @SCRUM-100 @BR8
  Cenário: Com 47 horas e 59 minutos de atraso a trotinete ainda não pode ser dada como perdida
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    Quando passam 47 horas e 59 minutos depois do fim previsto
    E o franqueado dá como perdida a trotinete "RN-01" do residente "Tiago"
    Então o pedido é recusado pela USE_NOT_LOST_YET

  @SCRUM-100 @BR8
  Cenário: Ao fim de 48 horas de atraso a trotinete é dada como perdida e o residente paga as coimas
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    Quando passam 48 horas depois do fim previsto
    Então o franqueado vê a trotinete "RN-01" como não devolvida
    Quando o franqueado dá como perdida a trotinete "RN-01" do residente "Tiago"
    Então a trotinete "RN-01" fica retirada
    E o residente "Tiago" pagou a coima por atraso de 50,00 € e a coima por perda de 300,00 €

  @SCRUM-100 @BR8
  Cenário: A trotinete devolvida inteira dentro de 14 dias não paga a coima por perda
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    E que a trotinete "RN-01" do residente "Tiago" foi dada como perdida ao fim de 48 horas
    Quando passam 14 dias
    E o franqueado perdoa a coima por perda da trotinete "RN-01" do residente "Tiago"
    Então o pedido é aceite
    E a coima por perda do residente "Tiago" foi devolvida
    E a trotinete "RN-01" fica disponível

  @SCRUM-100 @BR8
  Cenário: Com o hub cheio a coima por perda é perdoada na mesma e a trotinete volta quando houver lugar
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    E que a trotinete "RN-01" do residente "Tiago" foi dada como perdida ao fim de 48 horas
    E que o hub da trotinete "RN-01" ficou cheio
    Quando o franqueado perdoa a coima por perda da trotinete "RN-01" do residente "Tiago"
    Então o pedido é aceite
    E a coima por perda do residente "Tiago" foi devolvida
    E a trotinete "RN-01" fica retirada
    Quando o franqueado põe de volta no hub a trotinete "RN-01" do residente "Tiago"
    Então o pedido é recusado pela HUB_FULL
    Quando o hub da trotinete "RN-01" fica com um lugar livre
    E o franqueado põe de volta no hub a trotinete "RN-01" do residente "Tiago"
    Então o pedido é aceite
    E a trotinete "RN-01" fica disponível

  @SCRUM-100 @BR8 @BR11
  Cenário: A trotinete perdida que volta com um ticket aberto fica em manutenção
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    E que a trotinete "RN-01" detetou a avaria "BRAKE_WEAR"
    E que a trotinete "RN-01" do residente "Tiago" foi dada como perdida ao fim de 48 horas
    Quando o franqueado perdoa a coima por perda da trotinete "RN-01" do residente "Tiago"
    Então o pedido é aceite
    E a coima por perda do residente "Tiago" foi devolvida
    E a trotinete "RN-01" fica em manutenção
    E a trotinete "RN-01" tem 1 ticket aberto

  @SCRUM-100 @BR8 @BR11
  Cenário: A trotinete que esperou por um lugar no hub com um ticket aberto fica em manutenção
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    E que a trotinete "RN-01" detetou a avaria "BRAKE_WEAR"
    E que a trotinete "RN-01" do residente "Tiago" foi dada como perdida ao fim de 48 horas
    E que o hub da trotinete "RN-01" ficou cheio
    Quando o franqueado perdoa a coima por perda da trotinete "RN-01" do residente "Tiago"
    Então a trotinete "RN-01" fica retirada
    Quando o hub da trotinete "RN-01" fica com um lugar livre
    E o franqueado põe de volta no hub a trotinete "RN-01" do residente "Tiago"
    Então o pedido é aceite
    E a trotinete "RN-01" fica em manutenção

  @SCRUM-100 @BR8
  Cenário: Depois de 14 dias a coima por perda já não é perdoada
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    E que a trotinete "RN-01" do residente "Tiago" foi dada como perdida ao fim de 48 horas
    Quando passam 14 dias e 1 minuto
    E o franqueado perdoa a coima por perda da trotinete "RN-01" do residente "Tiago"
    Então o pedido é recusado pela LOSS_WAIVER_EXPIRED

  @SCRUM-100 @BR12
  Cenário: O gestor vê a trotinete não devolvida, mas não a dá como perdida
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 30 minutos
    Quando passam 48 horas depois do fim previsto
    E o gestor da residência "Residência Ria Nova" tenta dar como perdida a trotinete "RN-01" do residente "Tiago"
    Então a ação é recusada por falta de permissão
    E o gestor da residência "Residência Ria Nova" vê a trotinete "RN-01" como não devolvida
