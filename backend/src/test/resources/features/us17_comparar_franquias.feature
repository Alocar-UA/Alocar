# language: pt
@US17 @REQ_SCRUM-105
Funcionalidade: Comparar a utilização entre franquias (US17, UC7)
  Como franqueador, quero comparar a utilização entre franquias, para acompanhar a rede.

  Cada franquia tem uma linha com a soma das suas subfrotas, pela ordem das cidades, também quando
  ainda não tem residências. Sem indicar o período, os indicadores vão do primeiro dia do mês até hoje.

  @SCRUM-105
  Cenário: O franqueador vê a utilização e a receita de cada franquia lado a lado
    Dado que são 10:00 de segunda-feira
    E a franquia "Serra Azulada" com a residência "Residência Maré", onde 2 residentes levantam uma trotinete por 30 minutos
    E a franquia "Ribeira Clara" com a residência "Condomínio Azinhaga", onde 1 residente levanta uma trotinete por 40 minutos
    E a franquia "Vila Ventosa" ainda sem residências
    E que são 10:20 de segunda-feira
    Quando o franqueador consulta os indicadores da rede
    Então vê as franquias lado a lado:
      | franquia      | subfrotas | trotinetes | utilizações | minutos | receita | coimas pagas | coimas em dívida | recusados |
      | Ribeira Clara | 1         | 1          | 1           | 20      | 2,00 €  | 0,00 €       | 0,00 €           | 0         |
      | Serra Azulada | 1         | 2          | 2           | 40      | 3,00 €  | 0,00 €       | 0,00 €           | 0         |
      | Vila Ventosa  | 0         | 0          | 0           | 0       | 0,00 €  | 0,00 €       | 0,00 €           | 0         |

  @SCRUM-105 @BR12
  Cenário: Um franqueado não vê a rede nem os indicadores de outra franquia
    Quando o franqueado de "Vale da Ria" consulta os indicadores da rede
    Então a rede não lhe é mostrada por falta de permissão
    E os indicadores de "Porto Sereno" também lhe são recusados
