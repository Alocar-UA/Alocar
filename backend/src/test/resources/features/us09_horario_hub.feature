# language: pt
@US09 @REQ_SCRUM-97
Funcionalidade: Definir o horário de funcionamento do hub (US09, UC6)
  Como gestor de residência, quero definir o horário de funcionamento do hub, para que só se
  levantem e devolvam trotinetes quando o espaço está aberto.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"

  @BR3 @SCRUM-97
  Esquema do Cenário: O novo horário decide em que dias e a que horas se levanta uma trotinete
    Dado que o gestor definiu o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    E que é <dia> às <hora>
    Quando o residente "Tiago" levanta a trotinete "RN-01" por 30 minutos
    Então o pedido é <resultado>

    Exemplos:
      | dia           | hora  | resultado         |
      | segunda-feira | 07:59 | recusado pela BR3 |
      | segunda-feira | 08:00 | aceite            |
      | sexta-feira   | 19:00 | aceite            |
      | sábado        | 10:00 | recusado pela BR3 |
      | domingo       | 10:00 | recusado pela BR3 |

  @BR5 @SCRUM-97
  Esquema do Cenário: A utilização tem de acabar antes do novo fecho
    Dado que o gestor definiu o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    E que é sexta-feira às 19:00
    Quando o residente "Tiago" levanta a trotinete "RN-01" por <minutos> minutos
    Então o pedido é <resultado>

    Exemplos:
      | minutos | resultado         |
      | 60      | aceite            |
      | 61      | recusado pela BR5 |

  @BR3 @BR5 @SCRUM-97
  Esquema do Cenário: Aberto 24 horas só em alguns dias
    Dado que o gestor definiu o hub "Hub Ria Nova" aberto 24 horas de segunda a sexta
    E que é <dia> às <hora>
    Quando o residente "Tiago" levanta a trotinete "RN-01" por <minutos> minutos
    Então o pedido é <resultado>

    Exemplos:
      | dia           | hora  | minutos | resultado         |
      | segunda-feira | 03:00 | 60      | aceite            |
      | sexta-feira   | 23:00 | 60      | aceite            |
      | sexta-feira   | 23:00 | 61      | recusado pela BR5 |
      | sábado        | 10:00 | 60      | recusado pela BR3 |

  @SCRUM-97
  Cenário: Voltar a ter o hub sempre aberto
    Dado que o gestor definiu o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    E que o gestor definiu o hub "Hub Ria Nova" como sempre aberto
    E que é domingo às 03:00
    Quando o residente "Tiago" levanta a trotinete "RN-01" por 30 minutos
    Então o pedido é aceite

  @SCRUM-97
  Esquema do Cenário: Um horário inválido é recusado
    Quando o gestor define o horário do hub "Hub Ria Nova" <dias> das <abertura> às <fecho>
    Então o horário é recusado

    Exemplos:
      | dias               | abertura | fecho |
      | de segunda a sexta | 20:00    | 08:00 |
      | de segunda a sexta | 08:00    | 08:00 |
      | de segunda a sexta | 07:10    | 20:00 |
      | de segunda a sexta | 08:00    | 19:50 |
      | em nenhum dia      | 08:00    | 20:00 |

  @SCRUM-97
  Cenário: Uma utilização em curso que acaba depois do novo fecho fica com aviso
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 18:00 por 240 minutos
    Quando o gestor define o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    Então o horário é aceite
    E a utilização de "Tiago" fica com o aviso de que o hub fecha antes do fim previsto

  @SCRUM-97
  Cenário: O aviso desaparece se o horário voltar a cobrir a utilização
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 18:00 por 240 minutos
    E que o gestor definiu o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    Quando o gestor define o horário do hub "Hub Ria Nova" todos os dias das 07:00 às 23:00
    Então a utilização de "Tiago" fica sem aviso

  @SCRUM-97
  Cenário: A utilização em curso não é afetada e devolve-se depois do novo fecho
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 18:00 por 240 minutos
    E que o gestor definiu o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 22:00
    Então a utilização termina com 0 minutos de atraso e coima de 0,00 €
    E a trotinete "RN-01" fica disponível

  @BR12 @SCRUM-361
  Cenário: O gestor só altera o horário dos hubs da sua residência
    Dado a residência "Residência Farol Azul" com o hub "Hub Farol Azul" aberto das 07:00 às 23:00
    Quando o gestor da residência "Residência Ria Nova" define o horário do hub "Hub Farol Azul" de segunda a sexta das 08:00 às 20:00
    Então o horário é recusado por falta de permissão
    E o hub "Hub Farol Azul" mantém o horário das 07:00 às 23:00
    Quando o gestor da residência "Residência Ria Nova" define o horário do hub "Hub Ria Nova" de segunda a sexta das 08:00 às 20:00
    Então o horário é aceite
