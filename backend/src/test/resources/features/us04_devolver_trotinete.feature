# language: pt
@US04 @REQ_SCRUM-92
Funcionalidade: Devolver a trotinete (US04, UC3)
  Como residente, quero devolver a trotinete trancando-a no hub e ver se houve coima,
  para não ter surpresas.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a residência "Residência Ria Nova" com o hub "Hub Ria Nova Sul" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 240 minutos

  @SCRUM-92
  Cenário: Devolver a tempo não tem coima
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 12:30
    Então a utilização termina com 0 minutos de atraso e coima de 0,00 €
    E a trotinete "RN-01" fica disponível

  @SCRUM-92 @BR8
  Esquema do Cenário: A coima começa aos 10 minutos de atraso e cresce com o atraso
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às <devolução>
    Então a utilização termina com <atraso> minutos de atraso e coima de <coima>

    Exemplos:
      | devolução | atraso | coima  |
      | 12:44     | 9      | 0,00 € |
      | 12:45     | 10     | 2,00 € |
      | 12:49     | 14     | 2,80 € |

  @SCRUM-92 @BR7
  Cenário: Trancar a trotinete noutro hub não termina a utilização
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova Sul" às 12:20
    Então a utilização continua em curso
    E a trotinete "RN-01" fica em uso
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 12:30
    Então a utilização termina com 0 minutos de atraso e coima de 0,00 €

  @SCRUM-92 @BR7
  Cenário: Enquanto não se destranca a trotinete, a utilização continua
    Quando a trotinete "RN-01" continua trancada no hub "Hub Ria Nova" às 08:36
    E o residente "Tiago" consulta a utilização
    Então a utilização continua em curso

  @SCRUM-92 @BR7
  Cenário: Depois de destrancada, só a tranca termina a utilização
    Dado que a trotinete "RN-01" foi destrancada às 08:36
    Quando o residente "Tiago" pede para terminar a utilização sem trancar a trotinete
    Então o pedido é recusado pela BR7
    E a trotinete "RN-01" fica em uso

  # «proposta»: os 5 minutos esperam pela decisão do grupo (docs/po-decisions.md, pergunta 9).
  @SCRUM-92 @BR7
  Cenário: Menos de 5 minutos sem sinal não termina a utilização
    Dado que a trotinete "RN-01" foi destrancada às 12:00
    Quando passam 4 minutos em que só a trotinete "RN-01" não dá sinal
    E o residente "Tiago" consulta a utilização
    Então a utilização continua em curso

  # Se nenhuma trotinete dá sinal, o problema não é da que está em uso.
  @SCRUM-92 @BR7
  Cenário: Sem sinal de nenhuma trotinete, a utilização continua
    Dado que a trotinete "RN-01" foi destrancada às 12:00
    Quando passam 6 minutos sem sinal de nenhuma trotinete
    E o residente "Tiago" consulta a utilização
    Então a utilização continua em curso

  @SCRUM-92 @BR7 @BR8 @BR11
  Esquema do Cenário: Com 5 minutos sem sinal, a utilização termina na última leitura e o franqueado é avisado
    Dado que a trotinete "RN-01" foi destrancada às 08:36
    E que a última leitura da trotinete "RN-01" foi às <leitura>
    Quando passam 5 minutos em que só a trotinete "RN-01" não dá sinal
    E o residente "Tiago" consulta a utilização
    Então a utilização termina com <atraso> minutos de atraso e coima de <coima>
    E a utilização terminou por falta de sinal
    E a trotinete "RN-01" fica em manutenção
    E o franqueado vê o ticket da trotinete "RN-01" nos tickets abertos

    Exemplos:
      | leitura | atraso | coima  |
      | 12:00   | 0      | 0,00 € |
      | 12:44   | 9      | 0,00 € |
      | 12:45   | 10     | 2,00 € |
