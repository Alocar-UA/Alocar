# language: pt
@US05 @REQ_SCRUM-93
Funcionalidade: Ser avisado antes de acabar o tempo escolhido (US05, UC3)
  Como residente, quero ser avisado antes de acabar o tempo escolhido, para evitar a coima.

  Contexto:
    Dado a residência "Residência Ria Nova" com o hub "Hub Ria Nova" aberto das 07:00 às 23:00
    E a trotinete "RN-01" disponível no hub "Hub Ria Nova"
    E o residente "Tiago" da residência "Residência Ria Nova"
    E o residente "Tiago" tem a trotinete "RN-01" desde as 08:35 por 240 minutos

  @SCRUM-93
  Cenário: Aviso 10 minutos antes do fim do tempo
    Quando são 12:25 e o residente "Tiago" consulta a utilização
    Então vê o aviso de que a utilização está a acabar

  @SCRUM-93
  Cenário: Sem aviso antes da hora
    Quando são 12:24 e o residente "Tiago" consulta a utilização
    Então não vê nenhum aviso

  @SCRUM-93
  Cenário: Aviso de atraso depois do fim do tempo
    Quando são 12:40 e o residente "Tiago" consulta a utilização
    Então vê o aviso de que está atrasado

  @SCRUM-93
  Cenário: Sem aviso depois de devolver
    Dado o residente "Tiago" devolve a trotinete no hub "Hub Ria Nova" às 12:20
    Quando são 12:25 e o residente "Tiago" consulta a utilização
    Então não vê nenhum aviso
