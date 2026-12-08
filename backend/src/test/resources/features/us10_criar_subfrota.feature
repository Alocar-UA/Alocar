# language: pt
@US10 @REQ_SCRUM-98
Funcionalidade: Criar subfrota e gerar o link de adesão (US10, UC8)
  Como franqueado, quero criar uma subfrota para cada residência ou condomínio cliente e gerar o seu
  link de adesão, para crescer sem criar outra frota.

  Contexto:
    Dado a franquia de "Vale da Ria"
    E a franquia de "Porto Sereno"

  @SCRUM-98
  Cenário: Criar uma subfrota
    Quando o franqueado de "Vale da Ria" cria a subfrota "Residência Ria Nova"
    Então a subfrota "Residência Ria Nova" aparece nas subfrotas da franquia de "Vale da Ria"
    E a subfrota "Residência Ria Nova" fica com o link de adesão ativo

  @SCRUM-98
  Cenário: Não pode haver duas subfrotas com o mesmo nome na mesma franquia
    Dado que o franqueado de "Vale da Ria" criou a subfrota "Residência Ria Nova"
    Quando o franqueado de "Vale da Ria" cria a subfrota "Residência Ria Nova"
    Então a subfrota não é criada porque o nome já existe na franquia
    E a franquia de "Vale da Ria" tem uma só subfrota "Residência Ria Nova"

  @SCRUM-98
  Cenário: Franquias diferentes podem ter subfrotas com o mesmo nome
    Dado que o franqueado de "Vale da Ria" criou a subfrota "Residência Central"
    Quando o franqueado de "Porto Sereno" cria a subfrota "Residência Central"
    Então a subfrota "Residência Central" aparece nas subfrotas da franquia de "Porto Sereno"

  @SCRUM-98
  Cenário: Gerar o link de adesão substitui o anterior
    Dado que o franqueado de "Vale da Ria" criou a subfrota "Residência Ria Nova"
    Quando o franqueado gera um link de adesão novo para a "Residência Ria Nova"
    Então a subfrota "Residência Ria Nova" fica com o link de adesão ativo
    E "Marta Lopes" consegue criar conta pelo link da "Residência Ria Nova"
    E o link antigo da "Residência Ria Nova" deixa de existir

  @SCRUM-98
  Cenário: Desativar o link
    Dado que o franqueado de "Vale da Ria" criou a subfrota "Residência Ria Nova"
    Quando o franqueado desativa o link de adesão da "Residência Ria Nova"
    Então a subfrota "Residência Ria Nova" fica com o link de adesão desativado
    E "Marta Lopes" não consegue criar conta pelo link da "Residência Ria Nova" porque está desativado

  @SCRUM-98
  Cenário: Gerar um link novo volta a abrir a adesão depois de desativada
    Dado que o franqueado de "Vale da Ria" criou a subfrota "Residência Ria Nova"
    E que o franqueado desativou o link de adesão da "Residência Ria Nova"
    Quando o franqueado gera um link de adesão novo para a "Residência Ria Nova"
    Então a subfrota "Residência Ria Nova" fica com o link de adesão ativo
    E "Marta Lopes" consegue criar conta pelo link da "Residência Ria Nova"

  @BR12 @SCRUM-361
  Cenário: Um franqueado não gere outra franquia
    Dado que o franqueado de "Porto Sereno" criou a subfrota "Residência Farol Azul"
    Quando o franqueado de "Vale da Ria" cria a subfrota "Residência Ria Nova" na franquia de "Porto Sereno"
    Então o pedido é recusado por falta de permissão
    E a franquia de "Porto Sereno" não tem a subfrota "Residência Ria Nova"
    Quando o franqueado de "Vale da Ria" desativa o link de adesão da "Residência Farol Azul"
    Então o pedido é recusado por falta de permissão
    E a subfrota "Residência Farol Azul" fica com o link de adesão ativo
