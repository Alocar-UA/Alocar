# Análise crítica do contributo da IA (AI5)

SCRUM-1015. Texto e dados para a secção 6.6 do QA Manual final (SCRUM-1016).

**O que se pede.** As orientações do projeto pedem que a IA seja usada «de propósito, com regras que a
equipa escreve e com uma pessoa responsável por cada alteração» (secção 5.5). O AI5 pede uma análise
crítica, com dados, do contributo da IA: a parte das alterações produzida por IA, os achados de revisão
aceites e os defeitos ou retrabalho com origem na IA. O template do QA Manual (§6.6) resume: avaliar com
dados onde a IA ajudou e onde falhou.

As regras estão noutras secções do QA Manual: a política da equipa, com o que se pode e não se pode fazer
(§6.1, AI1), e as instruções dos agentes no `AGENTS.md` (§6.3, AI2). Aqui não as repetimos: verificamos
com dados se foram cumpridas e se resultaram.

Os dados foram recolhidos a 21/12/2026, véspera da apresentação, no GitHub (descrições, comentários,
revisões e checks dos PR) e no Jira; o método está no fim. Contam os **56 PR da equipa fundidos** até essa
data (de #1 a #91). Ficam de fora os PR do Dependabot, o #80, que traz esta análise, e o #92, fechado sem
merge (secção 4.2). Os dois também declaram que a IA produziu a maior parte.

## 1. Como usámos a IA e que parte das alterações produziu

Os quatro membros usaram o Claude Code (Anthropic) nos seus PR. Com ele escrevemos código de produção,
testes, documentação e os rascunhos dos relatórios, e revimos PR. Usámo-lo de três formas:
- **sessões de desenvolvimento**, no terminal ou na web, a partir dos critérios de aceitação e do
  `AGENTS.md`;
- **subagentes com papéis** (um implementa cada tarefa, outro revê-a), nos PR #41 a #48 (AI6);
- **revisões de PR** com o `/code-review` ou numa sessão separada (AI3, secção 3).

Cada PR declara, na secção «AI usage (AI3, AI5)» da descrição, quanto da alteração foi produzido por IA
(«none», «partial» ou «most»).

| Declaração no PR | PR | % dos PR |
| --- | --- | --- |
| A IA produziu a maior parte («most», ou «a IA gerou os testes e o código, com a minha validação») | 56 | 100 % |
| «partial» ou «none» | 0 | 0 % |

No #50, a declaração vale para as alterações da equipa (Docker Compose, CI e documentação): o simulador é
código do professor, importado como git subtree.

Por pessoa:

| Autor | PR fundidos | A IA produziu a maior parte |
| --- | --- | --- |
| Bernardo | 23 | 23 |
| Pedro | 12 | 12 |
| Diogo | 11 | 11 |
| Duarte | 10 | 10 |

Os commits dão uma medida independente da declaração. No `main` há 437 commits sem contar os merges, e 259
(59 %) têm o trailer `Co-Authored-By: Claude`:
- 144 foram feitos pelas sessões web do Claude Code, com o autor «Claude»;
- 115 são do Diogo (77) e do Duarte (38).

Os 173 commits do Pedro não têm o trailer, embora as descrições dos PR dele digam que a IA gerou os testes e
o código. Os 59 % são por isso um mínimo.

Não usamos as linhas como medida. As +74 334 linhas dos PR fundidos incluem lockfiles, PDF e DOCX, e o
#50 importa o simulador do professor (11 892 linhas que não são nossas).

**Leitura:** quase todo o código do Alocar foi escrito por um agente (Claude Code) e lido, testado e
aprovado por pessoas. A IA não foi uma ajuda pontual: foi a forma normal de produzir código, testes e
documentação.

## 2. As regras da IA: foram cumpridas?

A política da equipa (QA Manual §6.1) e o `AGENTS.md` dizem o que um agente pode e não pode fazer. A
tabela compara as regras principais com o que aconteceu nos 56 PR.

| Regra | Onde está | O que os dados mostram |
| --- | --- | --- |
| Um agente nunca aprova nem faz merge; uma pessoa aprova cada PR | QA Manual §6.1; `AGENTS.md` | **Cumprida.** Os 56 PR têm a aprovação de um membro que não é o autor, e todos os merges foram feitos por membros (Duarte 30, Bernardo 21, Pedro 3, Diogo 2). Desde o #35, os code owners e a aprovação independente são obrigatórios no GitHub. |
| A IA não decide regras de negócio: a fonte é o Product Specs, e o que falta é perguntado ao PO | `AGENTS.md` («The Product Specs report is the source of truth»; desde o #78, «do not invent a rule to fill a gap»); valores «proposta» no Product Specs | **Cumprida, com uma exceção.** Os valores que o enunciado não fixava (teto da coima, perda de trotinete, limites dos alertas, antecedência do aviso, prazo dos tickets, retenção da telemetria, metas dos SLOs) entraram no código marcados «proposta» e foram levados ao PO (`docs/po-decisions.md`). O PO decidiu a 13/12 e mudou um valor (perdão da coima por perda: 7 → 14 dias). A BR13 (avaria durante a utilização) ficou como proposta, sem código. **Exceção:** a regra «só uma franquia por cidade» foi criada pelo agente no #42 (commit 9c43929), a partir da frase do Product Specs «cada franquia corresponde a uma cidade»; no Jira (SCRUM-104) continua «a confirmar» com o PO. Depois do #78, o agente passou a assinalar as lacunas: no #91, aplicou a BR11 a uma trotinete perdida ou roubada que volta com um ticket aberto, e escreveu no PR que as duas transições para «em manutenção» não estão no Product Specs (§3.3) e têm de ser confirmadas pelo grupo e pelo PO. O PR entrou antes dessa confirmação. |
| Sem segredos nem dados pessoais; só dados sintéticos | QA Manual §6.1; `AGENTS.md` | **Falhou duas vezes, no mesmo PR, e foi apanhado na revisão dos colegas.** No #42, a password partilhada das contas de demonstração podia ficar com uma pessoa real, e o `toString` do pedido de inscrição mostrava o token de adesão (secção 4.1). |
| Dizer no PR o que foi feito pela IA; etiqueta `ai-generated` nos PR feitos sobretudo por IA | QA Manual §6.1; `AGENTS.md`; template do PR | **Em parte.** Os 56 PR têm a secção «AI usage»; a etiqueta está em 12. |
| Branch `SCRUM-<n>-…` e chave do Jira nos commits e no título | `AGENTS.md` | **Cumprida.** O único desvio (#41) foi fechado e refeito como #42. |

**Leitura:** as regras que o GitHub obriga (aprovação e merge) foram sempre cumpridas. As que dependem da
disciplina de cada um (as etiquetas `ai-generated` e `ai-origin`, o registo dos achados adiados) falharam
muitas vezes. Nas regras de negócio, a marca «proposta» e as perguntas ao PO funcionaram. Mesmo assim, uma
regra nova entrou sem decisão do PO, porque parecia óbvia a partir do conceito. O #78 (15/12) reforçou
esta regra no `AGENTS.md`: antes de começar, o agente lê o Product Specs, as decisões do PO e a story no
Jira, e se não concordarem pára e pergunta em vez de inventar uma regra.

## 3. Achados da revisão por IA (AI3)

Houve dois tipos de revisão por IA.

### 3.1 Revisões por IA publicadas nos PR

São revisões que um membro fez com o Claude Code (`/code-review` ou uma sessão separada), contra o QA
Manual, e publicou como comentário no PR. As do Duarte têm a marca «Generated with Claude Code» (a aprovação do Diogo no #67,
de 21/12, também); o Pedro confirmou que as dele de 21/12 também foram feitas com o Claude Code, embora não tenham a marca. Não contam
como aprovação. Quem decide cada achado é o autor do PR, que responde a cada ponto com «aceite» ou
«rejeitado: motivo» (QA Manual §3.2): o Bernardo no #15 a #18, #29 e #53, o Pedro no #24, #25, #28, #63,
#74 e #75, o Diogo no #20 e no #86 a #90, e o Duarte no #67 e #87. Contamos só os pontos numerados, sem as
perguntas ao PO e as notas de processo. Além dos PR fundidos, a tabela inclui o #28, que foi fechado.

| PR | Achados | Aceites | Rejeitados | Outro resultado |
| --- | --- | --- | --- | --- |
| #15 | 5 | 5 | 0 | |
| #16 | 5 | 5 | 0 | um deles só em parte |
| #17 | 4 | 4 | 0 | |
| #18 | 4 | 4 | 0 | a primeira revisão estava incompleta; a segunda corrigiu-a |
| #20 | 7 | 7 | 0 | |
| #24 | 3 | 3 | 0 | corrigidos sem resposta formal |
| #25 | 4 | 4 | 0 | corrigidos sem resposta formal |
| #28 | 5 | — | — | PR fechado: o grupo escolheu o #29 |
| #29 | 2 | 2 | 0 | |
| #53 | 3 | 3 | 0 | |
| #63 | 1 | 0 | 0 | sem resposta; fundido com o problema (ver 4.2) |
| #74 | 3 | 2 | 0 | 1 retirado: era um falso positivo |
| #75 | 2 | 2 | 0 | |
| #67 | 3 | 3 | 0 | 2 adiados para outro PR |
| #86 | 3 | 3 | 0 | |
| #87 | 5 | 5 | 0 | |
| #88 | 1 | 1 | 0 | |
| #89 | 3 | 3 | 0 | |
| #90 | 3 | 3 | 0 | |
| **Total (19 PR)** | **66** | **59 (89 %)** | **0** | 5 sem efeito, 1 sem resposta, 1 falso positivo |

Alguns achados aceites eram importantes:
- concorrência: uma inscrição simultânea com o mesmo email dava 500 (#15), uma coima podia ser cobrada duas
  vezes (#16) e havia alterações perdidas numa subfrota (#20);
- segurança: os tokens de adesão eram legíveis sem login (#20);
- CI: um run cancelado podia enviar resultados parciais ao Xray (#18), e um ficheiro movido ou com acentos
  no nome fazia o CI saltar os testes obrigatórios (#87);
- regras de negócio: uma avaria detetada durante o pagamento de um levantamento perdia-se, e a trotinete
  avariada voltava a ficar disponível (#86, BR11).

Houve duas fases. Até 13/12, as revisões por IA cobriram 12 PR; dos 7 PR fundidos a 15/12, só o #75 teve
uma. A 21/12, 6 dos 8 PR fundidos tiveram uma, quase todas do Pedro.

### 3.2 Revisor IA durante o desenvolvimento

Nos PR feitos com subagentes, pelo Bernardo (#41 a #43, #46 a #48) e pelo Duarte (#44 e #45), um agente
revisor verificou cada tarefa e o branch inteiro antes de o PR abrir, e o autor decidiu cada achado. Os
números vêm das descrições dos PR.

| PR | Aceites | Adiados | Rejeitados |
| --- | --- | --- | --- |
| #41/#42 (login, backend) | 6 | 4 | 0 |
| #43 (login, frontend) | 8 | 5 | 0 |
| #44 (US07) | 0 | 6 menores | 0 |
| #45 (US05) | 0 | 4 menores | 0 |
| #46 (observabilidade) | 2 | 0 | 0 |
| #47 (E2E) | 5 | 0 | 0 |
| #48 (testes de carga) | 4 | 1 | 0 |
| **Total** | **25** | **20** | **0** |

Nenhum dos 20 achados adiados passou a issue no Jira. Um deles voltou na revisão dos colegas: no #43, «um 401 de
um pedido antigo pode apagar uma sessão mais recente» foi o ponto 4 da revisão do Pedro.

### 3.3 Erros do próprio revisor IA

- **#74:** o revisor deu como errada a data da apresentação (22/12), porque as guidelines dizem 15/12 ou
  18/12. A data certa era a do grupo. O revisor leu o documento, mas não sabia da decisão.
- **#18:** a primeira revisão disse que o `concurrency` podia ficar como estava e que «a equipa» queria
  manter o D2. Faltava-lhe um problema, e o D2 era a posição de uma pessoa, não do grupo. A segunda revisão
  corrigiu as duas coisas.

## 4. Defeitos e retrabalho com origem em output de IA

A etiqueta `ai-origin` do QA Manual (§6.6 v1) nunca foi usada. Só a SCRUM-1019 está registada como Bug no
Jira: os defeitos corrigidos a 21/12 (SCRUM-1150, SCRUM-1170 e SCRUM-1174) foram registados como Task. Os
casos abaixo foram reconstituídos a partir dos PR.

### 4.1 Apanhados antes do merge, pela revisão dos colegas (em parte com IA)

Em 9 PR produzidos por IA, os colegas encontraram 42 pontos, todos aceites e corrigidos: #42 (15), #43 (7),
#44 (1), #45 (3), #46 (4), #47 (3), #48 (3), #66 (2) e #67 (4). Os mais graves:
- **#42 (login, BR12):**
  - a password partilhada das contas de demonstração podia ficar com uma pessoa real;
  - o `toString` do pedido de inscrição mostrava o token de adesão, que dá acesso à residência;
  - os tokens JWT eram aceites até 60 s depois de expirarem;
  - era possível criar uma segunda franquia para a mesma cidade mudando as maiúsculas.
- **#43:** depois do login, o utilizador não voltava à página que tinha pedido.
- **#67:** depois de uma atualização, o ecrã mostrava o hub da utilização anterior.

Não sabemos que parte destas revisões foi feita com IA: só as do Duarte e a aprovação do Diogo no #67, de
21/12, têm a marca do Claude Code. A
fronteira entre a revisão por IA (secção 3.1) e a dos colegas não é nítida: em ambas, uma pessoa decide o
que publica e o autor decide cada ponto.

A revisão dos colegas encurtou a 15/12. Dos 7 PR fundidos nesse dia, último da I5, só o #66 (revisão do
Diogo) e o #75 (revisão por IA) tiveram comentários de revisão. Os outros 5 (#69, #76, #77, #78 e #79)
foram aprovados sem nenhum comentário. O #79 (+541/−231, ambiente de staging) foi aprovado 11 minutos
depois de abrir e o #78 (`AGENTS.md`) 24 minutos depois. A 21/12 voltou a haver revisões com achados em
quase todos os PR (secção 3.1).

Também houve retrabalho de coordenação. Os agentes trabalharam em branches paralelos e cada um escolheu o
número de migração seguinte, o que deu colisões: V12/V13 entre o #37 e o #42, e V13/V14 entre o #42 e o #49.
Foram apanhadas na revisão.

### 4.2 Chegaram ao `main`

| Caso | Origem | Como foi detetado | Correção |
| --- | --- | --- | --- |
| Perdoar a coima por perda punha a trotinete disponível sem ver a lotação do hub (SCRUM-1019) | #60, produzido por IA | revisão do #60 | #63, com testes vermelho/verde |
| O estado «à espera de lugar» vem do estado atual da trotinete, por isso uma utilização antiga pode reaparecer | #63, produzido por IA | revisão por IA do #63 | nenhuma: o PR entrou sem resposta e o comportamento continua no `main` |
| `@Requirement` com chaves de Task: o Xray só aceita Stories, por isso esses testes ficaram sem ligação | #42, anotações escritas pelo agente | importação no Xray | #57 (+63/−99) e ponto 1 da revisão do #53 |
| O `JoinPage` foi criado duas vezes, por duas sessões diferentes | #51 (Diogo) e #52 (Bernardo) | conflito no merge | merge 0ecdda7 ficou com uma versão |
| Dois levantamentos ao mesmo tempo: o segundo dava erro 500 e já tinha pago (SCRUM-1150) | #11, produzido por IA | registado em «Ainda em aberto» na `traceability.md`, durante a US15 | #86, com o `ConcurrentPickUpIT`, que força a corrida |
| Uma avaria detetada durante a devolução deixava a trotinete disponível com um ticket aberto (SCRUM-1170, BR11) | #56 (avaria detetada pela trotinete), produzido por IA | procurado a 21/12, depois de a revisão do #86 encontrar o mesmo problema no levantamento | #90, com o `ConcurrentReturnIT` |
| Uma trotinete perdida ou roubada que voltava com um ticket aberto ficava disponível (SCRUM-1174, BR11) | a avaria detetada (#56) com os caminhos de perda e roubo da US12, produzidos por IA | o mesmo | #91, com testes para os quatro caminhos |

Os três últimos ficaram semanas no `main`: os testes que tínhamos não forçavam corridas nem combinavam
estados de histórias diferentes. Um quarto defeito da mesma família continua no `main`: o ticket de uma
trotinete perdida de vez não se consegue fechar (SCRUM-1187). O #92 corrigia-o, mas foi fechado sem merge.
A revisão do Pedro mostrou que, sem mais uma regra, uma trotinete avariada podia voltar como disponível
(BR11), e essa regra o grupo ainda não confirmou. A equipa preferiu deixar o defeito a fazer entrar uma
regra que ninguém decidiu.

### 4.3 Abordagens que falharam antes de causar dano

- **Sincronização dos cenários Gherkin com o Xray (SCRUM-165, #22).** O plano do agente contava que o Xray
  atualizasse como Cucumber os testes criados pela importação JUnit. O teste controlado de 8/12 correu com
  uma só feature, e o Xray recusou tudo («is not of test type kind gherkin») sem alterar nada. O âmbito
  ficou reduzido e o resto passou para a SCRUM-745.
- **PR fechados:** os 5 PR da equipa fechados sem merge eram todos de IA.
  - #12: uma alteração desnecessária, porque o `main` já lia a variável.
  - #28: o grupo preferiu corrigir a vulnerabilidade a ignorá-la (#29).
  - #38: fechado sem merge pelo próprio autor.
  - #41: substituído pelo #42, porque o nome do branch não seguia o AGENTS.md.
  - #92: a correção precisava de uma regra que o grupo ainda não confirmou (secção 4.2).

## 5. Quality gate

O QA Manual (§6.6 v1) previa comparar as falhas do quality gate nos PR de IA com as dos outros PR. A
comparação não tem sentido: os 56 PR fundidos declaram que a IA produziu a maior parte, e nenhum declara
«none».

O SonarCloud analisou 160 commits em 54 dos 56 PR fundidos (o #1 e o #8 são anteriores à análise). O gate
falhou 2 vezes (1,3 %), as duas em PR produzidos por IA, e as duas foram corrigidas no commit seguinte,
antes do merge:

| PR | Commit | Condições falhadas |
| --- | --- | --- |
| #11 (US02–US04) | 2a1be22 | 23 % de linhas duplicadas no código novo (máximo 3 %) e reliability E |
| #46 (observabilidade) | 0b93a2c | reliability C (mínimo A) |

O gate quase nunca falhou, mas isso não quer dizer que o código de IA estivesse livre de defeitos. Os
problemas de concorrência e de segurança das secções 3 e 4 não são do tipo que o SonarCloud deteta, e foram
as revisões que os encontraram.

## 6. Conclusão crítica

### O que correu bem

- **Velocidade com testes.** Entre 15/11 e 21/12 entraram 56 PR, quase todos escritos por IA, com commits
  de teste vermelho e depois verde, testes de valores-limite e cenários Gherkin.
- **A revisão por IA encontrou problemas reais.** Dos 66 achados, 59 (89 %) foram aceites. Alguns eram de
  concorrência e de segurança que o autor não tinha visto.
- **Os testes controlados e as revisões contra o QA Manual travaram erros cedo.** Foi o caso da
  sincronização do Xray e das etiquetas `@SCRUM-n` em falta nos cenários (#20, #24, #25).
- **Uma pessoa decidiu sempre.** Nenhum agente aprovou nem fez merge: os 56 PR têm a aprovação de outro
  membro, e os valores de negócio que o enunciado não fixava foram decididos pelo PO, não pela IA.

### O que correu mal

- **A IA escreve defeitos que ela própria não vê.** Os problemas de segurança do #42 vinham de código que já
  tinha passado por um revisor IA, e só os colegas os encontraram. Nos 9 PR da secção 4.1, a revisão dos
  colegas encontrou 42 pontos.
- **Os testes que tínhamos não apanharam três defeitos:** duas corridas (SCRUM-1150 e SCRUM-1170) e uma
  combinação de estados de histórias diferentes (SCRUM-1174). Vinham do #11 e do #56 e ficaram semanas no
  `main`. Os testes novos reproduzem-nos (secção 4.2).
- **Uma regra de negócio entrou sem o PO.** «Só uma franquia por cidade» foi deduzida pelo agente a partir
  do conceito e continua «a confirmar» no Jira (secção 2).
- **A 15/12, a revisão dos colegas encurtou.** Nesse dia, 5 PR foram aprovados sem comentários, um deles
  11 minutos depois de abrir (secção 4.1). Como foram as revisões que apanharam os defeitos mais graves,
  estes PR entraram com menos proteção.
- **Os agentes não sabem o que os outros estão a fazer.** Houve um ecrã feito duas vezes, números de
  migração repetidos e conflitos no `traceability.md` em quase todos os PR.
- **O revisor IA também erra e escreve demais.**
  - Deu um falso positivo (#74) e uma primeira revisão incompleta (#18).
  - Fez listas de 8 pontos mais notas de processo para PR de 2300 linhas (#25) ou de 13 000 (#42), que já
    são difíceis de rever por uma pessoa.
- **Não guardámos os registos que o QA Manual previa.**
  - A etiqueta `ai-generated` está em 12 dos 56 PR de IA; `ai-review` e `ai-origin` nunca foram usadas.
  - A revisão por IA foi manual e cobriu 18 dos 56 PR fundidos, em vez de correr em todos (QA Manual
    §3.2). Os agentes no CI (QA Manual §6.5, AI7) não chegaram a ser feitos.
  - Os 20 achados adiados não têm issue no Jira, nem os 2 adiados do #67.
  - Os defeitos corrigidos a 21/12 foram registados como Task, não como Bug.
- **Nenhum achado foi rejeitado.** Ou os achados eram bons, ou discutimos pouco. O único erro claro (#74) só
  saiu porque o grupo o corrigiu.
- **«most» diz pouco.** Tanto descreve uma linha de configuração (#64) como 13 000 linhas (#42).

### O que a equipa mudou pelo caminho

- **Respostas «aceite» / «rejeitado: motivo» a cada ponto** (QA Manual §3.2), usadas desde o #17.
- **Portões humanos à volta do trabalho dos agentes:** code owners e aprovação independente obrigatória
  (#35), e deploy só a partir de tags (#33).
- **`@Requirement` só com Stories** (#57).
- **Testes controlados antes de operações em massa**, como no Xray.
- **Valores «proposta» decididos pelo PO** (`docs/po-decisions.md`, 13/12).
- **O `AGENTS.md` passou a mandar ler a spec antes de começar** (#78, 15/12): o Product Specs, as decisões
  do PO e a story no Jira. Se não concordarem, o agente pára e pergunta em vez de inventar uma regra.

As outras lições (`@Requirement` só com Stories, números de migração, um ecrã por cartão) ainda não estão
no `AGENTS.md`.

### O que faríamos de outra forma

- **Um revisor IA automático em cada PR**, numa GitHub Action que só comenta, com a etiqueta `ai-review` e a
  contagem de aceites e rejeitados.
- **Uma issue no Jira para cada achado adiado**, e a etiqueta `ai-origin` em cada bug.
- **Medir a parte da IA pelos commits**, com o trailer obrigatório, em vez de três níveis declarados.
- **Coordenar os agentes:**
  - o número da migração e o dono de cada ecrã ficam no cartão do Jira;
  - as lições (Stories no `@Requirement`, migrações, um ecrã por cartão) entram no AGENTS.md.
- **PR mais pequenos**, para que a revisão dos colegas, que foi a que apanhou os defeitos de segurança, continue
  possível.

## Método

Todos os números se refazem com o `gh` e com o Jira:
- **PR:** `gh pr list --state all --limit 200 --json number,author,state,labels,body,additions`. A secção
  «AI usage» foi lida em cada PR fundido.
- **Revisões e comentários:** `gh api repos/Alocar-UA/Alocar/issues/comments --paginate` e
  `gh api repos/Alocar-UA/Alocar/pulls/<n>/reviews`. Os pontos «aceite» e «rejeitado» foram contados nas
  respostas. Os achados corrigidos sem resposta foram confirmados no código.
- **Commits:** `git log origin/main --no-merges`, procurando o autor «Claude» e o trailer
  `Co-Authored-By: Claude`.
- **Quality gate:** o check-run «SonarCloud Code Analysis» de cada commit dos PR fundidos
  (`gh api repos/Alocar-UA/Alocar/commits/<sha>/check-runs`).
- **Aprovações e merges:** `gh pr list --state merged --json number,author,mergedBy,reviews`, contando as
  revisões `APPROVED` de quem não é o autor.
- **Regras de negócio:** os valores «proposta» do Product Specs, `docs/po-decisions.md` e o commit que criou
  a regra da franquia por cidade (`git log -S CITY_TAKEN`).
- **Bugs:** no Jira, `project = SCRUM AND issuetype = Bug`, e as Task dos defeitos (SCRUM-1150, SCRUM-1170,
  SCRUM-1174 e SCRUM-1187).
- **Revisões com IA:** a marca «Generated with Claude Code» nos comentários de quem não é o autor do PR; o
  Pedro confirmou as dele de 21/12, que não a têm.

A análise foi preparada com o Claude Code (recolha dos dados e primeira versão do texto) e revista pelo
Duarte e pelo Pedro.
