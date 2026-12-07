# language: pt
@US11 @REQ_SCRUM-99
Funcionalidade: Registar hubs e trotinetes e transferir trotinetes entre subfrotas (US11, UC8)
  Como franqueado, quero registar hubs e trotinetes e transferir trotinetes entre as subfrotas da
  minha cidade, para pôr a frota onde faz falta.

  Contexto:
    Dado a franquia de "Vale da Ria"
    E a franquia de "Porto Sereno"
    E que o franqueado de "Vale da Ria" criou a subfrota "Residência Ria Nova"
    E que o franqueado de "Vale da Ria" criou a subfrota "Condomínio Jardim do Rio"
    E que o franqueado de "Porto Sereno" criou a subfrota "Residência Farol Azul"

  @SCRUM-99
  Cenário: Registar um hub e uma trotinete
    Quando o franqueado regista o hub "Hub Ria Nova" com capacidade 2 na subfrota "Residência Ria Nova"
    E o franqueado adiciona uma trotinete ao hub "Hub Ria Nova"
    Então o hub "Hub Ria Nova" aparece na subfrota "Residência Ria Nova" com 1 trotinete
    E o hub "Hub Ria Nova" está sempre aberto
    E a trotinete adicionada fica disponível com um código gerado pelo sistema

  @SCRUM-99
  Esquema do Cenário: A capacidade do hub conta todas as trotinetes que lá estão
    Dado que o franqueado registou o hub "Hub Ria Nova" com capacidade 2 na subfrota "Residência Ria Nova"
    E que o hub "Hub Ria Nova" tem <trotinetes> trotinetes
    Quando o franqueado adiciona uma trotinete ao hub "Hub Ria Nova"
    Então <resultado>

    Exemplos:
      | trotinetes | resultado                                                  |
      | 1          | o hub "Hub Ria Nova" aparece na subfrota "Residência Ria Nova" com 2 trotinetes |
      | 2          | o pedido do franqueado é recusado com o motivo HUB_FULL    |

  @SCRUM-99
  Cenário: O nome do hub não se repete dentro da mesma franquia
    Dado que o franqueado registou o hub "Hub Central" com capacidade 4 na subfrota "Residência Ria Nova"
    Quando o franqueado regista o hub "Hub Central" com capacidade 4 na subfrota "Condomínio Jardim do Rio"
    Então o pedido do franqueado é recusado com o motivo HUB_NAME_TAKEN

  @SCRUM-99
  Cenário: Outra franquia pode ter um hub com o mesmo nome
    Dado que o franqueado registou o hub "Hub Central" com capacidade 4 na subfrota "Residência Ria Nova"
    Quando o franqueado regista o hub "Hub Central" com capacidade 4 na subfrota "Residência Farol Azul"
    Então o hub "Hub Central" aparece na subfrota "Residência Farol Azul" com 0 trotinetes

  @BR1 @SCRUM-99
  Cenário: Transferir uma trotinete para outra subfrota da mesma cidade
    Dado que o franqueado registou o hub "Hub Ria Nova" com capacidade 4 na subfrota "Residência Ria Nova"
    E que o franqueado registou o hub "Hub Jardim" com capacidade 4 na subfrota "Condomínio Jardim do Rio"
    E que o hub "Hub Ria Nova" tem 1 trotinete
    Quando o franqueado transfere a trotinete do hub "Hub Ria Nova" para o hub "Hub Jardim"
    Então o hub "Hub Jardim" aparece na subfrota "Condomínio Jardim do Rio" com 1 trotinete
    E o hub "Hub Ria Nova" aparece na subfrota "Residência Ria Nova" com 0 trotinetes
    E o histórico da trotinete mostra a transferência do hub "Hub Ria Nova" para o hub "Hub Jardim"

  @BR1 @BR12 @SCRUM-99
  Cenário: Não se transfere uma trotinete para outra cidade
    Dado que o franqueado registou o hub "Hub Ria Nova" com capacidade 4 na subfrota "Residência Ria Nova"
    E que o franqueado registou o hub "Hub Farol" com capacidade 4 na subfrota "Residência Farol Azul"
    E que o hub "Hub Ria Nova" tem 1 trotinete
    Quando o franqueado transfere a trotinete do hub "Hub Ria Nova" para o hub "Hub Farol"
    Então a transferência é recusada por falta de permissão
    E o hub "Hub Ria Nova" aparece na subfrota "Residência Ria Nova" com 1 trotinete
    E o histórico da trotinete está vazio

  @SCRUM-99
  Esquema do Cenário: Só se transferem trotinetes disponíveis
    Dado que o franqueado registou o hub "Hub Ria Nova" com capacidade 4 na subfrota "Residência Ria Nova"
    E que o franqueado registou o hub "Hub Jardim" com capacidade 4 na subfrota "Condomínio Jardim do Rio"
    E que o hub "Hub Ria Nova" tem 1 trotinete
    E a trotinete do hub "Hub Ria Nova" está <estado>
    Quando o franqueado transfere a trotinete do hub "Hub Ria Nova" para o hub "Hub Jardim"
    Então o pedido do franqueado é recusado com o motivo SCOOTER_NOT_AVAILABLE

    Exemplos:
      | estado        |
      | em uso        |
      | em manutenção |

  @SCRUM-99
  Cenário: Não se transfere para um hub cheio
    Dado que o franqueado registou o hub "Hub Ria Nova" com capacidade 4 na subfrota "Residência Ria Nova"
    E que o franqueado registou o hub "Hub Jardim" com capacidade 1 na subfrota "Condomínio Jardim do Rio"
    E que o hub "Hub Ria Nova" tem 1 trotinete
    E que o hub "Hub Jardim" tem 1 trotinete
    Quando o franqueado transfere a trotinete do hub "Hub Ria Nova" para o hub "Hub Jardim"
    Então o pedido do franqueado é recusado com o motivo HUB_FULL
