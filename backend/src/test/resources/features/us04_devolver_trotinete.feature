# language: pt
@US04 @REQ_SCRUM-92
Funcionalidade: Devolver a trotinete (US04, UC3)
  Como residente, quero devolver a trotinete no hub pela aplicação e ver se houve coima,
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
  Cenário: A trotinete tem de ser devolvida no hub onde foi levantada
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova Sul" às 12:30
    Então o pedido é recusado pela BR7
    E a trotinete "RN-01" fica em uso

  @SCRUM-92 @BR7 @BR8
  Esquema do Cenário: Trancar a trotinete no hub termina a utilização
    Dado o hub "Hub Ria Nova" está no mapa
    E que a trotinete "RN-01" saiu do hub às 09:00
    Quando a trotinete "RN-01" é trancada no hub "Hub Ria Nova" às <hora>, com a posição a 0 metros
    E o residente "Tiago" consulta a utilização
    Então a utilização termina com <atraso> minutos de atraso e coima de <coima>
    E a trotinete "RN-01" fica disponível

    Exemplos:
      | hora  | atraso | coima  |
      | 12:30 | 0      | 0,00 € |
      | 12:49 | 14     | 2,80 € |

  @SCRUM-92 @BR7
  Esquema do Cenário: Conta o hub em que a trotinete diz que está trancada, e não a posição
    Dado o hub "Hub Ria Nova" está no mapa
    E que são 08:40 de segunda-feira
    E que a trotinete "RN-01" esteve trancada no hub "Hub Ria Nova"
    E que a trotinete "RN-01" saiu do hub às 09:00
    Quando a trotinete "RN-01" é trancada no hub "<hub>" às 12:30, com a posição a <metros> metros
    Então a trotinete "RN-01" fica <estado>

    Exemplos:
      | hub              | metros | estado     |
      | Hub Ria Nova     | 60     | disponível |
      | Hub Ria Nova Sul | 30     | em uso     |

  @SCRUM-92 @BR7
  Cenário: Trancar a trotinete noutro hub não termina a utilização
    Dado o hub "Hub Ria Nova" está no mapa
    E que são 08:40 de segunda-feira
    E que a trotinete "RN-01" esteve trancada no hub "Hub Ria Nova"
    E que a trotinete "RN-01" saiu do hub às 09:00
    Quando a trotinete "RN-01" é trancada no hub "Hub Ria Nova Sul" às 12:30, com a posição a 300 metros
    E o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 12:30
    Então o pedido é recusado pela BR7
    E a trotinete "RN-01" fica em uso

  @SCRUM-92
  Cenário: Uma trotinete que deixou de enviar sinal devolve-se na aplicação
    Dado o hub "Hub Ria Nova" está no mapa
    E que a trotinete "RN-01" saiu do hub às 12:00
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 12:30
    Então a utilização termina com 0 minutos de atraso e coima de 0,00 €
    E a trotinete "RN-01" fica disponível
