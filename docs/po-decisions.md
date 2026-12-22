# Decisões do PO sobre as regras «proposta» (SCRUM-1018)

Estas regras foram implementadas com o valor proposto pela equipa e estavam marcadas como «proposta» no
Product Specs (secções 1.2, 3.2 e 4.2) e no `docs/traceability.md`. A BR13 (pergunta 5) era a exceção: não
estava implementada. Para cada uma perguntámos ao PO: **aceita o valor proposto, ou qual é o valor certo?**

O PO é um papel da equipa. O grupo reviu estas perguntas e decidiu a 13/12/2026; as respostas estão no fim
desta página. A única mudança foi na pergunta 2: 14 dias para perdoar a coima por perda, em vez de 7. O
Product Specs e o traceability passaram a dizer «decidido pelo PO (13/12/2026)». A pergunta 9 é de 21/12/2026
e ainda não tem resposta.

Mudar um valor é mudar uma linha em `backend/src/main/resources/application.properties` e os testes de
limite dessa regra.

## 1. BR8: teto da coima por atraso

- **Hoje:** a coima por atraso cresce 20 cêntimos por minuto a partir de 10 minutos de atraso e **pára nos
  50 €** (`alocar.pricing.max-late-fine-cents`). Sem teto, uma trotinete com 48 h de atraso pagaria 576 €.
- **Atenção:** o teto aplica-se a **todas** as devoluções em atraso, não só às trotinetes perdidas.
- **Pergunta:** aceita o teto de 50 € para todas as devoluções? Ou outro valor, ou só para as perdidas?

## 2. Trotinete não devolvida (US12)

- **Hoje:**
  - com **48 h** de atraso (`alocar.pricing.lost-after`), o franqueado pode dar a trotinete como perdida:
    o residente paga a coima por atraso até esse momento e uma **coima por perda de 300 €**
    (`alocar.pricing.loss-fine-cents`), e a trotinete sai da frota;
  - se a trotinete voltar inteira até **7 dias** depois (`alocar.pricing.loss-waiver-window`; passou a
    14 dias, resposta 2), o franqueado
    pode perdoar a coima por perda: devolve-a, se foi paga, ou anula a dívida, se ficou por pagar;
  - se entretanto o hub ficou cheio com uma substituta, a coima é perdoada na mesma e a trotinete fica à
    espera de um lugar no hub (SCRUM-1019).
- **Proposta do grupo (13/12/2026):** **14 dias** para perdoar a coima por perda, em vez de 7.
- **Perguntas:**
  - aceita as 48 h, os 300 € e os 14 dias?
  - o franqueado decide quando a trotinete é dada como perdida, ou deve ser automático às 48 h?

## 3. BR10: alertas de excesso de velocidade e de possível roubo

- **Hoje:**
  - acima de **35 km/h** (`alocar.telemetry.speeding-threshold-kmh`) abre-se um alerta de excesso de
    velocidade, que o franqueado descarta ou transforma num ticket de manutenção;
  - uma trotinete **disponível** vista a mais de **50 m** do seu hub (`alocar.telemetry.hub-radius-meters`)
    passa a «possível roubo» e abre um alerta, que fecha sozinho quando ela volta;
  - os dois valores são iguais em toda a rede (não há um por franquia nem por hub).
- **Perguntas:**
  - aceita os 35 km/h e os 50 m?
  - ficam iguais para toda a rede, ou cada franquia ou hub deve ter os seus?

## 4. US05: aviso antes do fim da utilização (SCRUM-93)

- **Hoje:** o residente é avisado **10 minutos** antes do fim do tempo que escolheu
  (`alocar.uses.return-warning-before`).
- **Perguntas:** as do cartão SCRUM-93.

## 5. BR13: avaria durante a utilização (SCRUM-95; não implementada)

- **Proposta:**
  - o residente pode reportar uma avaria durante a utilização;
  - na devolução, a trotinete vai para manutenção e o pagamento da utilização fica pendente;
  - ao fechar o ticket, o técnico diz se havia avaria. Se havia, o residente é reembolsado e não paga coima
    por atraso; se não havia, paga a utilização e uma multa fixa por report falso.
- **Pergunta:** a do cartão SCRUM-95. Se o PO aceitar, implementamos; se não, o Product Specs diz que fica
  fora do produto (resposta 5).

## 6. SLOs (QA Manual, secção 5.4)

