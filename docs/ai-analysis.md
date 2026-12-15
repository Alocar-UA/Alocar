# Análise crítica do contributo da IA (AI5)

SCRUM-1015. Texto e dados para a secção 6.6 do QA Manual final (SCRUM-1016). Os dados foram recolhidos a
14/12/2026 no GitHub (descrições, comentários, revisões e checks dos PR) e no Jira; o método está no fim.

Contam os **41 PR da equipa fundidos** até essa data (de #1 a #74). Ficam de fora os PR do Dependabot e os
PR ainda abertos (#66 a #69 e #75).

## 1. Parte das alterações produzidas por IA

Cada PR declara, na secção «AI usage (AI3, AI5)» da descrição, quanto da alteração foi produzido por IA
(«none», «partial» ou «most»).

| Declaração no PR | PR | % dos PR |
| --- | --- | --- |
| A IA produziu a maior parte («most», ou «a IA gerou os testes e o código, com a minha validação»), declarado ao abrir o PR | 36 | 88 % |
| A IA produziu a maior parte, declarado só depois do merge (#1, #24, #25, #49, #50) | 5 | 12 % |
| «partial» ou «none» | 0 | 0 % |

Os 5 PR da segunda linha são do Pedro. Quatro tinham a secção por preencher e o #1, o walking skeleton, é
anterior ao modelo de PR. O Pedro declarou-os a 15/12/2026, e a descrição de cada um diz que a declaração
foi feita depois do merge. No #50, a declaração vale para as alterações da equipa (Docker Compose, CI e
documentação): o simulador é código do professor, importado como git subtree.

Por pessoa:

| Autor | PR fundidos | A IA produziu a maior parte |
| --- | --- | --- |
| Bernardo | 21 | 21 |
| Pedro | 11 | 11 (5 declarados depois do merge) |
| Duarte | 6 | 6 |
| Diogo | 3 | 3 |

Os commits dão uma medida independente da declaração. No `main` há 369 commits sem contar os merges, e 197
(53 %) têm o trailer `Co-Authored-By: Claude`:
- 142 foram feitos pelas sessões web do Claude Code, com o autor «Claude»;
- 55 são do Duarte (20) e do Diogo (35).

Os 167 commits do Pedro não têm o trailer, embora as descrições dos PR dele digam que a IA gerou os testes e
o código. Os 53 % são por isso um mínimo.

Não usamos as linhas como medida. As +67 574 linhas dos PR fundidos incluem lockfiles, PDF e DOCX, e o
#50 importa o simulador do professor (11 892 linhas que não são nossas).

**Leitura:** quase todo o código do Alocar foi escrito por um agente (Claude Code) e lido, testado e
aprovado por pessoas. A IA não foi uma ajuda pontual: foi a forma normal de produzir código, testes e
documentação.

## 2. Achados da revisão por IA (AI3)

Houve dois tipos de revisão por IA.

### 2.1 Revisões por IA publicadas nos PR

São revisões do Claude Code (`/code-review` ou uma sessão separada), lidas pelo Duarte e publicadas a
pedido dele. O autor responde a cada ponto com «aceite» ou «rejeitado: motivo» (QA Manual §3.2). Contamos
só os pontos numerados, sem as perguntas ao PO e as notas de processo. Além dos PR fundidos, a tabela
inclui o #28, que foi fechado, e o #75, ainda aberto.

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
| #63 | 1 | 0 | 0 | sem resposta; fundido com o problema (ver 3.2) |
| #74 | 3 | 2 | 0 | 1 retirado: era um falso positivo |
| #75 | 2 | 2 | 0 | |
| **Total (13 PR)** | **48** | **41 (85 %)** | **0** | 5 sem efeito, 1 sem resposta, 1 falso positivo |

Alguns achados aceites eram importantes:
- concorrência: uma inscrição simultânea com o mesmo email dava 500 (#15), uma coima podia ser cobrada duas
  vezes (#16) e havia alterações perdidas numa subfrota (#20);
- segurança: os tokens de adesão eram legíveis sem login (#20);
- CI: um run cancelado podia enviar resultados parciais ao Xray (#18).

### 2.2 Revisor IA durante o desenvolvimento

Nos PR feitos com subagentes, um agente revisor verificou cada tarefa e o branch inteiro antes de o PR
abrir. Os números vêm das descrições dos PR.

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

Nenhum dos 20 achados adiados passou a issue no Jira. Um deles voltou na revisão humana: no #43, «um 401 de
um pedido antigo pode apagar uma sessão mais recente» foi o ponto 4 da revisão do Pedro.

### 2.3 Erros do próprio revisor IA

- **#74:** o revisor deu como errada a data da apresentação (22/12), porque as guidelines dizem 15/12 ou
  18/12. A data certa era a do grupo. O revisor leu o documento, mas não sabia da decisão.
- **#18:** a primeira revisão disse que o `concurrency` podia ficar como estava e que «a equipa» queria
  manter o D2. Faltava-lhe um problema, e o D2 era a posição de uma pessoa, não do grupo. A segunda revisão
  corrigiu as duas coisas.

## 3. Defeitos e retrabalho com origem em output de IA

A etiqueta `ai-origin` do QA Manual (§6.6 v1) nunca foi usada. O único bug no Jira é a SCRUM-1019. Os casos
abaixo foram reconstituídos a partir dos PR.

### 3.1 Apanhados antes do merge, pela revisão dos colegas

Em 9 PR produzidos por IA, os colegas encontraram 42 pontos, todos aceites e corrigidos: #42 (15), #43 (7),
#44 (1), #45 (3), #46 (4), #47 (3), #48 (3), #66 (2) e #67 (4). Os mais graves:
- **#42 (login, BR12):**
  - a password partilhada das contas de demonstração podia ficar com uma pessoa real;
  - o `toString` do pedido de inscrição mostrava o token de adesão, que dá acesso à residência;
  - os tokens JWT eram aceites até 60 s depois de expirarem;
  - era possível criar uma segunda franquia para a mesma cidade mudando as maiúsculas.
- **#43:** depois do login, o utilizador não voltava à página que tinha pedido.
- **#67:** depois de uma atualização, o ecrã mostrava o hub da utilização anterior.

Também houve retrabalho de coordenação. Os agentes trabalharam em branches paralelos e cada um escolheu o
número de migração seguinte, o que deu colisões: V12/V13 entre o #37 e o #42, e V13/V14 entre o #42 e o #49.
Foram apanhadas na revisão.

### 3.2 Chegaram ao `main`

| Caso | Origem | Como foi detetado | Correção |
| --- | --- | --- | --- |
| Perdoar a coima por perda punha a trotinete disponível sem ver a lotação do hub (SCRUM-1019) | #60, produzido por IA | revisão do #60 | #63, com testes vermelho/verde |
| O estado «à espera de lugar» vem do estado atual da trotinete, por isso uma utilização antiga pode reaparecer | #63, produzido por IA | revisão por IA do #63 | nenhuma: o PR entrou sem resposta e o comportamento continua no `main` |
| `@Requirement` com chaves de Task: o Xray só aceita Stories, por isso esses testes ficaram sem ligação | #42, anotações escritas pelo agente | importação no Xray | #57 (+63/−99) e ponto 1 da revisão do #53 |
| O `JoinPage` foi criado duas vezes, por duas sessões diferentes | #51 (Diogo) e #52 (Bernardo) | conflito no merge | merge 0ecdda7 ficou com uma versão |

### 3.3 Abordagens que falharam antes de causar dano

- **Sincronização dos cenários Gherkin com o Xray (SCRUM-165, #22).** O plano do agente contava que o Xray
  atualizasse como Cucumber os testes criados pela importação JUnit. O teste controlado de 8/12 correu com
  uma só feature, e o Xray recusou tudo («is not of test type kind gherkin») sem alterar nada. O âmbito
  ficou reduzido e o resto passou para a SCRUM-745.
- **PR fechados:** os 4 PR da equipa fechados sem merge eram todos de IA.
  - #12: uma alteração desnecessária, porque o `main` já lia a variável.
  - #28: o grupo preferiu corrigir a vulnerabilidade a ignorá-la (#29).
  - #38: fechado sem merge pelo próprio autor.
  - #41: substituído pelo #42, porque o nome do branch não seguia o AGENTS.md.

## 4. Quality gate

O QA Manual (§6.6 v1) previa comparar as falhas do quality gate nos PR de IA com as dos outros PR. A
comparação não tem sentido: os 41 PR fundidos declaram que a IA produziu a maior parte, e nenhum declara
«none».

O SonarCloud analisou 120 commits em 39 dos 41 PR fundidos (o #1 e o #8 são anteriores à análise). O gate
falhou 2 vezes (1,7 %), as duas em PR produzidos por IA, e as duas foram corrigidas no commit seguinte,
antes do merge:

| PR | Commit | Condições falhadas |
| --- | --- | --- |
| #11 (US02–US04) | 2a1be22 | 23 % de linhas duplicadas no código novo (máximo 3 %) e reliability E |
| #46 (observabilidade) | 0b93a2c | reliability C (mínimo A) |

O gate quase nunca falhou, mas isso não quer dizer que o código de IA estivesse livre de defeitos. Os
problemas de concorrência e de segurança das secções 2 e 3 não são do tipo que o SonarCloud deteta, e foram
as revisões que os encontraram.

## 5. Conclusão crítica

### O que correu bem

- **Velocidade com testes.** Entre 15/11 e 13/12 entraram 41 PR, quase todos escritos por IA, com commits
  de teste vermelho e depois verde, testes de valores-limite e cenários Gherkin.
- **A revisão por IA encontrou problemas reais.** Dos 48 achados, 41 (85 %) foram aceites. Alguns eram de
  concorrência e de segurança que o autor não tinha visto.
- **Os testes controlados e as revisões contra o QA Manual travaram erros cedo.** Foi o caso da
  sincronização do Xray e das etiquetas `@SCRUM-n` em falta nos cenários (#20, #24, #25).

### O que correu mal

- **A IA escreve defeitos que ela própria não vê.** Os problemas de segurança do #42 vinham de código que já
  tinha passado por um revisor IA, e só os colegas os encontraram. Nos 9 PR da secção 3.1, a revisão humana
  encontrou 42 pontos.
- **Os agentes não sabem o que os outros estão a fazer.** Houve um ecrã feito duas vezes, números de
  migração repetidos e conflitos no `traceability.md` em quase todos os PR.
- **O revisor IA também erra e escreve demais.**
  - Deu um falso positivo (#74) e uma primeira revisão incompleta (#18).
  - Fez listas de 8 pontos mais notas de processo para PR de 2300 linhas (#25) ou de 13 000 (#42), que já
    são difíceis de rever por uma pessoa.
- **Não guardámos os registos que o QA Manual previa.**
  - A etiqueta `ai-generated` está em 11 dos 41 PR de IA; `ai-review` e `ai-origin` nunca foram usadas.
  - Cinco PR entraram sem a parte da IA declarada; só foi declarada depois do merge, para esta análise.
  - A revisão por IA foi manual e cobriu 11 dos 41 PR fundidos, em vez de correr em todos (§3.2). Os agentes no CI
    (§6.5, AI7) não chegaram a ser feitos.
  - Os 20 achados adiados não têm issue no Jira.
- **Nenhum achado foi rejeitado.** Ou os achados eram bons, ou discutimos pouco. O único erro claro (#74) só
  saiu porque o grupo o corrigiu.
- **«most» diz pouco.** Tanto descreve uma linha de configuração (#64) como 13 000 linhas (#42).

### O que a equipa mudou pelo caminho

- **Respostas «aceite» / «rejeitado: motivo» a cada ponto** (§3.2), usadas desde o #17.
- **Portões humanos à volta do trabalho dos agentes:** code owners e aprovação independente obrigatória
  (#35), e deploy só a partir de tags (#33).
- **`@Requirement` só com Stories** (#57).
- **Testes controlados antes de operações em massa**, como no Xray.

O AGENTS.md não mudou desde 7/12 e não tem estas lições.

### O que faríamos de outra forma

- **Um revisor IA automático em cada PR**, numa GitHub Action que só comenta, com a etiqueta `ai-review` e a
  contagem de aceites e rejeitados.
- **Uma issue no Jira para cada achado adiado**, e a etiqueta `ai-origin` em cada bug.
- **Medir a parte da IA pelos commits**, com o trailer obrigatório, em vez de três níveis declarados.
- **Coordenar os agentes:**
  - o número da migração e o dono de cada ecrã ficam no cartão do Jira;
  - as lições (Stories no `@Requirement`, migrações, um ecrã por cartão) entram no AGENTS.md.
- **PR mais pequenos**, para que a revisão humana, que foi a que apanhou os defeitos de segurança, continue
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
- **Bugs:** no Jira, `project = SCRUM AND issuetype = Bug`.

A análise foi preparada com o Claude Code (recolha dos dados e primeira versão do texto) e revista pelo
Duarte.
