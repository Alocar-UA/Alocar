# language: pt
@US08 @REQ_SCRUM-96
Funcionalidade: Ter o link de adesão da minha residência (US08, UC8)
  Como gestor de residência, quero ter o link de adesão da minha residência, para o partilhar com os
  residentes.

  Contexto:
    Dado a franquia de "Vale da Ria"
    E que o franqueado de "Vale da Ria" criou a subfrota "Residência Ria Nova"
    E que o franqueado de "Vale da Ria" criou a subfrota "Residência Salinas"
    E a "Residência Ria Nova" tem um gestor

  @SCRUM-96
  Cenário: Ver o link de adesão
    Quando o gestor da "Residência Ria Nova" abre a sua residência
    Então vê o link de adesão da "Residência Ria Nova" para partilhar
    E "Marta Lopes" cria conta com o link que o gestor partilhou e fica na "Residência Ria Nova"

  @SCRUM-96
  Cenário: Depois de um link novo, o gestor vê o novo
    Dado que o gestor da "Residência Ria Nova" partilhou o link de adesão
    Quando o franqueado gera um link de adesão novo para a "Residência Ria Nova"
    E o gestor da "Residência Ria Nova" abre a sua residência
    Então vê o link de adesão da "Residência Ria Nova" para partilhar
    E o link que o gestor partilhou antes deixa de servir para criar conta

  @SCRUM-96
  Cenário: Com o link desativado, o gestor não tem link para partilhar
    Dado que o franqueado desativou o link de adesão da "Residência Ria Nova"
    Quando o gestor da "Residência Ria Nova" abre a sua residência
    Então vê que o link de adesão está desativado e não tem link para partilhar

  @SCRUM-96 @BR12
  Cenário: Gestor só vê o link da sua residência
    Quando o gestor da "Residência Ria Nova" tenta ver a "Residência Salinas"
    Então o acesso é recusado e não vê o link da "Residência Salinas"
