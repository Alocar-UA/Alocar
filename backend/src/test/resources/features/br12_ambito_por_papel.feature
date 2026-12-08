# language: pt
@BR12
Funcionalidade: Cada papel só vê e gere o seu âmbito (BR12)
  Como responsável pela rede, quero que cada conta só veja e altere o que é do seu âmbito,
  para que um residente, um gestor ou um franqueado não mexam no que é de outros.
  O residente vê os seus dados e os hubs da sua residência, o gestor a sua residência, o franqueado
  a sua franquia e o franqueador a rede, só para leitura.

  Cenário: O residente só vê a sua residência e os seus dados
    Dado que entro como o residente "Tiago Mendes"
    Então vejo só os hubs da residência "Residencial Quinta das Acácias"
    E posso consultar o histórico de utilizações de "Tiago Mendes"
    Mas não posso consultar o histórico de utilizações de "Rita Faria"
    E não posso ver as franquias

  Cenário: O gestor só vê a sua residência
    Dado que entro como o gestor da "Residencial Quinta das Acácias"
    Então vejo só os hubs da residência "Residencial Quinta das Acácias"
    E posso ver a subfrota "Residencial Quinta das Acácias"
    Mas não posso ver a subfrota "Condomínio Jardim do Rio"
    E não posso levantar trotinetes

  Cenário: O franqueado só vê a sua franquia
    Dado que entro como o franqueado de "Vale da Ria"
    Então vejo só a franquia "Vale da Ria"
    E posso ver a subfrota "Condomínio Jardim do Rio"
    Mas não posso ver a subfrota "Residência Farol Azul"
    E não posso registar franquias

  Cenário: O franqueador vê a rede, mas não gere as franquias
    Dado que entro como o franqueador
    Então vejo as franquias "Vale da Ria" e "Porto Sereno"
    E posso ver a subfrota "Residência Farol Azul"
    Mas não posso definir a tarifa de "Vale da Ria"
