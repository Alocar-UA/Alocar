# language: pt
@US14 @REQ_SCRUM-102
Funcionalidade: Definir a tarifa por minuto e a coima por atraso (US14, UC8)
  Como franqueado, quero definir a tarifa por minuto e a coima por atraso da minha cidade.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"

  @SCRUM-102 @BR4
  Cenário: Uma utilização nova paga a tarifa definida pelo franqueado
    Dado que são 08:35 de segunda-feira
    Quando o franqueado define a tarifa de 10 cêntimos por minuto e a coima de 30 cêntimos por minuto
    E o residente "Tiago" levanta a trotinete "RN-01" por 60 minutos
    Então a utilização começa com fim previsto às 09:35
    E o residente pagou 6,00 €

  @SCRUM-102 @BR8
  Esquema do Cenário: Uma utilização nova usa a coima definida pelo franqueado
    Dado que o franqueado definiu a tarifa de 10 cêntimos por minuto e a coima de 30 cêntimos por minuto
    E o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 60 minutos
    Quando o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às <devolução>
    Então a utilização termina com <atraso> minutos de atraso e coima de <coima>

    Exemplos:
      | devolução | atraso | coima  |
      | 09:44     | 9      | 0,00 € |
      | 09:45     | 10     | 3,00 € |

  @SCRUM-102 @BR8
  Cenário: Uma utilização já começada mantém a coima que tinha no início
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 60 minutos
    Quando o franqueado define a tarifa de 10 cêntimos por minuto e a coima de 30 cêntimos por minuto
    E o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 09:45
    Então a utilização termina com 10 minutos de atraso e coima de 2,00 €

  @SCRUM-102
  Esquema do Cenário: Valores inválidos são recusados e a tarifa não muda
    Dado que o franqueado definiu a tarifa de 10 cêntimos por minuto e a coima de 30 cêntimos por minuto
    Quando o franqueado define a tarifa de <tarifa> cêntimos por minuto e a coima de <coima> cêntimos por minuto
    Então os valores são recusados
    E a tarifa continua em 10 cêntimos por minuto e a coima em 30 cêntimos por minuto

    Exemplos:
      | tarifa | coima |
      | -1     | 20    |
      | 5      | -1    |
      | 10001  | 20    |
      | 5      | 10001 |

  @BR12 @SCRUM-361
  Cenário: Um franqueado não gere outra franquia
    Dado que o franqueado definiu a tarifa de 10 cêntimos por minuto e a coima de 30 cêntimos por minuto
    Quando o franqueado de outra cidade define a tarifa de 1 cêntimos por minuto e a coima de 1 cêntimos por minuto
    Então a tarifa não é alterada por falta de permissão
    E a tarifa continua em 10 cêntimos por minuto e a coima em 30 cêntimos por minuto
