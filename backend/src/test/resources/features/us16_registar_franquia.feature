# language: pt
@US16 @BR12 @REQ_SCRUM-104
Funcionalidade: Registar franquias e convidar titulares e gestores (US16, BR12)
  Como franqueador, quero registar a franquia de uma cidade e convidar o seu titular,
  para que o franqueado e os gestores das residências entrem só no seu âmbito.

  Só há uma franquia por cidade, sem distinguir maiúsculas de minúsculas.

  @SCRUM-104
  Cenário: Registar uma franquia
    Quando o franqueador regista a franquia "Lagoa Serena" com o titular "titular@lagoa.exemplo"
    Então a franquia "Lagoa Serena" é criada com uma frota vazia
    E o titular é convidado a configurá-la com um link de ativação válido por 24 horas

  @SCRUM-104
  Esquema do Cenário: Cidade já com franquia
    Dado que o franqueador registou a franquia "Lagoa Serena" com o titular "titular@lagoa.exemplo"
    Quando o franqueador tenta registar outra franquia em "<cidade>" com o titular "outro@lagoa.exemplo"
    Então a franquia não é registada porque já existe uma franquia nesta cidade
    E o email "outro@lagoa.exemplo" fica livre para ser titular de outra franquia

    Exemplos:
      | cidade       |
      | Lagoa Serena |
      | LAGOA SERENA |

  @SCRUM-104
  Cenário: Fluxo completo de contas
    Quando o franqueador regista a franquia "Lagoa Serena" com o titular "titular@lagoa.exemplo"
    E o titular ativa a conta com a password "uma frase longa e secreta do titular"
    Então o titular entra como franqueado de "Lagoa Serena"
    Quando o franqueado cria a subfrota "Residência Maré" e convida o gestor "gestor@mare.exemplo"
    E o gestor ativa a conta com a password "uma frase longa e secreta do gestor"
    Então o gestor entra e só vê a subfrota "Residência Maré"

  @SCRUM-104
  Cenário: Um link de ativação expirado não ativa a conta
    Dado que o franqueador registou a franquia "Lagoa Serena" com o titular "titular@lagoa.exemplo"
    E que passaram 24 horas
    Quando o titular ativa a conta com a password "uma frase longa e secreta do titular"
    Então a conta não é ativada porque o link é inválido ou expirou
    E o titular não consegue entrar com a password "uma frase longa e secreta do titular"

  @SCRUM-104
  Cenário: O franqueado não pode registar franquias
    Quando o franqueado de "Vale da Ria" tenta registar a franquia "Lagoa Serena" com o titular "titular@lagoa.exemplo"
    Então a franquia não é registada por falta de permissão