| SLO | Meta proposta | Como é verificado | Último resultado |
| --- | --- | --- | --- |
| SLO1 | p95 de começar uma utilização < 500 ms com 50 utilizadores; erros < 1 % | k6 | p95 5,7 ms; 0 % de erros (perfil completo, 10/12/2026) |
| SLO2 | p95 de ver as trotinetes livres de um hub < 300 ms com 100 utilizadores | k6 | p95 3,8 ms (perfil completo, 10/12/2026) |
| SLO3 | p95 do atraso da telemetria < 5 s com 200 trotinetes | `load-tests/slo3.sh` ao lado do k6; métrica no Prometheus | 100 % das leituras em < 5 s (200 trotinetes, 10/12/2026) |
| SLO4 | alerta (excesso de velocidade ou possível roubo) no ecrã em ≤ 15 s | métrica no Prometheus (até 10 s no backend, mais 5 s de atualização do ecrã) | painel e alerta no Grafana |
| SLO5 | p95 de terminar a utilização e cobrar < 1 s | k6 | p95 4,6 ms (perfil completo, 10/12/2026) |
| SLO6 | ≥ 99 % de pedidos de health com sucesso por semana | sonda no Prometheus | painel e alerta no Grafana |

- **Pergunta:** aceita estas metas?

## 7. Prazo do ticket de manutenção (US13)

- **Hoje:** um ticket de manutenção tem um prazo de **48 h** depois de ser aberto
  (`alocar.maintenance.ticket-deadline`). O prazo só aparece no ecrã («(prazo ultrapassado)» quando passa);
  ninguém é notificado.
- **Pergunta:** aceita as 48 h?

## 8. Retenção da telemetria (BR9)

- **Hoje:** as leituras de telemetria (posição e velocidade) são apagadas ao fim de **7 dias**, todas as
  noites às 03:00 (`alocar.telemetry.retention`). Fica só a última posição de cada trotinete. O percurso de um
  alerta de roubo com mais de 7 dias deixa de se poder ver.
- **Pergunta:** aceita os 7 dias?

## 9. BR7: devolução só pela tranca (US04, SCRUM-92; por responder)

A primeira versão desta pergunta (o 1 minuto sem sinal e os 50 m da devolução) não chegou a ter resposta: esta
regra substitui-a e está à espera da aprovação do grupo.

- **Proposta:**
  - **trancar** a trotinete no hub onde foi levantada termina a utilização. É a única forma de a devolver: o botão
    «Devolver» deixa de existir;
  - **destrancá-la** é o que diz que saiu. A posição já não conta para a devolução; os 50 m ficam só para o alerta
    de roubo (BR10, pergunta 3);
  - trancada noutro hub, a utilização continua;
  - se a trotinete ficar **5 minutos sem dar sinal** (`alocar.uses.signal-lost-after`), a utilização termina
    sozinha e abre-se um ticket para o franqueado saber onde ela está; a trotinete fica em manutenção até o fechar.
    O atraso conta só até à última leitura, porque depois disso ninguém sabe se já estava no hub, e a duração
    paga não é devolvida.
- **Atenção:** se a aplicação não receber leituras de nenhuma trotinete durante mais de 1 minuto (o broker ou o
  simulador pararam), o problema não é da que está em uso, e nenhuma utilização termina por falta de sinal. Os 5
  minutos voltam a contar quando chegarem leituras. Por isso, se a única trotinete a dar sinal for a que está em
  uso e se calar, a utilização dela também não termina sozinha.
- **Perguntas:**
  - aceita que só a tranca devolva a trotinete?
  - aceita os 5 minutos sem sinal?
  - sem sinal, aceita terminar à hora da última leitura, com a coima contada até aí e sem devolver dinheiro?

## Respostas do PO

Data: 13/12/2026 (decisão do grupo, que tem o papel de PO).

1. BR8: aceita o teto de 50 €, para todas as devoluções em atraso.
2. Trotinete não devolvida: aceita as 48 h e os 300 €; o perdão passa a **14 dias** (mudado no código,
   SCRUM-1018). Dar a trotinete como perdida continua a ser decisão do franqueado, não é automático.
3. BR10: aceita os 35 km/h e os 50 m, iguais em toda a rede.
4. US05: aceita o aviso 10 minutos antes do fim.
5. BR13: não se implementa. Fica documentada como ideia para o futuro (Product Specs, secção 1.2); uma
   trotinete em uso continua a não poder ser reportada (secção 3.3).
6. SLOs: aceita as metas.
7. Prazo do ticket: aceita as 48 h.
8. Retenção da telemetria: aceita os 7 dias.
9. BR7, devolução só pela tranca: **por responder** (pergunta de 21/12/2026).
