# language: pt
@US15 @REQ_SCRUM-103
Funcionalidade: Ver a utilização e a receita por subfrota (US15, UC7)
  Como franqueado, quero ver a utilização e a receita por subfrota, para saber onde faltam trotinetes.

  Um pedido recusado por falta de trotinetes é um levantamento recusado porque a trotinete escolhida
  já não está disponível (em uso ou em manutenção). Sem indicar o período, os indicadores vão do
  primeiro dia do mês até hoje.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E o residente "Rita" da residência "Residência Ria Nova"
    E a residência "Residência Salinas" com o hub "Hub Salinas" aberto das 07:00 às 23:00
    E a trotinete "SA-01" disponível no hub "Hub Salinas"
    E a trotinete "SA-02" disponível no hub "Hub Salinas"
    E o residente "Hugo" da residência "Residência Salinas"
    E a residência "Condomínio Jardim do Rio" com o hub "Hub Jardim" aberto das 07:00 às 23:00
    E a trotinete "JR-01" disponível no hub "Hub Jardim"

  @SCRUM-103
  Cenário: O franqueado vê a utilização, a receita, as coimas e os pedidos recusados de cada subfrota
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:00 por 60 minutos
    E o residente "Rita" levanta a trotinete "RN-01" por 30 minutos
    E o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 09:15
    E o residente "Hugo" tem a trotinete "SA-01" desde as 10:00 por 30 minutos
    E que são 10:20 de segunda-feira
    Quando o franqueado consulta os indicadores
    Então vê os indicadores por subfrota:
      | subfrota                 | trotinetes | utilizações | minutos | receita | coimas pagas | coimas em dívida | recusados |
      | Condomínio Jardim do Rio | 1          | 0           | 0       | 0,00 €  | 0,00 €       | 0,00 €           | 0         |
      | Residência Ria Nova      | 1          | 1           | 75      | 3,00 €  | 3,00 €       | 0,00 €           | 1         |
      | Residência Salinas       | 2          | 1           | 20      | 1,50 €  | 0,00 €       | 0,00 €           | 0         |

  @SCRUM-103 @BR12
  Cenário: O franqueado só vê as subfrotas da sua franquia
    Dado outra franquia com a residência "Residência Farol Azul", onde hoje houve uma utilização e um pedido recusado
    Quando o franqueado consulta os indicadores
    Então só vê as subfrotas:
      | Condomínio Jardim do Rio |
      | Residência Ria Nova      |
      | Residência Salinas       |
    E o franqueado da outra franquia só vê a "Residência Farol Azul", com 1 utilização e 1 pedido recusado por falta de trotinetes

  @BR12 @SCRUM-361
  Cenário: Um franqueado não vê os indicadores de outra franquia
    Quando o franqueado de outra cidade consulta os indicadores
    Então os indicadores não são mostrados por falta de permissão

  @SCRUM-103 @BR3
  Cenário: Um levantamento recusado por a trotinete já estar em uso conta como falta de trotinetes
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:00 por 60 minutos
    Quando o residente "Rita" levanta a trotinete "RN-01" por 30 minutos
    E o franqueado consulta os indicadores
    Então o pedido é recusado pela BR3
    E a "Residência Ria Nova" tem 1 utilização e 1 pedido recusado por falta de trotinetes

  @SCRUM-103
  Esquema do Cenário: Um levantamento recusado por outra regra não conta como falta de trotinetes
    Dado que são <hora> de segunda-feira
    Quando o residente "<residente>" levanta a trotinete "RN-01" por <minutos> minutos
    E o franqueado consulta os indicadores
    Então o pedido é recusado pela <regra>
    E a "Residência Ria Nova" tem 0 utilizações e 0 pedidos recusados por falta de trotinetes

    Exemplos:
      | hora  | residente | minutos | regra |
      | 06:30 | Tiago     | 30      | BR3   |
      | 10:00 | Hugo      | 30      | BR2   |
      | 10:00 | Tiago     | 5       | BR4   |
      | 22:30 | Tiago     | 60      | BR5   |

  @SCRUM-103
  Esquema do Cenário: Só conta o que aconteceu no período consultado
    Dado o residente "Tiago" tem a trotinete "RN-01" desde as 08:00 por 60 minutos
    E o residente "Rita" levanta a trotinete "RN-01" por 30 minutos
    Quando o franqueado consulta os indicadores de <de> a <até>
    Então a "Residência Ria Nova" tem <utilizações> utilizações e <recusados> pedidos recusados por falta de trotinetes

    Exemplos:
      | de         | até        | utilizações | recusados |
      | 01/11/2026 | 22/11/2026 | 0           | 0         |
      | 23/11/2026 | 23/11/2026 | 1           | 1         |
      | 24/11/2026 | 30/11/2026 | 0           | 0         |
