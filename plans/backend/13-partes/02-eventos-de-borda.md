# Entrega 13, parte 2 (#157): eventos de borda de todos os tipos

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado. As fatias desta parte se chamam B1 a B9; F1 a F9 são as fatias da [parte 1](./01-mensagens-sinais-erros.md), e D01 a D36 as decisões dela.

Parte da [entrega 13](../13-catalogo-de-nos-bpmn.md). **Decisões**: em 24/12/2026 foi adotada a opção recomendada em todos os pontos da seção 3, inclusive nos marcados como decisão do mantenedor, pela meta que o mantenedor gravou às 11:10 (seguir pelo caminho recomendado, registrando tudo); o registro está no [relatório de decisões](../13-relatorio-de-decisoes.md).

## 1. Resumo

- Requisitos da parte: 129. Ausentes: 61. Parciais: 49. Atendidos: 19. Três mudaram de parcial para atendido em relação à lista (01:01-406, 407 e 408).
- Hoje o evento de borda é o nó `exception`, com dois gatilhos (`error` e `timeout`), preso só a tarefa humana, aprovação, tarefa automatizada e subprocesso. Na execução real, só uma coisa o aciona: a pessoa, na tarefa.
- Seis comportamentos da `main` que a lista não mostrava (seção 2.2): o timer de borda nunca dispara; a borda de subprocesso embutido e a de tarefa automatizada nunca são acionadas; a de atividade de chamada é recusada; a simulação aciona o que a execução não aciona; e a tarefa oferece à pessoa até as bordas de tempo.
- A parte usa a base da parte 1 e não a redefine: `declarations`, `eventDefinitions` no nó (F1), erro (F1), escalação (F2), sinal (F3), mensagem e cancelamento de atividade em andamento (F4, D23).
- 9 fatias, 84 pontos. O plano estimou 21.
- B8 depende da parte 11 e B9 da parte 13: a issue #157 só fecha depois delas (decisão E27).

| Fatia | Título                                                                                   | Requisitos | Execução (suíte) | Pontos | Depende de                           |
| ----- | ---------------------------------------------------------------------------------------- | ---------: | ---------------: | -----: | ------------------------------------ |
| B1    | Evento de borda em qualquer atividade, na borda inteira, com as regras de cancelActivity |         27 |               11 |     13 | F1 e F2 (parte 1)                    |
| B2    | Timer de borda por data e por duração, interrompendo ou não                              |         13 |                1 |     13 | B1; F4 (parte 1)                     |
| B3    | Timer de borda cíclico e histórico longo do workflow                                     |          1 |                0 |     13 | B2                                   |
| B4    | Erro e escalação na borda: correspondência por código e dados capturados                 |         31 |                6 |      8 | B1; F1 e F2 (parte 1)                |
| B5    | Mensagem e sinal na borda, interrompendo ou não                                          |         27 |                1 |      8 | B1; F3 e F4 (parte 1)                |
| B6    | Evento de borda condicional                                                              |         11 |                0 |     13 | B1; F1 (parte 1)                     |
| B7    | Multiple e Parallel Multiple na borda                                                    |         10 |                2 |      8 | B2, B3, B4, B5 e B6                  |
| B8    | Fecho com o subprocesso de evento: Completing, Failing, Terminating e término aninhado   |          6 |                6 |      5 | B1; parte 11 (subprocesso de evento) |
| B9    | Fecho com compensação e cancelamento na borda                                            |          3 |                0 |      3 | B1; parte 13                         |
| Total |                                                                                          |        129 |               27 |     84 |                                      |

Abreviações de caminho usadas neste documento:

| Sigla | Caminho                                                                               |
| ----- | ------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model` |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`        |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`            |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`             |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                    |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                     |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`          |
| TK    | `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model`     |
| CT    | `packages/contracts`                                                                  |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                 |
| FS    | `apps/frontend/backoffice/src`                                                        |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                    |

## 2. Conferência do estado na main

Como foi feita: as citações de arquivo, linha e trecho da lista foram comparadas por programa com o código de `8adf06af9`, e todas conferem; depois, o caminho do evento de borda foi lido do editor ao worker. Nada foi executado.

Resultado: 129 requisitos, 61 ausentes, 49 parciais e 19 atendidos. O anexo traz cada um.

Correções de estado:

| Requisito                           | De      | Para     | Motivo                                                                      |
| ----------------------------------- | ------- | -------- | --------------------------------------------------------------------------- |
| 01:01-406 (`id`, Common Executable) | parcial | atendido | É o mesmo atributo de 01:01-220, já dado como atendido (`PG/Node.java:13`). |
| 01:01-407 (`name`)                  | parcial | atendido | É o mesmo atributo de 01:01-221.                                            |
| 01:01-408 (`attachedToRef`)         | parcial | atendido | É o mesmo atributo de 01:01-222 (`PG/Node.java:14`, `parentId`).            |

### 2.1 O que existe hoje

| Grupo             | O que existe                                                                             | Citação                                                                                                                                                                                                                                         | O que falta                                                                                                   |
| ----------------- | ---------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| Modelo e catálogo | Nó `exception` com gatilho `error` ou `timeout`, tempo limite e "Interrompe a atividade" | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeField.java:59 `EXCEPTION_TRIGGER("exceptionTrigger", FieldType.CHOICE,`; PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a atividade",` | Definições de evento, vários gatilhos, `parallelMultiple`, data, ciclo, condição, mensagem, sinal e escalação |
| Onde prende       | Tarefa humana, aprovação, tarefa automatizada e subprocesso                              | PC/domain/model/NodeRules.java:149 `node.name() + " precisa estar preso a uma tarefa humana, aprovação, "`                                                                                                                                      | Tarefa, envio de mensagem, "para cada", recebimento (F4) e os tipos das próximas partes                       |
| Canvas            | Círculo preso à base da atividade, tracejado quando não interrompe                       | FE/model/composite.ts:161 `x: BLOCK_SIZE.width - EXCEPTION_SPACING * (siblings.length + 1),`                                                                                                                                                    | Qualquer ponto da borda e saída em qualquer direção                                                           |
| Interpretador     | `raise` interrompe (tira a ficha e o que está dentro) ou abre um caminho a mais          | PG/RunActions.java:203 `static InterpreterResult raise(RunTarget target, String boundaryId,`                                                                                                                                                    | Gatilhos reais, filha, itens do "para cada", condição e gatilhos múltiplos                                    |
| Borda por tempo   | O interpretador aceita `DeadlineReached` com a exceção                                   | PG/RunSignals.java:47 `RunStep.Boundary first = firstToExpire(step);`                                                                                                                                                                           | O worker não arma o prazo da borda                                                                            |
| Tarefa e painel   | A pessoa registra a exceção na tarefa                                                    | RW/adapters/in/engine/EffectViews.java:221 `for (RunStep.Boundary boundary : open.exceptions()) {`                                                                                                                                              | Separar o que é da pessoa do que dispara sozinho                                                              |

### 2.2 Comportamentos da main que a lista não mostrava

1. **O timer de borda nunca dispara na execução.** O worker arma só os prazos da própria etapa (RW/adapters/in/engine/InterpreterWorkflow.java:1497 `: EffectViews.dueAt(now(), step.times().deadline());` e :1504 `: EffectViews.dueAt(now(), step.times().dueIn());`). `RunOpenStep.Times` não tem prazo de borda. O vencimento vai sem exceção escolhida (:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`), e o interpretador, quando a etapa tem prazo próprio, segue esse prazo e não a borda (PG/RunSignals.java:35-52). Os prazos com política de incidente ou de reatribuição são tratados antes pelo próprio worker (InterpreterWorkflow.java:751-766).
2. **A borda do subprocesso embutido nunca é acionada.** A única origem de `raise` é a decisão de uma tarefa (RW/adapters/in/queue/TaskDecidedRoute.java:39 `body.optionalText("exception")`, lido da mensagem da tarefa, e RW/adapters/in/engine/Decisions.java:39 `case DecisionInput.RAISE -> new RunEvent.Raise(`), e o escopo não tem tarefa.
3. **A borda da tarefa automatizada (semântica 3) nunca é acionada.** A etapa vira atividade do worker Go, sem tarefa (InterpreterWorkflow.java:1486 `return startActivity(step);` e :1597 `dispatched.put(activation, new Dispatched(step, null, Wait.ACTIVITY));`).
4. **A borda da atividade de chamada é recusada** (PG/RunActions.java:206 `if (waiting || target.step().runsAsChild()) {`).
5. **A simulação e a execução divergem**: a simulação vence a borda por tempo (PA/in/rest/SimulationReader.java:77 `case "deadline" -> new RunEvent.DeadlineReached(step, token,`), e a execução nunca faz isso.
6. **A tarefa oferece à pessoa todas as bordas, inclusive as de tempo** (RW/adapters/in/engine/EffectViews.java:220-224).

B1 e B2 corrigem os itens 1 a 5 nas versões publicadas depois delas; o item 6 depende de E15.

## 3. Decisões

As linhas "L" são as do texto da especificação (`tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`). Nenhuma decisão foi tomada: cada uma traz a recomendada. P13-04 e P13-05 do plano são respondidas aqui para esta parte.

### 3.1 Pontos em que o texto pede decisão (9 requisitos)

#### E01. A tabela de conformidade não lista `attachedToRef` no evento de borda condicional (01:01-269 e 273)

- **Opções:**
  - A. Suportar `attachedToRef` como em todo evento de borda. Ganha: um só modelo, e sem ele o evento não é de borda. Perde: nada.
  - B. Seguir a linha ao pé da letra, sem o vínculo. Perde: evento de borda que não se sabe onde está.
- **Recomendada:** A.
- **Por quê:** É omissão da tabela: a Table 10.91 dá `attachedTo` a todo BoundaryEvent.
- **Fonte:** L1441, L1444 e L11963.

#### E02. Como o erro capturado casa com a borda (02:02-146): `errorCode` (8.3.3) ou nome (Table 10.90)

- **Opções:**
  - A. Seguir D09 da parte 1: pelo `errorCode`; borda sem `errorRef`, ou com Error sem `errorCode`, pega qualquer erro. Ganha: atende 02:02-145 e 146 à letra e serve ao erro de atividade automática, que só traz o código (D14). Perde: um Error com nome e sem código não seleciona nada.
  - B. Casar pelo nome, como diz a Table 10.90 ("named Error"). Ganha: Error sem código passaria a selecionar. Perde: contraria 02:02-145 ("sem `errorCode`, qualquer erro") e D09.
- **Recomendada:** A; a parte 2 não redefine o casamento, e a B4 só o exercita na borda, em toda atividade.
- **Por quê:** A 8.3.3 define o atributo e é o texto que a lista da parte cita; a parte 1 já a adotou.
- **Fonte:** L4830-4834 e L11840-11842; D09 da parte 1.

#### E03. Como a escalação capturada casa com a borda (02:02-157)

- **Opções:**
  - A. Seguir D09 da parte 1: pelo `escalationCode`; sem referência ou sem código, qualquer escalação. Ganha: simetria com o erro. Perde: o mesmo de E02.
  - B. Casar pelo nome da Escalation (Table 10.90, "named Escalation"). Perde: contraria 02:02-156 e 157, e D09.
- **Recomendada:** A.
- **Por quê:** O mesmo par de textos do erro.
- **Fonte:** L4871-4875 e L11824; D09 da parte 1.

#### E04. Quais atividades aninhadas terminam na interrupção (07:07-222)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Todas as que não estão em estado final, inclusive Ready e Active, e os subprocessos de evento não interruptivos. Ganha: nada continua dentro de um escopo interrompido. Perde: corrige a frase da especificação.
  - B. Ao pé da letra: só as que não estão em Ready, Active nem em estado final. Perde: as atividades ativas continuariam dentro de um escopo cancelado.
- **Recomendada:** A.
- **Por quê:** A leitura literal deixaria atividades Ready e Active dentro de um escopo que a frase anterior leva a Failing ou Terminating, e contraria o que o motor já faz ao interromper (`PG/RunActions.java:255`).
- **Fonte:** L19988-19991.

#### E05. O texto de herança do BoundaryEvent cita as tabelas 8.44 e 8.46 (10:10-264)

- **Opções:**
  - A. Usar a tabela impressa em seguida, a 10.91. Ganha: nada a mais. Perde: nada.
  - B. Procurar outra tabela. Perde: não há.
- **Recomendada:** A.
- **Por quê:** Erro de numeração, sem efeito no comportamento.
- **Fonte:** L11953-11967.

#### E06. A Table 10.92 não tem linha para Parallel Multiple (10:10-278)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. A regra da linha Multiple: admite os dois valores se todos os gatilhos admitirem; com Error ou Cancel, sempre interrompe. Ganha: uma regra só para os dois. Perde: é leitura de lacuna.
  - B. Parallel Multiple sempre interrompe. Perde: tira um comportamento que Message, Timer, Signal e Conditional admitem.
- **Recomendada:** A.
- **Por quê:** A restrição vem dos gatilhos, e não de quantos precisam ocorrer.
- **Fonte:** L11975-11990.

#### E07. 13.4.3 não cita Escalation entre os eventos que podem não cancelar (10:10-323)

- **Opções:**
  - A. Seguir a Table 10.92, que admite `cancelActivity` falso na Escalation. Ganha: coerência com 10:10-239. Perde: nada.
  - B. Seguir a lista de 13.4.3. Perde: a escalação sempre interromperia, contra o padrão dela.
- **Recomendada:** A.
- **Por quê:** A tabela é a definição do atributo, e o texto da Escalation diz que o padrão é não abortar.
- **Fonte:** L11824-11826, L11980 e L20508-20509.

#### E08. 10.4.6 lista só Message, Signal, Timer e Conditional sem cancelamento (11:11-101)

- **Opções:**
  - A. Seguir a Table 10.92: só Error e Cancel obrigam a interromper. Ganha: Escalation e Multiple não interruptivos existem. Perde: nada.
  - B. Seguir a lista de 10.4.6. Perde: contraria a tabela e as linhas 12933 e 12961.
- **Recomendada:** A.
- **Por quê:** O próprio 10.4.6 lista Escalation, Multiple e Parallel Multiple como não interruptivos mais abaixo.
- **Fonte:** L12781, L12933 e L12961.

### 3.2 Perguntas em aberto e escolhas de desenho

#### E09. De quando o relógio do timer de borda conta, e se sobrevive a reatribuição, retentativa e pausa

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Conta da ativação da instância da atividade (a ficha ou o escopo abre) e não reinicia: reatribuição, resolução de incidente que reabre a etapa e pausa mantêm o instante. Ganha: o prazo que a pessoa vê não anda. Perde: o worker precisa levar o instante para a ficha nova.
  - B. Cada ficha nova recomeça o relógio. Perde: reatribuir adia o prazo sem ninguém pedir.
  - C. A pausa congela o relógio. Perde: contraria o ADR 0043, em que os prazos vencem na pausa.
- **Recomendada:** A.
- **Por quê:** O texto liga a espera à ativação do evento e não trata reatribuição, retentativa nem pausa: a escolha é nossa, e a opção A é a que não desloca o prazo já mostrado.
- **Fonte:** L10902-10903, L19985-19987; `docs/adr/0043` (pausa); `PG/ResumeEntry.java` (instantes absolutos).

#### E10. O que vai em `timeDate`, `timeDuration` e `timeCycle`, e quando é avaliado

- **Opções:**
  - A. Texto ISO 8601 literal ou expressão CEL que resulta em texto ISO 8601, avaliada quando o timer é armado; meses e anos calculados no fuso da definição (o campo que a parte 3 propõe em D07) e, sem ele, em UTC. Ganha: cobre o formato inteiro e prazo calculado dos dados. Perde: o editor precisa de um construtor além do campo "quantidade e unidade".
  - B. Só literal. Perde: prazo não depende de dado do processo.
  - C. Manter quantidade e unidade de hoje (`PG/Duration.java`: minutos a semanas, 1 a 999). Perde: não é ISO 8601 e não tem data nem ciclo.
- **Recomendada:** A; o formulário continua oferecendo quantidade e unidade e grava o ISO 8601.
- **Por quê:** A especificação pede Expression cujo resultado siga o ISO 8601, e o repositório já avalia CEL no interpretador.
- **Fonte:** L12665-12682; `docs/adr/0019`; D07 da parte 3 (a mesma definição de timer).

#### E11. `timeDate` que já passou na hora de armar

- **Opções:**
  - A. Dispara em seguida. Ganha: o mesmo que o temporizador de hoje faz com data passada. Perde: nada.
  - B. Incidente. Perde: trava o processo por um caso previsível.
- **Recomendada:** A.
- **Por quê:** O gatilho é o instante; instante passado já ocorreu.
- **Fonte:** L11807; `RW/adapters/in/engine/InterpreterWorkflow.java:686-690` (prazo já vencido não espera).

#### E12. Quantas vezes o `timeCycle` dispara

- **Opções:**
  - A. Sem interromper: a cada ocorrência, até o número de repetições ou até a atividade sair de ativa. Interrompendo: só na primeira. Ganha: segue o ciclo e a regra de um handler interruptivo. Perde: nada.
  - B. Uma vez só. Perde: ciclo vira data.
- **Recomendada:** A.
- **Por quê:** O gatilho é um ciclo, e cada ocorrência é consumida.
- **Fonte:** L11807, L12928-12935 e L20506-20509.

#### E13. Ciclo longo e o teto do histórico do Temporal (51.200 eventos ou 50 MB)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. `continueAsNew` num ponto seguro (sem filha, atividade nem atualização em andamento), levando o estado, mais intervalo mínimo de 1 minuto (a menor unidade de tempo de hoje). Ganha: ciclo sem limite de repetições. Perde: serializar o estado do workflow (B3); filhas não atravessam o `continueAsNew`.
  - B. Exigir o número de repetições e um intervalo mínimo na publicação. Ganha: simples. Perde: poda o ciclo sem fim, que o ISO 8601 permite.
  - C. Parar o ciclo com incidente perto do teto. Perde: o processo deixa de fazer o que foi desenhado.
- **Recomendada:** A, com C como proteção quando nunca há ponto seguro.
- **Por quê:** O workflow não usa `continueAsNew` hoje, e cada disparo acrescenta eventos ao histórico; o mantenedor pediu o comportamento inteiro.
- **Fonte:** Documentação do Temporal (limites do histórico, Continue-As-New e filhas), consultada pelo Context7; `RW/adapters/in/engine/InterpreterWorkflow.java`.

#### E14. Quando a condição de borda é avaliada e se dispara de novo

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Ao armar e depois de cada passo que muda dados; dispara na passagem de falso para verdadeiro, e ao armar o valor anterior conta como falso. Interrompendo, uma vez; sem interromper, de novo só depois de voltar a falso. Ganha: determinístico, sem consulta periódica, e a mesma regra do início condicional. Perde: condição sobre relógio não existe (use timer).
  - B. Só quando um dado muda, ignorando a condição já verdadeira na ativação. Perde: a borda nunca dispara quando a atividade já começa na condição.
  - C. Dispara a cada passo enquanto verdadeira. Perde: caminhos sem fim.
- **Recomendada:** A.
- **Por quê:** A regra "falso e depois verdadeiro" é a única que o texto dá a uma condição, e o interpretador só vê dados mudarem nos passos.
- **Fonte:** L10902-10903, L11182-11183 (Table 10.84, início condicional) e L12279.

#### E15. A exceção registrada por pessoa convive com quais eventos de borda

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Com erro e escalação, e com o formato antigo (`exceptionTrigger`) nas versões já publicadas; timer, mensagem, sinal e condição disparam só pelo gatilho, na semântica nova. Ganha: o evento faz o que o símbolo diz. Perde: a pessoa deixa de antecipar um prazo nos desenhos novos.
  - B. Com todos os eventos de borda, como hoje. Ganha: a pessoa antecipa qualquer evento. Perde: a tarefa oferece o que não é dela, e o gatilho desenhado deixa de ser o que dispara.
  - C. Com nenhum evento novo: só o formato antigo. Ganha: uma origem por evento. Perde: a pessoa não tem como lançar erro nem escalação da própria tarefa nos desenhos novos.
- **Recomendada:** A.
- **Por quê:** O erro e a escalação podem ser resultado do trabalho de quem faz a tarefa, que é o uso de hoje; os outros gatilhos vêm de fora. É escolha de produto, que o texto não faz.
- **Fonte:** L10907-10910; D36 e seção 4.6 da parte 1 (a exceção registrada por pessoa continua como está).

#### E16. Borda interruptiva numa atividade de chamada: o que acontece com a instância chamada

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Seguir o `cancelPropagation` do bloco (`cancel`, o padrão, cancela a filha; `let-finish` a deixa terminar). Ganha: a escolha que a pessoa já fez vale para toda saída, como hoje em `withdrawnChildren`. Perde: com `let-finish` a instância chamada sobrevive à atividade cancelada.
  - B. Sempre cancelar a filha. Ganha: leitura estrita de "a atividade é cancelada". Perde: a opção do bloco passa a valer só no cancelamento da mãe.
- **Recomendada:** A.
- **Por quê:** O padrão já cumpre o texto, e `let-finish` é pedido explícito de quem desenhou. A compensação da filha é da parte 13.
- **Fonte:** L20506-20507; `docs/adr/0043` (cancelPropagation); `RW/adapters/in/engine/InterpreterWorkflow.java:1823`.

#### E17. Efeito externo já iniciado quando a borda interrompe uma ServiceTask

- **Opções:**
  - A. Pedir o cancelamento da atividade e registrar na linha do tempo que o efeito pode ter ocorrido, para todo gatilho interruptivo (o D23 da parte 1 faz isso para mensagem). Ganha: uma regra só. Perde: o efeito pode ter saído.
  - B. Esperar a atividade terminar antes de sair. Perde: deixa de interromper.
- **Recomendada:** A.
- **Por quê:** O texto cancela a Activity sem olhar o estado dela.
- **Fonte:** L20506-20507; D23.

#### E18. Borda em atividade multi-instância ("para cada")

- **Opções:**
  - A. Vale para o conjunto: um timer por ativação do bloco, e interromper cancela todos os itens. Ganha: é o que o texto diz. Perde: não há borda por item. O que a parte 10 pede é capturar na borda os eventos que a multi-instância lança (08:08-140, L9273-9274), e isso usa a borda do conjunto.
  - B. Uma borda por item. Perde: contraria 10:10-322.
- **Recomendada:** A.
- **Por quê:** O texto manda cancelar todas as instâncias.
- **Fonte:** L20506-20507; `docs/adr/0041`.

#### E19. Que eventos de borda cada tipo de atividade admite

- **Opções:**
  - A. Todos os da Table 10.92 em toda Activity (Cancel só em subprocesso transacional), inclusive envio, recebimento, manual, script, regra de negócio, ad hoc e chamada. Ganha: o texto não separa por tipo. Perde: timer em tarefa de script quase nunca vence.
  - B. Uma matriz própria por tipo. Perde: inventa restrição.
- **Recomendada:** A.
- **Por quê:** A especificação fala sempre em Activity; as duas exceções (Cancel e Compensation) são por gatilho.
- **Fonte:** L11995-12004.

#### E20. Multiple e Parallel Multiple: ordem, repetição e o que vale depois de disparar

- **Opções:**
  - A. Multiple: qualquer gatilho dispara. Parallel Multiple: a ordem não importa, o gatilho repetido conta uma vez (ficam os dados do último), a condição que ficou verdadeira conta mesmo que volte a falso, e a contagem zera quando o evento dispara. Ganha: determinístico e sem perder ocorrência. Perde: a repetição não acumula disparos.
  - B. Enfileirar repetições. Perde: o texto não pede contagem.
- **Recomendada:** A.
- **Por quê:** Os gatilhos são REQUIRED, e nada sobre ordem ou quantidade.
- **Fonte:** L12557 e L12598-12599.

#### E21. Error num Parallel Multiple de borda

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Aceitar: o erro suspende a atividade no lugar do lançamento, fica guardado, e o evento dispara (interrompendo) quando os outros gatilhos chegarem; a execução mostra a etapa suspensa. Ganha: nada é recusado. Perde: se os outros nunca chegarem, a etapa fica parada até alguém cancelar.
  - B. Recusar na publicação. Ganha: não há etapa presa. Perde: tira uma combinação que o texto não proíbe.
- **Recomendada:** A, com aviso na publicação.
- **Por quê:** O texto suspende a execução no lançamento do erro e exige todos os gatilhos para o evento disparar; nada proíbe a combinação.
- **Fonte:** L10908-10909 e L12598-12599.

#### E22. Completing espera o caminho que saiu de uma borda não interruptiva? (07:07-219 e 220)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Não: espera só os subprocessos de evento (parte 11); o caminho da borda segue fora da atividade, e depois de concluída ela não aceita novo disparo. Ganha: segue 10.4.6, que manda terminar o caminho com Fim próprio. Perde: é leitura de "Event Handlers attached to an Activity".
  - B. A atividade só conclui quando os caminhos da borda terminarem. Perde: caminho que volta ao fluxo principal nunca "termina", e a atividade trava.
- **Recomendada:** A.
- **Por quê:** O caminho da borda é fluxo do nível de fora, paralelo à atividade; o handler de dentro é o subprocesso de evento.
- **Fonte:** L12961-12975 e L19980-19986.

#### E23. Caminho não interruptivo que volta ao fluxo principal (11:11-107 e 124)

- **Opções:**
  - A. Aviso na publicação, sem bloquear. Ganha: o cuidado do texto fica visível. Perde: o desenho errado ainda publica.
  - B. Bloquear. Perde: a junção é BPMN válido.
- **Recomendada:** A.
- **Por quê:** "Care MUST be taken" é dever de quem modela, e não proibição de ligação.
- **Fonte:** L12788-12790 e L12972-12975.

#### E24. Duas bordas para a mesma declaração na mesma atividade (11:11-112 e 113)

- **Opções:**
  - A. Recusar na publicação quando uma delas interrompe; várias não interruptivas passam. Declarações diferentes, e a borda sem referência junto da específica, passam. Ganha: é a regra do texto. Perde: nada.
  - B. Aceitar e escolher pela ordem do desenho. Perde: resultado depende de ordem que o texto não dá.
- **Recomendada:** A; timer e condição são declarados no próprio evento, então cada um é uma declaração.
- **Por quê:** O texto estende a restrição dos subprocessos de evento às bordas.
- **Fonte:** L12923-12935.

#### E25. Número de semântica

- **Opções:**
  - A. B2 usa o próximo número livre (5, se a parte 1 parar no 4) com um método `boundaryTimersFire()`; B3 a B7 só trazem elementos novos e o reusam. Ganha: versões já publicadas não mudam. Perde: borda de tempo publicada antes continua sem disparar.
  - B. Fazer as versões publicadas passarem a disparar. Perde: muda processo em produção sem publicação.
- **Recomendada:** A.
- **Por quê:** O plano exige número novo para comportamento novo, e D29 da parte 1 só sobe o número quando muda o que já é publicável.
- **Fonte:** Plano da entrega 13, seção "Como cada parte é feita"; D29 da parte 1; `PG/Semantics.java`.

#### E26. Rótulo do nó e leitura do formato antigo (o tipo já é mantido por D30)

- **Opções:**
  - A. O rótulo passa a "Evento de borda"; `exceptionTrigger` e `timeout` são lidos, e o editor grava a definição nova. Ganha: a tela usa o nome do BPMN e nenhum contrato quebra. Perde: nome interno (`exception`) diferente do rótulo.
  - B. Manter o rótulo "Evento de exceção". Perde: o nome não cobre mensagem, sinal, tempo e condição, que não são exceção para quem não interrompe.
- **Recomendada:** A.
- **Por quê:** É o padrão de `FE/model/draft-legacy.ts`: ler o antigo e gravar o novo.
- **Fonte:** D30 da parte 1; `PG/NodeKind.java:26`; `FE/model/draft-legacy.ts`.

#### E27. Requisitos que só fecham com as partes 11 e 13

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Ficam na parte 2, nas fatias B8 e B9, bloqueadas pelas partes 11 e 13. Ganha: as listas confirmadas não mudam. Perde: a issue #157 só fecha depois delas.
  - B. Movê-los para as listas das partes 11 e 13. Ganha: #157 fecha inteira antes. Perde: muda listas e contagens confirmadas.
- **Recomendada:** A.
- **Por quê:** É a mesma escolha de D33 na parte 1; mudar lista é mudança de escopo.
- **Fonte:** D33; `.agents/rules/scope-confirmation.md`.

#### E28. Migração de execução com timer de borda armado

- **Opções:**
  - A. A entrada de retomada leva o instante de cada borda armada (e as repetições que faltam). Ganha: o prazo não se desloca, e quem migra hoje continua migrando. Perde: um campo a mais na retomada.
  - B. Recusar a migração de etapa com borda armada. Perde: tira um caso que hoje migra.
- **Recomendada:** A.
- **Por quê:** A retomada já leva o responsável e o prazo absoluto, para a migração não deslocar o prazo que a pessoa via (comentário da classe em `PG/ResumeEntry.java`).
- **Fonte:** `PG/ResumeEntry.java`; `docs/adr/0049`.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta (origem)                                                                                                                       | Onde                             |
| --------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------- |
| Expressões de tempo dependem de dados da instância, e quando são avaliadas (eventos-intermediarios-borda#3)                             | E10                              |
| Relógio do timer de borda, retentativa, reatribuição e pausa (eventos-intermediarios-borda#27)                                          | E09                              |
| Que falhas contam como erro do processo (eventos-intermediarios-borda#31)                                                               | D14 da parte 1                   |
| Instante de contagem e o que `timeCycle` faz (10-352, 10-353)                                                                           | E09 e E12                        |
| Quando a condição é reavaliada (10-356, 10-357, 10-415)                                                                                 | E14                              |
| Casamento de `errorRef` e precedência sobre o subprocesso de evento (10-364, 10-365, 11-229, 11-230)                                    | E02 e D16                        |
| Casamento e propagação da escalação (10-368, 10-369, 11-233, 11-234)                                                                    | E03 e F2 da parte 1              |
| Mensagem interrompe a atividade em qualquer estado (10-431, 11-268)                                                                     | D23 e E17                        |
| Mensagem que chega antes de a borda estar armada (10-406, 11-256)                                                                       | D18 da parte 1                   |
| `timeCycle` não interruptivo dispara repetidamente (10-433, 11-271)                                                                     | E12                              |
| Quando a condição de borda é reavaliada e se dispara de novo (10-446, 10-447, 11-281)                                                   | E14                              |
| Ordem e repetição de gatilhos (10-453)                                                                                                  | E20                              |
| Efeito externo já iniciado quando a borda interrompe (10-459, 11-288)                                                                   | E17                              |
| SendTask, ManualTask, ReceiveTask, ScriptTask, BusinessRuleTask e AdHocSubProcess: que bordas admitem (10-460, 10-465 a 10-468, 10-470) | E19                              |
| Borda em multi-instância (10-462)                                                                                                       | E18                              |
| Erro que sai do processo chamado (10-464)                                                                                               | D24 da parte 1                   |
| Erro e escalação sem borda no SubProcess (08-272)                                                                                       | D16 e D24                        |
| O que dispara a borda de erro do SubProcess (08-293)                                                                                    | D36                              |
| Timer de borda no SubProcess: de quando conta e se repete (11-293)                                                                      | E09 e E12                        |
| Definições válidas na borda de SubProcess e CallActivity (11-294)                                                                       | E19 e Table 10.92 (E08)          |
| Borda da CallActivity e a instância chamada (08-289, 08-291, 08-292)                                                                    | E16; a compensação é da parte 13 |
| Quais eventos cancelam o escopo e o estado das atividades canceladas (08-295, 11-301)                                                   | E04 e E08                        |

## 4. Desenho

Os modelos seguidos são os do próprio repositório e da parte 1: o interpretador puro (`docs/adr/0039`), o número de semântica (`docs/adr/0043`), as inscrições abertas com a atividade (parte 1, `SubscriptionOpened` e `SubscriptionClosed`), o temporizador da etapa (`RW/adapters/in/engine/InterpreterWorkflow.java:1869`) e a leitura do formato antigo (`FE/model/draft-legacy.ts`).

### 4.1 Definições no documento e no grafo

O evento de borda usa `eventDefinitions` e `eventDefinitionRefs` da parte 1. Mensagem, sinal, erro e escalação apontam declarações do processo. A parte 2 acrescenta duas definições escritas no próprio evento, `TimerEventDefinition` e `ConditionalEventDefinition`, que o início por evento (parte 3, desenhada em paralelo) usa também, com o fuso e a extensão de calendário no timer (D07 da parte 3); a fatia que entrar primeiro cria as classes e a outra as reusa:

```json
{
  "id": "no-borda-1",
  "kind": "exception",
  "parentId": "no-tarefa-1",
  "data": {
    "label": "Lembrete",
    "interrupting": false,
    "parallelMultiple": false,
    "eventDefinitions": [
      { "type": "timer", "id": "def-1", "timeCycle": "R3/PT1H" },
      {
        "type": "conditional",
        "id": "def-2",
        "condition": "etapas.pedido.valor > 1000.0"
      }
    ]
  }
}
```

- `parentId` continua sendo o `attachedToRef`, e `interrupting` o `cancelActivity`.
- A posição é a do nó no documento, relativa à atividade; o lado da borda, que decide de onde a ligação sai, é derivado dela.
- `exceptionTrigger` e `timeout` continuam lidos (versões publicadas e rascunhos antigos). Ao salvar, o editor grava a definição nova (E26).

### 4.2 Catálogo de nós

| Tipo                                                               | Hoje                                                               | Passa a ter                                                                |
| ------------------------------------------------------------------ | ------------------------------------------------------------------ | -------------------------------------------------------------------------- |
| `exception`                                                        | "Evento de exceção"; `exceptionTrigger`, `timeout`, `interrupting` | "Evento de borda"; lista de definições, `parallelMultiple`, `interrupting` |
| `task`, `send-message`, `for-each`, `receive-task` (F4)            | não aceitam borda                                                  | aceitam                                                                    |
| `human-task`, `approval`, `automated-task`, `subprocess`           | aceitam                                                            | sem mudança                                                                |
| tipos das partes 8 e 11 (manual, script, regra de negócio, ad hoc) | não existem                                                        | aceitam por serem atividades                                               |

"Aceita borda" passa a sair da categoria do tipo (atividade), em `PG/NodeTypes.java`, para um tipo novo não precisar lembrar do sinal. A versão do catálogo é o próximo número livre depois do 6 da parte 1.

### 4.3 Validação e publicação

Em `PC/domain/model`, compostas pelo `GraphValidator`, no padrão de `NodeRules` e das `EventRules` da F1, com texto em PT-BR; o painel repete em `FE/model` o que já repete hoje:

- borda presa a uma atividade; sem definição de evento, recusa (None não se prende, 11:11-063);
- Table 10.92: Error e Cancel só interrompem; Multiple e Parallel Multiple seguem o mais restritivo (E06);
- uma só borda interruptiva por declaração na mesma atividade (E24);
- timer: exatamente um de `timeDate`, `timeDuration` e `timeCycle`, em ISO 8601 ou CEL (E10);
- condição obrigatória, lendo só dados do nível da atividade (`ExpressionEngine.check` e `DataRules`);
- aviso: caminho não interruptivo que volta ao fluxo principal (E23) e Error em Parallel Multiple (E21);
- "A borda MUST ser origem de fluxo" já vale pela saída obrigatória (`PC/domain/model/NodeRules.java:88`); várias saídas na mesma borda são de 10:10-284, na parte 6.

### 4.4 Interpretador puro

- `RunStep.Boundary` passa a levar as definições e `parallelMultiple`; `RunCompiler` lê o formato novo e o antigo.
- Efeitos (`PG/RunEffect.java`): `BoundaryTimerArmed(ficha, etapa, borda, timer)` com a expressão já avaliada, `BoundaryTimerCarried(ficha antiga, ficha nova)` na reabertura, e `BoundaryTriggered(ficha, etapa, borda, gatilho, interrompe)`; `ExceptionRaised` fica para a exceção da pessoa. Mensagem e sinal usam `SubscriptionOpened` e `SubscriptionClosed` da parte 1.
- Acontecimentos: o vencimento é o `DeadlineReached(etapa, ficha, borda)` que já existe (`PG/RunEvent.java`); mensagem e sinal são os da parte 1; `Raise` continua sendo o da pessoa (E15).
- Condição: depois que o avanço para (`PG/RunSettle.java`), uma função pura avalia as bordas condicionais das atividades vivas e dispara as que passaram de falso para verdadeiro, até nada mais mudar, dentro do limite de passos automáticos que já existe.
- `RunState` guarda, por ficha e borda, o último valor da condição e os gatilhos já ocorridos do Parallel Multiple.
- Interrupção: tira a ficha, o que está dentro (`RunRefs.isWithin`, que já existe), todas as fichas e a coleção do "para cada" (novo), e aceita a etapa que roda como filha (hoje recusada). Concluir a atividade desarma as bordas.
- O caminho da borda corre no nível de fora e não lê os dados de dentro (11:11-109), como hoje.
- Sem relógio nem identificador aleatório na lib.

### 4.5 Worker e disparo

- Cada fatia entra com o próprio `Workflow.getVersion` (`bpmn-boundaries`, `bpmn-boundary-timers`, `bpmn-boundary-cycles`, `bpmn-boundary-conditions`, `bpmn-boundary-multiple`), no padrão de `InterpreterWorkflow.java`, e com histórias de replay em `apps/backend/run/worker/src/test/resources/histories/`.
- Timers de borda num mapa próprio por ficha e borda, ao lado do `dispatched`, somado em `nearestDue` (`InterpreterWorkflow.java:694`). Ele cobre ficha de escopo, filha e atividade, que hoje não têm prazo de borda armado.
- Interrupção de atividade do worker Go: `CancellationScope` por atividade (F4, D23). Filha: o `withdrawnChildren` que já existe (:1823). Incidente aberto na etapa: fechado como etapa que saiu por outro caminho.
- Pausa: o timer vence, e o que ele abre fica no portão (ADR 0043).
- B3: `continueAsNew` quando `Workflow.getInfo().isContinueAsNewSuggested()`, só em ponto seguro, levando o estado na entrada do workflow.
- Migração (ADR 0049): a entrada de retomada leva os instantes das bordas armadas (E28).
- O teste de equivalência entre simulação e workflow (ADR 0039, `SimulationEquivalenceTest`) ganha os casos de borda, para a divergência da seção 2.2 não voltar.

### 4.6 Serviços

| Serviço                | O que muda                                                                                                                                    |
| ---------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| `process`              | validação, catálogo e simulação: o `deadline` com a borda já existe; mensagem e sinal são as respostas da parte 1; a condição dispara sozinha |
| `run`                  | ativação com as bordas armadas (gatilho, interrompe, vencimento, repetições), linha do tempo com "evento de borda disparado", migração        |
| `run-worker`           | seção 4.5                                                                                                                                     |
| `task`                 | recebe só as exceções que a pessoa registra (E15); a interrupção continua saindo como `task.withdrawn.v1`                                     |
| `board`, `integration` | nada novo: a etapa delegada segue como hoje, e mensagem e sinal entram pela parte 1                                                           |
| `activity-worker`      | honrar o cancelamento da atividade (conferir na F4)                                                                                           |
| infraestrutura         | nada                                                                                                                                          |

### 4.7 Contratos

- `apps/backend/process/openapi/openapi.yaml`: definições de timer e de condição, `parallelMultiple` e os códigos novos de validação.
- `apps/backend/run/openapi/openapi.yaml`: bordas armadas na ativação e a entrada nova na linha do tempo.
- `CT/schemas/task.dispatched.v1.json`: `body.exceptions[]` sem campo novo; passa a levar só as da pessoa.
- O e2e confere os simulados contra esses OpenAPI, como hoje (`E2E/support/openapi-contract.ts`).

### 4.8 Semântica e versões

A F1 introduz a semântica 4. B2 introduz o próximo número livre (E25). Versão publicada antes mantém o comportamento: a borda de tempo continua sendo oferecida à pessoa e não dispara sozinha. A borda em tipo de atividade que hoje não a aceita só existe em versão publicada depois de B1.

### 4.9 ADRs

- ADR novo "Eventos de borda" (o próximo número livre; a parte 1 reserva o 0057): armar e desarmar, relógio, condição, gatilhos múltiplos, histórico longo.
- Revisões: 0043 (timers de borda, pausa, filha), 0044 (cancelamento de atividade), 0049 (retomada com bordas armadas), 0029 (`continueAsNew`), 0039 (efeitos de borda).

### 4.10 Telas

| Tela                                                                                                                                                                                | Rota e menu                                                | Permissão                             | Carregando                | Vazio                                                                 | Erro                         |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- | ------------------------------------- | ------------------------- | --------------------------------------------------------------------- | ---------------------------- |
| Biblioteca e canvas: soltar "Evento de borda" na borda de qualquer atividade e movê-lo por ela; contorno sólido ou tracejado e marcador do gatilho                                  | `/processos`, Editor                                       | `processes:read` e `processes:update` | o da abertura do processo | atividade sem borda: só o botão "Adicionar evento de borda" no painel | marca de problema no bloco   |
| Propriedades do evento de borda: gatilhos (adicionar e remover), data, duração e ciclo, condição (`FE/properties/condition-builder.tsx`), interrompe (travado em erro), exige todos | `/processos`, painel de propriedades                       | `processes:update`                    | sem pedido próprio        | "Nenhum gatilho: escolha o tipo do evento", com a ação                | texto da validação no campo  |
| Simulação: vencer cada borda de tempo, entregar mensagem e sinal, registrar erro; a condição dispara sozinha                                                                        | `/processos`, diálogo de simulação                         | `processes:read`                      | o da simulação            | sem borda na etapa, a seção não aparece                               | recusa com o texto do código |
| Execução: bordas armadas no passo, com vencimento e repetições; borda disparada no diagrama e na linha do tempo                                                                     | `/processos/execucao`, Execuções                           | `executions:read`                     | o da tela                 | sem borda armada, a seção não aparece                                 | `ErrorState` da tela         |
| Tarefa: registrar exceção (só as da pessoa)                                                                                                                                         | `/processos/tarefas` (Minhas tarefas) e o cartão no quadro | `tasks:complete`                      | o do diálogo              | sem exceção, a opção não aparece                                      | recusa do `task` no diálogo  |

Caixa de marcação usa o `CheckField` (`AGENTS.md` do painel), com texto em PT-BR e rótulos acessíveis.

### 4.11 Observabilidade

O que cada coisa nova da parte precisa mostrar quando roda. Valem as [regras das linhas e das medidas](./01-mensagens-sinais-erros.md#regras-das-linhas-e-das-medidas-valem-para-as-partes-1-a-5) da seção 4.11 da parte 1, e as mesmas fontes: o guia `docs/guides/observabilidade-de-recurso-novo.md`, os ADRs 0051, 0052, 0055 e 0056 e o código citado. O que a borda recebe de mensagem, sinal, erro e escalação já é registrado pelos caminhos da parte 1; aqui está o que a **borda** acrescenta.

O achado 1 da seção 2.2 (o timer de borda que nunca dispara) é o motivo de medir o disparo: hoje, nada na execução mostra que um prazo desenhado não aconteceu.

#### O que a parte cria, contra o checklist do guia

| O que a parte cria                                                            | Tipo no checklist              | Vem sozinho (mecanismo)                                                                                                                                                                                                  | Tem de ser escrito                                                                                                                                                                                                                                                                                                            | Onde (fatia)                                                                    |
| ----------------------------------------------------------------------------- | ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- |
| Efeito `BoundaryTriggered` e o fato "evento de borda disparado"               | efeito do interpretador e fato | linha do tempo, outbox, registro de mudanças, correlação e `traceparent`; span `RunActivity:` da projeção                                                                                                                | cada elo do efeito ao fato e o texto, com o nome da borda, o gatilho e se interrompeu; no gatilho de tempo, o instante previsto; no "para cada", quantos itens foram cancelados (E18). Tipo proposto: `run.boundary-triggered.v1` (ponto em aberto 1). Na B1, a captura de erro e de escalação aparece pelos fatos da parte 1 | RW, RC, RP, `apps/frontend/backoffice/src/shared/process/timeline-text.ts` (B2) |
| Efeitos `BoundaryTimerArmed` e `BoundaryTimerCarried`                         | efeito do interpretador        | a gravação na transação da projeção                                                                                                                                                                                      | nada em log: é passo a passo. Quem opera vê a borda armada, com o vencimento e as repetições, na ativação                                                                                                                                                                                                                     | RC/domain/model/Activation.java, FE/viewer/run-step-boundaries.tsx (B2)         |
| Timer de borda no Temporal                                                    | timer                          | **nada**, nem no trace nem no log                                                                                                                                                                                        | o fato do disparo e a medida `TimerFireDelay` (proposta); a linha do vencimento que não serviu                                                                                                                                                                                                                                | InterpreterWorkflow.java, RP (B2 e B3)                                          |
| Interrupção de atividade automática em curso                                  | workflow e atividade           | span da atividade; `activity_failed` ou `activity_completed` no `activity-worker`                                                                                                                                        | o fato e a linha `WARN` de que o efeito pode ter ocorrido (E17), a mesma da F4 da parte 1, para todo gatilho                                                                                                                                                                                                                  | InterpreterWorkflow.java (B1 e B2)                                              |
| Interrupção com execução filha                                                | execução filha                 | fato da filha retirada; span `SignalExternalWorkflow:`                                                                                                                                                                   | nada novo: a política `cancel` ou `let-finish` (E16) já tem o fato e o texto                                                                                                                                                                                                                                                  | InterpreterWorkflow.java (B1)                                                   |
| Ciclo e `continueAsNew`                                                       | workflow                       | span `StartContinueAsNewWorkflow:`, lido na biblioteca (`SpanOperationType` do `temporal-opentracing` 1.42.0; não está entre os silenciados de RW/adapters/out/engine/WorkflowTracing.java:32), sem teste no repositório | a linha de cada continuação; a do incidente perto do teto; o teste de que a execução continuada segue no mesmo trace                                                                                                                                                                                                          | InterpreterWorkflow.java (B3)                                                   |
| Condição de borda                                                             | efeito do interpretador        | nada: a avaliação é da lib pura                                                                                                                                                                                          | o fato, quando dispara; a linha `WARN` do limite de passos automáticos. A avaliação que dá falso não tem linha                                                                                                                                                                                                                | InterpreterWorkflow.java (B6)                                                   |
| Gatilhos guardados do Parallel Multiple                                       | efeito do interpretador        | nada                                                                                                                                                                                                                     | a linha do gatilho que chega e ainda não basta, a do repetido e a do erro guardado com a etapa suspensa                                                                                                                                                                                                                       | InterpreterWorkflow.java (B7)                                                   |
| Estados `Completing`, `Failing` e `Terminating`                               | fato de domínio                | o que vale para a projeção                                                                                                                                                                                               | o texto de cada estado e da entrada nova na linha do tempo                                                                                                                                                                                                                                                                    | RC, FE/execucao/run-texts.ts (B8)                                               |
| Marcadores `bpmn-boundar*` e as oito histórias novas                          | workflow                       | o replay de cada uma com os interceptors, quando está na segunda lista                                                                                                                                                   | cada história nas duas listas                                                                                                                                                                                                                                                                                                 | `apps/backend/run/worker/src/test` (B1 a B8)                                    |
| Definições de timer e de condição, `parallelMultiple`, validação              | erro novo                      | `request_completed` das rotas do `process`                                                                                                                                                                               | o texto de cada código novo; recusa de regra não é logada (lacuna 12 do guia)                                                                                                                                                                                                                                                 | PC, FE (B1 a B9)                                                                |
| Telas: propriedades, simulação, bordas armadas na execução, exceção da pessoa | tela                           | o pedido, a partir do BFF; nenhuma rota nova                                                                                                                                                                             | texto do fato e dos códigos; estado de falha                                                                                                                                                                                                                                                                                  | FE (B1 a B9)                                                                    |

#### Recusas, descartes e decisões que levam linha de log

Todas saem do workflow, com `run` e `operationId` no texto.

| Caso, com a decisão do desenho                                                                                          | Nível  | Campos da linha, além de `run` e `operationId`                                                              | Fatia  |
| ----------------------------------------------------------------------------------------------------------------------- | ------ | ----------------------------------------------------------------------------------------------------------- | ------ |
| Atividade automática cancelada com o efeito possível (E17)                                                              | `WARN` | etapa, ativação, borda, gatilho, atividade                                                                  | B1, B2 |
| Vencimento que chega depois de a atividade sair                                                                         | `INFO` | etapa, ficha, borda                                                                                         | B2     |
| `timeDate` já passado ao armar: dispara em seguida (E11)                                                                | `INFO` | etapa, borda, instante previsto                                                                             | B2     |
| Vencimento, mensagem, sinal, erro ou escalação que o interpretador recusa na borda                                      | `WARN` | etapa, ficha, borda, gatilho, motivo da recusa                                                              | B1     |
| Execução continuada num histórico novo (E13)                                                                            | `INFO` | eventos do histórico que se fecha, número da continuação                                                    | B3     |
| Histórico pede a continuação e não há ponto seguro                                                                      | `INFO` | eventos do histórico, o que impede (filha, atividade ou atualização); uma linha por espera, e não por passo | B3     |
| Incidente perto do teto do histórico, sem ponto seguro (E13, opção C)                                                   | `WARN` | ativação, origem, eventos do histórico                                                                      | B3     |
| Condição que se alimenta e bate no limite de passos automáticos (risco 3; `AUTOMATIC_STEP_LIMIT`, PG/RunSettle.java:17) | `WARN` | etapa, borda, limite                                                                                        | B6     |
| Gatilho do Parallel Multiple que chega e ainda não basta                                                                | `INFO` | etapa, borda, gatilho, quantos faltam                                                                       | B7     |
| Gatilho repetido, que conta uma vez (E20)                                                                               | `INFO` | etapa, borda, gatilho                                                                                       | B7     |
| Erro guardado, com a etapa suspensa à espera dos outros gatilhos (E21)                                                  | `WARN` | etapa, borda, código do erro, quantos faltam                                                                | B7     |

Sem linha nova, e por quê:

- **Borda que dispara**: é fato na linha do tempo, com o gatilho.
- **Relógio que não reinicia** na reatribuição, na retentativa e na pausa (E09) e **migração** que leva os instantes (E28): o vencimento da borda armada continua o mesmo na tela.
- **Vencimento durante a pausa**: a borda dispara e o que ela abre fica no portão; a linha do tempo já mostra a pausa.
- **Versão antiga**, em que a borda de tempo não dispara (E25): a ativação não mostra borda armada. É assim que se distingue "não venceu" de "esta versão não dispara".
- **Mensagem e sinal que chegam com a borda já fechada**: são as linhas da parte 1 (`not_waiting` e "não escuta mais").

#### Medidas

| Medida                                             | Situação                                                         | Unidade e valor                                                                                                                                                                                   | Quando conta                                                                           | Propriedades                                                             | Onde (fatia)                                                           |
| -------------------------------------------------- | ---------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ | ---------------------------------------------------------------------- |
| `TimerFireDelay`                                   | proposta; as partes 3 e 4 a reusam                               | `Milliseconds`: do instante em que o timer devia disparar até disparar. Com a data já passada ao armar (E11), conta do instante em que foi armado, para um prazo antigo não virar um atraso falso | a cada disparo, inclusive em cada ocorrência do ciclo, na gravação do fato             | `timerKind` (`boundary` nesta parte; `start` na 3 e `intermediate` na 4) | `RP/DynamoRuns.java`, no molde da `RunTransitions` (B2; o ciclo na B3) |
| `BoundaryTriggered`                                | proposta, no padrão da parte 1 (uma contagem por fato de evento) | `Count`: 1 por disparo                                                                                                                                                                            | na gravação do fato da borda                                                           | `trigger` e `interrupting`                                               | `run-persistence` (B2; mensagem na B5, condição na B6, múltiplo na B7) |
| `ErrorCaught`, `EscalationCaught` e `SignalCaught` | da parte 1; nada a fazer                                         | as de lá                                                                                                                                                                                          | a captura na borda já conta por elas, e não em `BoundaryTriggered` (ponto em aberto 1) | as de lá                                                                 | `run-persistence` (B1, B4 e B5)                                        |
| `MessageDeliveries` e `SignalBroadcastReach`       | da parte 1; nada a fazer                                         | as de lá                                                                                                                                                                                          | a borda é uma espera como as outras e já conta                                         | as de lá                                                                 | rotas do `run-worker` (B5)                                             |

#### Rastro

- O disparo do timer não abre span. O que ele causa (a projeção, a tarefa, a atividade) fica no trace do **início** da execução (ADR 0056); quem liga é o `runId`.
- No `continueAsNew`, o identificador do workflow continua sendo o `runId`; muda o `RunId` do Temporal, que é outro id nas linhas do SDK. A B3 prova que as atividades da execução continuada ficam no mesmo trace.
- Num ciclo sem fim, o mesmo trace recebe os spans de cada ocorrência enquanto a execução viver. A pilha local guarda pouco (o Loki, 24 h; o Tempo perde os traces com a tarefa), e a história completa está na linha do tempo.

#### O que não vai para log nem para medida

Os dados capturados pela borda (`dataOutputAssociations`), os valores que a condição leu e o resultado da expressão de tempo, salvo o instante; o texto da condição e da expressão, que pode trazer valor de negócio. Vão o id e o nome da borda, o gatilho, o código e as contagens.

#### Painel local

Quadros novos no painel "Execução", da parte 1, sem alarme (M1): atraso dos disparos por `timerKind` (B2), com a contagem de disparos ao lado, que mostra se os timers estão disparando; bordas disparadas por gatilho (B2). Os `WARN` já aparecem no quadro da parte 1.

#### Como conferir na pilha local, no fechamento

| Processo de prova                                                                   | O que conferir                                                                                                                                                |
| ----------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Timer de borda por duração em tarefa, atividade, subprocesso, chamada e "para cada" | borda armada na tela, com o vencimento; fato com texto ao disparar; uma linha de `TimerFireDelay` por disparo; `temporal-cli.sh workflow show` mostra o timer |
| Timer por data já passada, e atividade que termina antes do prazo                   | linha `INFO` do instante previsto, com `TimerFireDelay` pequeno; nenhum disparo no segundo                                                                    |
| Ciclo com três repetições e intervalo curto, sem interromper                        | três fatos e três medidas; com o limite do histórico reduzido em teste, a linha da continuação e os spans no mesmo trace                                      |
| Erro, escalação, mensagem e sinal na borda, interrompendo ou não                    | fato com o gatilho certo; linhas e medidas da parte 1; o `WARN` do efeito possível quando interrompe atividade automática                                     |
| Condição que passa a verdadeira, e a que se alimenta                                | um fato na primeira; na segunda, o `WARN` do limite de passos                                                                                                 |
| Parallel Multiple com gatilho repetido e com erro                                   | linhas do que falta e da repetição; `WARN` da etapa suspensa                                                                                                  |

Em todos, `{service_name="run-worker"} |= "<runId>"` mostra a história das recusas, e a busca por um valor dos dados não devolve nada.

#### Pontos em aberto de observabilidade

1. **O tipo do fato "evento de borda disparado"** (B2, pela lista de arquivos): a seção 4.6 o cita sem nome. Proposta: `run.boundary-triggered.v1`, com borda, gatilho, se interrompeu e, no tempo, o instante previsto. Falta dizer também se ele convive com os fatos de captura da parte 1 (erro, escalação e sinal): os dois juntos mostram o mesmo disparo duas vezes na linha do tempo.
2. **Expressão que falha** ao armar o timer ou ao avaliar a condição (B2 e B6): o desenho não diz se abre incidente, recusa o avanço ou ignora. A linha e o nível dependem disso.
3. **Código e origem do incidente do histórico longo** (B3): a E13 o prevê sem nome.
4. **O que o `activity-worker` escreve quando a tentativa é cancelada** (B1 e B2): a seção 7 já diz que o repasse do cancelamento em Go não foi lido. Falta saber se a linha sai como `activity_failed` e com que `code`.
5. **Cartão filho de etapa delegada interrompida** (B1): o caminho no `board` não foi seguido (seção 7), e por isso não se sabe o que ele registra.
6. **Onde a pessoa vê os gatilhos já recebidos de um Parallel Multiple** (B7): eles ficam no estado do interpretador, e a tela não os cita. Sem isso, só o log diz o que falta.

## 5. Fatias

Cada fatia é uma sub-issue de #157 e um PR (até 100 commits), com o comportamento do catálogo à tela. Ordem: B1, B2, B3; B4, B5 e B6 depois de B1 (mexem no mesmo workflow, então em sequência); B7; B8 e B9 quando as partes 11 e 13 entrarem.

Nos arquivos, "(novo)" é o que a fatia cria, e "(da F1)" ou "(da B2)" é o que uma fatia anterior cria; o restante existe em `8adf06af9`.

### B1. Evento de borda em qualquer atividade, na borda inteira, com as regras de cancelActivity

- **Objetivo:** Toda atividade aceita eventos de borda, em qualquer ponto da borda e com saída em qualquer direção; as regras de cancelActivity por gatilho valem na publicação; interromper tira a atividade, o que está dentro, os itens do "para cada" e a execução filha; sem interromper, abre um caminho paralelo. O gatilho real desta fatia é o erro da F1 (inclusive em envio e tarefa automatizada) e a escalação da F2.
- **Depende de:** F1 e F2 (parte 1).
- **Estimativa:** 13.
- **Requisitos (27: 19 parciais, 8 atendidos):** 01:01-603, 01:01-641, 01:01-642, 07:07-016, 10:10-145, 10:10-190, 10:10-193, 10:10-265, 10:10-266, 10:10-267, 10:10-269, 10:10-279, 10:10-322, 10:10-323, 10:10-324, 11:11-063, 11:11-100, 11:11-101, 11:11-102, 11:11-103, 11:11-104, 11:11-105, 11:11-106, 11:11-107, 11:11-109, 11:11-112, 11:11-124.
- **Ordem dentro da fatia:** Catálogo e validação; interpretador e casos; worker; painel (posição na borda e notação); e2e.
- **Casos da suíte de conformidade (11):** 01:01-603, 01:01-642, 10:10-145, 10:10-267, 10:10-322, 10:10-323, 10:10-324, 11:11-100, 11:11-103, 11:11-106, 11:11-109. 10:10-324 já tem caso (`EventCases`); os outros dez são novos.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java, PG/NodeType.java, PG/RunActions.java, PG/RunCollections.java, PG/RunCompiler.java, PG/RunStep.java, PG/RunStepStates.java.
  - Validação: PC/domain/model/NodeRules.java, PC/domain/model/EventRules.java (da F1), PC/domain/model/GraphValidator.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-boundaries); histories/boundaries.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml.
  - Painel: FE/model/composite.ts, FE/model/block-specs.ts, FE/model/block-notation.ts, FE/model/conversion.ts, FE/model/exceptions.ts, FE/model/ports.ts, FE/nodes/event-node.tsx, FE/properties/block-actions.tsx, FE/process-canvas.tsx, FE/process-graph.ts, FE/structure-commands.ts, FS/scss/_custom.scss.
  - E2E: E2E/process-boundary-events.spec.ts (novo), E2E/support/process-editor-screen.ts, E2E/support/execution/run-flow.ts.
  - Documentação: ADR novo "Eventos de borda"; docs/guides/backoffice-api.md se a API mudar.
  - Observabilidade: linhas `WARN` da recusa do interpretador na borda e do efeito possível em RW/adapters/in/engine/InterpreterWorkflow.java; `boundaries.json` nas duas listas de replay. O disparo por erro e por escalação aparece pelos fatos de captura da parte 1. Nenhuma medida nova.
- **Critério de aceite de observabilidade:**
  - A captura na borda aparece na linha do tempo com o nome da borda e se interrompeu, e o que ela retira (a atividade, o que está dentro, os itens do "para cada" e a filha) aparece pelos fatos de retirada que já existem, provado por teste.
  - A borda que interrompe atividade automática em curso escreve `WARN` com `run`, `operationId`, etapa, ativação, borda e atividade, e deixa na linha do tempo que o efeito pode ter ocorrido.
  - O gatilho recusado pelo interpretador escreve `WARN` com o motivo, provado por teste.
  - `boundaries.json` está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`.
  - Cada código novo de validação tem texto no painel.

### B2. Timer de borda por data e por duração, interrompendo ou não

- **Objetivo:** O timer de borda dispara de verdade, por data ou por duração (literal ou calculada), interrompendo ou não, em tarefa de pessoa, atividade automática, subprocesso, chamada e "para cada"; sobrevive a reatribuição, pausa e migração; a tarefa deixa de oferecer à pessoa o que é do relógio.
- **Depende de:** B1; F4 (parte 1).
- **Estimativa:** 13.
- **Requisitos (13: 9 parciais, 4 atendidos):** 01:01-208, 01:01-209, 01:01-210, 01:01-211, 01:01-212, 01:01-213, 01:01-214, 01:01-215, 01:01-216, 01:01-217, 01:01-218, 07:07-220, 10:10-271.
- **Ordem dentro da fatia:** Definição e validação; efeitos e semântica; worker e equivalência com a simulação; projeção e OpenAPI; telas; e2e.
- **Casos da suíte de conformidade (1):** 07:07-220. 07:07-220 é o do índice; entram também casos de timer sob 11:11-103 e 11:11-106, com títulos próprios.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/TimerEventDefinition.java (novo), PG/EventDefinition.java (da F1), PG/NodeField.java, PG/RunCompiler.java, PG/RunEffect.java, PG/RunSignals.java, PG/RunState.java, PG/Semantics.java, PG/ResumeEntry.java; PD/DocumentReader.java, PD/DocumentWriter.java.
  - Validação e simulação: PC/domain/model/EventRules.java (da F1), PA/in/rest/SimulationReader.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java, EffectViews.java, EffectTranslation.java, EffectView.java; RC/domain/model/Activation.java, TimelineEntry.java, RunMigrationAnalyzer.java; RP/RunParts.java, RP/TimelineItem.java; RA/in/rest/RunResponse.java, RunTimelineResponse.java; histories/boundary-timers.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml, apps/backend/run/openapi/openapi.yaml, CT/schemas/task.dispatched.v1.json.
  - Painel: FE/properties/event-fields.tsx, FE/properties/time-inputs.tsx, FE/model/draft-legacy.ts, FE/model/draft-reading.ts, FE/simulation-answers.ts, FE/simulation-step.tsx, FE/viewer/run-step-boundaries.tsx (novo), FE/viewer/step-details.ts, FE/execucao/run-diagram.tsx, FE/execucao/run-wait-marks.ts, FE/execucao/run-texts.ts, FS/shared/process/task-decision-dialog.tsx.
  - E2E: E2E/process-boundary-timer.spec.ts (novo), E2E/support/execution/task-opening.ts, E2E/support/execution/waits.ts, E2E/support/run-service/run-handlers.ts.
  - Observabilidade: fato do disparo (`run.boundary-triggered.v1`, proposta) em RC/domain/model/RunFact.java e RP/EventBodies.java, com o texto em `shared/process`; linhas do vencimento tardio e da data já passada em RW/adapters/in/engine/InterpreterWorkflow.java; medidas `TimerFireDelay` e `BoundaryTriggered` (propostas) em `MetricLines.java`, emitidas em `packages/run-persistence` na gravação do fato; quadros delas no painel "Execução"; `boundary-timers.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - Cada disparo por tempo conta uma vez em `TimerFireDelay`, com `timerKind` igual a `boundary`, e a data já passada ao armar não vira atraso falso, provado por teste no molde de `DynamoRunsMetricTest`.
  - Cada borda disparada conta uma vez em `BoundaryTriggered`, com `trigger` e `interrupting`, provado por teste.
  - O vencimento que chega depois de a atividade sair e a data já passada ao armar escrevem `INFO` com `run`, `operationId`, etapa e borda, provado por teste.
  - A borda armada aparece na ativação com o vencimento, e o mesmo instante continua depois de reatribuir, pausar e migrar.
  - O disparo da borda grava um fato com borda, gatilho, se interrompeu e o instante previsto, com texto na linha do tempo e, no "para cada", a quantidade de itens cancelados.
  - `boundary-timers.json` está nas duas listas de replay; o painel mostra o atraso e a contagem de disparos.
  - A expressão de tempo que falha tem comportamento decidido (ponto em aberto 2 da seção 4.11) e linha com a etapa e a borda, sem o valor.

### B3. Timer de borda cíclico e histórico longo do workflow

- **Objetivo:** `timeCycle` dispara a cada ocorrência, com ou sem número de repetições, e a execução com ciclo longo continua dentro do limite do histórico do Temporal. O cálculo do ciclo (`TimerCycle`) é o mesmo da parte 3, e quem entrar primeiro o cria.
- **Depende de:** B2.
- **Estimativa:** 13.
- **Requisitos (1: 1 parcial):** 10:10-235.
- **Ordem dentro da fatia:** Definição do ciclo; repetições no interpretador; `continueAsNew` no worker, com replay; telas; e2e.
- **Casos da suíte de conformidade (0):** nenhum do índice. Entram casos de ciclo sob 11:11-106, com títulos próprios.
- **Arquivos por camada:**
  - Interpretador: PG/TimerEventDefinition.java (da B2), PG/RunState.java.
  - Validação: PC/domain/model/EventRules.java (da F1).
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java, RunWorkflow.java, RunInput.java; histories/boundary-cycles.json.
  - Cálculo do ciclo: PG/TimerCycle.java (novo).
  - Painel: FE/properties/event-fields.tsx (construtor do ciclo), FE/viewer/run-step-boundaries.tsx (da B2).
  - E2E: E2E/process-boundary-timer.spec.ts (da B2).
  - Documentação: revisão do ADR 0029 (continueAsNew).
  - Observabilidade: linha de cada continuação do histórico, linha da espera por ponto seguro e `WARN` do incidente perto do teto em RW/adapters/in/engine/InterpreterWorkflow.java; `TimerFireDelay` a cada ocorrência; asserção do trace na continuação em `WorkflowTracingReplayTest`; `boundary-cycles.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - Cada continuação escreve `INFO` com `run`, `operationId`, os eventos do histórico que se fecha e o número da continuação, provado por teste.
  - Um teste prova que as atividades da execução continuada ficam no mesmo trace do início, ou a lacuna fica escrita na issue e no ADR 0056.
  - O incidente perto do teto escreve `WARN` com origem e código estáveis e tem texto na tela; a espera por ponto seguro escreve uma linha só, e não uma por passo.
  - Cada ocorrência do ciclo grava o fato com o número dela e conta uma vez em `TimerFireDelay`.
  - `boundary-cycles.json` está nas duas listas de replay.

### B4. Erro e escalação na borda: correspondência por código e dados capturados

- **Objetivo:** Erro e escalação capturados na borda pelo código (D09), com a borda sem referência ou sem código pegando qualquer um; os dados do Error saem pelo Data Output da borda (`dataOutputAssociations`); erro só interrompe e escalação tem os dois modos, em toda atividade.
- **Depende de:** B1; F1 e F2 (parte 1).
- **Estimativa:** 8.
- **Requisitos (31: 15 ausentes, 9 parciais, 7 atendidos):** 01:01-219, 01:01-220, 01:01-221, 01:01-222, 01:01-223, 01:01-228, 01:01-229, 01:01-230, 01:01-231, 01:01-232, 01:01-233, 01:01-405, 01:01-406, 01:01-407, 01:01-408, 01:01-409, 01:01-410, 01:01-411, 01:01-586, 02:02-144, 02:02-145, 02:02-146, 02:02-155, 02:02-156, 02:02-157, 10:10-238, 10:10-239, 10:10-242, 10:10-244, 10:10-272, 10:10-273.
- **Ordem dentro da fatia:** Correspondência por código e saída de dados no interpretador; validação; telas; e2e.
- **Casos da suíte de conformidade (6):** 02:02-145, 02:02-146, 02:02-156, 02:02-157, 10:10-239, 10:10-244. O mecanismo de lançamento e captura vem da F1 e da F2; aqui fecham a correspondência, a saída de dados e a borda em toda atividade.
- **Arquivos por camada:**
  - Interpretador: PG/RunActions.java, PG/RunOutputs.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/EventRules.java (da F1).
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java, RP/EventBodies.java; histories/boundary-errors.json.
  - Painel: FE/properties/event-fields.tsx, FE/properties/data-mappings-editor.tsx, FE/nodes/event-node.tsx, FE/viewer/step-details.ts.
  - E2E: E2E/process-boundary-errors.spec.ts (novo).
  - Observabilidade: nenhuma linha nem medida nova: o erro e a escalação capturados são fatos da parte 1, e o texto da captura mostra a borda e o código. `boundary-errors.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - A captura mostra na linha do tempo o código que casou, ou que a borda pega qualquer um, com texto.
  - Um teste prova que os dados do erro que saem pela borda não aparecem em linha de log.
  - `boundary-errors.json` está nas duas listas de replay.

### B5. Mensagem e sinal na borda, interrompendo ou não

- **Objetivo:** Mensagem e sinal chegam à borda da atividade enquanto ela está ativa, interrompendo ou não, com os dados saindo pelo Data Output; a inscrição abre e fecha com a atividade.
- **Depende de:** B1; F3 e F4 (parte 1).
- **Estimativa:** 8.
- **Requisitos (27: 27 ausentes):** 01:01-193, 01:01-194, 01:01-195, 01:01-196, 01:01-197, 01:01-198, 01:01-199, 01:01-200, 01:01-201, 01:01-202, 01:01-203, 01:01-250, 01:01-251, 01:01-252, 01:01-253, 01:01-254, 01:01-255, 01:01-256, 01:01-257, 01:01-258, 01:01-259, 01:01-260, 10:10-231, 10:10-254, 10:10-255, 10:10-270, 10:10-277.
- **Ordem dentro da fatia:** Inscrição da borda em toda atividade; disparo sem interromper (repetível); telas; e2e.
- **Casos da suíte de conformidade (1):** 10:10-255. A entrega, a correlação e o cancelamento vêm da parte 1 (F3, F4 e, para chaves, F5).
- **Arquivos por camada:**
  - Interpretador: PG/RunSignals.java, PG/RunEffect.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/EventRules.java (da F1).
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java; RP/RunParts.java; histories/boundary-messages.json.
  - Painel: FE/properties/event-fields.tsx, FE/nodes/event-node.tsx, FE/model/block-notation.ts, FE/viewer/run-step-signals.tsx.
  - E2E: E2E/process-boundary-messages.spec.ts (novo).
  - Observabilidade: nenhuma linha nem medida nova: a borda é uma espera da parte 1, com a linha do resultado, `MessageDeliveries` e `SignalBroadcastReach`. `boundary-messages.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - Um teste prova que a mensagem e o sinal que chegam à borda contam em `MessageDeliveries` e `SignalBroadcastReach` como as outras esperas, e que a borda de mensagem conta em `BoundaryTriggered`.
  - A mensagem ou o sinal que chega com a atividade já concluída cai nas linhas da parte 1 (`not_waiting` e "não escuta mais"), provado por teste.
  - O fato do disparo mostra o nome da mensagem ou do sinal, sem a carga.
  - `boundary-messages.json` está nas duas listas de replay.

### B6. Evento de borda condicional

- **Objetivo:** A borda condicional dispara quando a condição sobre os dados do processo passa a ser verdadeira, interrompendo ou não.
- **Depende de:** B1; F1 (parte 1).
- **Estimativa:** 13.
- **Requisitos (11: 11 ausentes):** 01:01-269, 01:01-270, 01:01-271, 01:01-272, 01:01-273, 01:01-274, 01:01-275, 01:01-276, 01:01-277, 10:10-251, 10:10-276.
- **Ordem dentro da fatia:** Definição e validação; avaliação no interpretador; worker; telas; e2e.
- **Casos da suíte de conformidade (0):** nenhum do índice. Entram casos condicionais sob 11:11-106 e 10:10-322, com títulos próprios.
- **Arquivos por camada:**
  - Interpretador: PG/ConditionalEventDefinition.java (novo), PG/RunBoundaries.java (novo), PG/RunSettle.java, PG/RunState.java, PG/RunCompiler.java, PG/RunExpressions.java; PD/DocumentReader.java, PD/DocumentWriter.java.
  - Validação: PC/domain/model/EventRules.java (da F1), PC/domain/model/DataRules.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java; histories/boundary-conditions.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml, apps/backend/run/openapi/openapi.yaml.
  - Painel: FE/properties/event-fields.tsx, FE/properties/condition-builder.tsx, FE/model/block-notation.ts, FE/viewer/run-step-boundaries.tsx (da B2).
  - E2E: E2E/process-boundary-conditions.spec.ts (novo).
  - Observabilidade: linha `WARN` do limite de passos automáticos em RW/adapters/in/engine/InterpreterWorkflow.java, com a etapa e a borda; `conditional` em `BoundaryTriggered`; `boundary-conditions.json` nas duas listas de replay. A avaliação que dá falso não tem linha.
- **Critério de aceite de observabilidade:**
  - A condição que se alimenta e passa do limite escreve `WARN` com `run`, `operationId`, etapa, borda e limite, provado por teste.
  - A condição que falha ao ser avaliada tem comportamento decidido (ponto em aberto 2 da seção 4.11) e linha com a etapa e a borda, sem os valores lidos nem o texto da condição.
  - O disparo pela condição grava o fato da borda (da B2), com o gatilho `conditional` e texto, e conta em `BoundaryTriggered`.
  - `boundary-conditions.json` está nas duas listas de replay.

### B7. Multiple e Parallel Multiple na borda

- **Objetivo:** Um evento de borda leva vários gatilhos: Multiple dispara com qualquer um, Parallel Multiple só com todos.
- **Depende de:** B2, B3, B4, B5 e B6.
- **Estimativa:** 8.
- **Requisitos (10: 6 ausentes, 4 parciais):** 10:10-258, 10:10-261, 10:10-264, 10:10-278, 11:11-058, 11:11-069, 11:11-070, 11:11-113, 11:11-117, 11:11-121.
- **Ordem dentro da fatia:** Catálogo e validação; marcas no estado; worker; telas; e2e.
- **Casos da suíte de conformidade (2):** 11:11-058, 11:11-069. Fecha também os requisitos que enumeram todos os gatilhos (11:11-113, 117 e 121) e a herança de CatchEvent (10:10-264).
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeField.java, PG/NodeTypes.java, PG/RunBoundaries.java (da B6), PG/RunState.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/EventRules.java (da F1).
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java; histories/boundary-multiple.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml.
  - Painel: FE/properties/event-fields.tsx (lista de gatilhos), FE/model/block-notation.ts (marcadores de vários gatilhos), FE/nodes/event-node.tsx, FE/simulation-step.tsx.
  - E2E: E2E/process-boundary-multiple.spec.ts (novo).
  - Observabilidade: linhas do gatilho que ainda não basta, do repetido e do erro guardado com a etapa suspensa em RW/adapters/in/engine/InterpreterWorkflow.java; `boundary-multiple.json` nas duas listas de replay. Nenhuma medida nova.
- **Critério de aceite de observabilidade:**
  - O gatilho que chega sem completar o conjunto escreve `INFO` com etapa, borda, gatilho e quantos faltam; o repetido escreve `INFO`; os dois provados por teste.
  - O erro guardado com a etapa suspensa escreve `WARN` com o código e quantos gatilhos faltam, e a etapa aparece suspensa na tela.
  - O fato da borda (da B2) diz qual gatilho completou o conjunto.
  - `boundary-multiple.json` está nas duas listas de replay.

### B8. Fecho com o subprocesso de evento: Completing, Failing, Terminating e término aninhado

- **Objetivo:** Com o subprocesso de evento da parte 11: a atividade espera em Completing os handlers não interruptivos, passa por Failing ou Terminating na interrupção, termina o que está dentro, preserva o contexto de dados até o handler acabar, e o erro roda o handler interno antes de seguir a borda.
- **Depende de:** B1; parte 11 (subprocesso de evento).
- **Estimativa:** 5.
- **Requisitos (6: 2 ausentes, 4 parciais):** 07:07-219, 07:07-221, 07:07-222, 07:07-223, 11:11-118, 11:11-119.
- **Ordem dentro da fatia:** Estados da atividade no interpretador; projeção; telas; e2e.
- **Casos da suíte de conformidade (6):** 07:07-219, 07:07-221, 07:07-222, 07:07-223, 11:11-118, 11:11-119. Todos dependem do subprocesso de evento existir.
- **Arquivos por camada:**
  - Interpretador: PG/RunSettle.java, PG/RunActions.java, PG/RunState.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java; RC/domain/model/Activation.java, TimelineEntry.java; RP/RunParts.java; histories/boundary-event-subprocess.json.
  - Contratos: apps/backend/run/openapi/openapi.yaml.
  - Painel: FE/execucao/run-step-states.ts, FE/execucao/run-texts.ts, FE/viewer/step-details.ts.
  - E2E: E2E/process-boundary-events.spec.ts (da B1).
  - Observabilidade: texto dos estados `Completing`, `Failing` e `Terminating` e da entrada nova na linha do tempo em FE/execucao/run-texts.ts e `shared/process`; `boundary-event-subprocess.json` nas duas listas de replay. Nenhuma linha de log nem medida nova: a passagem de estado é fato.
- **Critério de aceite de observabilidade:**
  - Cada estado novo e cada entrada nova da linha do tempo tem texto, com teste.
  - A atividade que espera um handler em `Completing` diz na tela o que ela espera.
  - `boundary-event-subprocess.json` está nas duas listas de replay.

### B9. Fecho com compensação e cancelamento na borda

- **Objetivo:** Com a compensação e a transação da parte 13: a borda de Compensation (sem `cancelActivity`) e a de Cancel (só em transação, sempre interruptiva) entram na regra única do evento de borda e nas telas.
- **Depende de:** B1; parte 13.
- **Estimativa:** 3.
- **Requisitos (3: 3 parciais):** 10:10-189, 10:10-268, 10:10-280.
- **Ordem dentro da fatia:** Regras da Table 10.92 para os dois gatilhos; telas; e2e.
- **Casos da suíte de conformidade (0):** nenhum do índice. O comportamento de compensar e cancelar é da parte 13; aqui fecha a regra do evento de borda.
- **Arquivos por camada:**
  - Validação: PC/domain/model/EventRules.java (da F1).
  - Painel: FE/properties/event-fields.tsx, FE/model/block-notation.ts.
  - E2E: E2E/process-boundary-events.spec.ts (da B1).
  - Observabilidade: nenhuma linha nem medida nova: a fatia muda validação e tela; o registro de compensar e cancelar é da parte 13. Entram os textos dos códigos novos.
- **Critério de aceite de observabilidade:**
  - Cada código novo de validação tem texto no painel, com teste.
  - O disparo da borda de compensação e da de cancelamento usa o fato da borda (da B2), com o gatilho e texto.

## 6. Riscos

1. **Execuções em andamento**: toda mudança no workflow precisa de marcador e de história de replay; um erro aqui quebra execuções vivas.
2. **`continueAsNew` (B3)**: o workflow guarda em memória filhas, incidentes, portão da pausa, marcos estacionados e o que desfazer; pode não haver ponto seguro quando o histórico enche, e a proteção é o incidente de E13.
3. **Condição que se alimenta**: um caminho não interruptivo que muda o dado da condição pode disparar de novo; o limite de passos automáticos recusa o avanço, e o teste precisa forçar o caso.
4. **Versões antigas**: quem publicou borda de tempo espera que dispare e não vai disparar; publicar de novo resolve, e as execuções antigas só mudam por migração, que não cobre todo tipo de etapa (ADR 0049).
5. **Partes em paralelo**: as definições de timer e de condição são também da parte 3, e os números de semântica, catálogo e ADR são o próximo livre na hora do merge; duas partes podem querer o mesmo.
6. **Tamanho**: B2 atravessa catálogo, interpretador, worker, projeção e quatro telas; se passar de 100 commits, divide-se em interromper e não interromper.
7. **Fecho adiado**: B8 e B9 mantêm a issue #157 aberta até as partes 11 e 13.

## 7. O que não foi conferido

- Nada foi executado (sem gradle, nx, tsc, testes nem build): os estados vêm da leitura do código.
- Se o `activity-worker` em Go repassa o cancelamento da atividade à chamada HTTP: não foi lido.
- O que acontece com o cartão filho de uma etapa delegada quando a borda interrompe a atividade: não foi seguido no `board`.
- Como o Worker Versioning `PINNED` (ADR 0029) trata a execução que faz `continueAsNew`: não foi conferido na documentação.
- O construtor de condição do painel serve à condição de borda sem mudança: só o nome do arquivo foi conferido.
- A especificação 2.0.2 não foi obtida (P13-06); as linhas citadas são do texto da 2.0.
- Dos ADRs 0024, 0030, 0032, 0033 e 0048 foi lido só o começo da seção de decisão.
- Os mapas `tmp/bpmn-13/analise/*.json` não foram lidos: a conferência foi direta no código.
- O estado dos requisitos foi conferido por grupo (mesmo elemento e mesmo trecho de código), com a citação de cada um verificada por programa; a coluna "O que falta" do anexo vem da matriz do levantamento, salvo nas três correções.

## Anexo: os 129 requisitos, com estado, citação e fatia

Citação: arquivo, linha e trecho da `main` (`8adf06af9`).

| Requisito | Estado   | Elemento                                                                                   | Citação                                                                                                                                                                                                               | O que falta                                                                                                                                                                                                                                                                                   | Fatia |
| --------- | -------- | ------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----- |
| 01:01-193 | ausente  | Boundary message Intermediate Event (Analytic)                                             | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem: a exceção só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                          | B5    |
| 01:01-194 | ausente  | Boundary message Intermediate Event (Analytic)                                             | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem: a exceção só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                          | B5    |
| 01:01-195 | ausente  | Boundary message Intermediate Event (Analytic)                                             | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem: a exceção só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                          | B5    |
| 01:01-196 | ausente  | Boundary message Intermediate Event (Analytic)                                             | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem: a exceção só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                          | B5    |
| 01:01-197 | ausente  | Boundary message Intermediate Event (Analytic)                                             | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem: a exceção só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                          | B5    |
| 01:01-198 | ausente  | Non-interrupting Boundary message Intermediate Event (cancelActivity=false) (Analytic)     | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem, interruptivo ou não.                                                                                                                                                                                                                                      | B5    |
| 01:01-199 | ausente  | Non-interrupting Boundary message Intermediate Event (cancelActivity=false) (Analytic)     | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem, interruptivo ou não.                                                                                                                                                                                                                                      | B5    |
| 01:01-200 | ausente  | Non-interrupting Boundary message Intermediate Event (cancelActivity=false) (Analytic)     | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem, interruptivo ou não.                                                                                                                                                                                                                                      | B5    |
| 01:01-201 | ausente  | Non-interrupting Boundary message Intermediate Event (cancelActivity=false) (Analytic)     | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem, interruptivo ou não.                                                                                                                                                                                                                                      | B5    |
| 01:01-202 | ausente  | Non-interrupting Boundary message Intermediate Event (cancelActivity=false) (Analytic)     | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem, interruptivo ou não.                                                                                                                                                                                                                                      | B5    |
| 01:01-203 | ausente  | Non-interrupting Boundary message Intermediate Event (cancelActivity=false) (Analytic)     | PG/NodeTypes.java:263 `private static NodeType exception() {`; PC/domain/model/NodeRules.java:63 `issues.addAll(exceptionIssues(graph, node));`                                                                       | Não há evento de borda de mensagem, interruptivo ou não.                                                                                                                                                                                                                                      | B5    |
| 01:01-208 | parcial  | Boundary timer Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | O evento de borda de tempo é desenhado e validado, mas o prazo nunca dispara sozinho na execução.                                                                                                                                                                                             | B2    |
| 01:01-209 | atendido | Boundary timer Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | Nada.                                                                                                                                                                                                                                                                                         | B2    |
| 01:01-210 | atendido | Boundary timer Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | Nada.                                                                                                                                                                                                                                                                                         | B2    |
| 01:01-211 | parcial  | Boundary timer Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | O vínculo é gravado e validado, mas o timer nunca dispara, e o vínculo não tem efeito na execução.                                                                                                                                                                                            | B2    |
| 01:01-212 | parcial  | Boundary timer Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | O evento de borda de tempo é desenhado e validado, mas o prazo nunca dispara sozinho na execução. Só há um prazo fixo, sem data, ciclo nem expressão.                                                                                                                                         | B2    |
| 01:01-213 | parcial  | Non-interrupting Boundary timer Intermediate Event (cancelActivity=false) (Analytic)       | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | O evento de borda de tempo é desenhado e validado, mas o prazo nunca dispara sozinho na execução.                                                                                                                                                                                             | B2    |
| 01:01-214 | atendido | Non-interrupting Boundary timer Intermediate Event (cancelActivity=false) (Analytic)       | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | Nada.                                                                                                                                                                                                                                                                                         | B2    |
| 01:01-215 | atendido | Non-interrupting Boundary timer Intermediate Event (cancelActivity=false) (Analytic)       | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | Nada.                                                                                                                                                                                                                                                                                         | B2    |
| 01:01-216 | parcial  | Non-interrupting Boundary timer Intermediate Event (cancelActivity=false) (Analytic)       | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | O vínculo é gravado e validado, mas o timer nunca dispara, e o vínculo não tem efeito na execução.                                                                                                                                                                                            | B2    |
| 01:01-217 | parcial  | Non-interrupting Boundary timer Intermediate Event (cancelActivity=false) (Analytic)       | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | A marca "Interrompe a atividade" existe e vale no acionamento, mas o timer nunca dispara sozinho.                                                                                                                                                                                             | B2    |
| 01:01-218 | parcial  | Non-interrupting Boundary timer Intermediate Event (cancelActivity=false) (Analytic)       | PG/NodeTypes.java:263 `private static NodeType exception() {`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));`                                   | O evento de borda de tempo é desenhado e validado, mas o prazo nunca dispara sozinho na execução. Só há um prazo fixo, sem data, ciclo nem expressão.                                                                                                                                         | B2    |
| 01:01-219 | parcial  | Boundary error Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | O evento de borda de erro existe, mas é acionado à mão por uma pessoa: a falha da atividade não lança erro tipado, e não há Error, errorRef nem dado do erro.                                                                                                                                 | B4    |
| 01:01-220 | atendido | Boundary error Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | Nada.                                                                                                                                                                                                                                                                                         | B4    |
| 01:01-221 | atendido | Boundary error Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | Nada.                                                                                                                                                                                                                                                                                         | B4    |
| 01:01-222 | atendido | Boundary error Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | Nada.                                                                                                                                                                                                                                                                                         | B4    |
| 01:01-223 | parcial  | Boundary error Intermediate Event (Analytic)                                               | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | O evento de borda de erro existe, mas é acionado à mão por uma pessoa: a falha da atividade não lança erro tipado, e não há Error, errorRef nem dado do erro.                                                                                                                                 | B4    |
| 01:01-228 | ausente  | Non-interrupting Boundary escalation Intermediate Event (cancelActivity=false) (Analytic)  | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há escalação: a borda só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                                              | B4    |
| 01:01-229 | ausente  | Non-interrupting Boundary escalation Intermediate Event (cancelActivity=false) (Analytic)  | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há escalação: a borda só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                                              | B4    |
| 01:01-230 | ausente  | Non-interrupting Boundary escalation Intermediate Event (cancelActivity=false) (Analytic)  | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há escalação: a borda só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                                              | B4    |
| 01:01-231 | ausente  | Non-interrupting Boundary escalation Intermediate Event (cancelActivity=false) (Analytic)  | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há escalação: a borda só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                                              | B4    |
| 01:01-232 | ausente  | Non-interrupting Boundary escalation Intermediate Event (cancelActivity=false) (Analytic)  | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há escalação: a borda só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                                              | B4    |
| 01:01-233 | ausente  | Non-interrupting Boundary escalation Intermediate Event (cancelActivity=false) (Analytic)  | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há escalação: a borda só tem os gatilhos de erro e de tempo.                                                                                                                                                                                                                              | B4    |
| 01:01-250 | ausente  | Boundary signal Intermediate Event (Analytic)                                              | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal.                                                                                                                                                                                                                                                              | B5    |
| 01:01-251 | ausente  | Boundary signal Intermediate Event (Analytic)                                              | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal.                                                                                                                                                                                                                                                              | B5    |
| 01:01-252 | ausente  | Boundary signal Intermediate Event (Analytic)                                              | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal.                                                                                                                                                                                                                                                              | B5    |
| 01:01-253 | ausente  | Boundary signal Intermediate Event (Analytic)                                              | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal.                                                                                                                                                                                                                                                              | B5    |
| 01:01-254 | ausente  | Boundary signal Intermediate Event (Analytic)                                              | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal.                                                                                                                                                                                                                                                              | B5    |
| 01:01-255 | ausente  | Non-interrupting Boundary signal Intermediate Event (cancelActivity=false) (Analytic)      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal, interruptivo ou não.                                                                                                                                                                                                                                         | B5    |
| 01:01-256 | ausente  | Non-interrupting Boundary signal Intermediate Event (cancelActivity=false) (Analytic)      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal, interruptivo ou não.                                                                                                                                                                                                                                         | B5    |
| 01:01-257 | ausente  | Non-interrupting Boundary signal Intermediate Event (cancelActivity=false) (Analytic)      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal, interruptivo ou não.                                                                                                                                                                                                                                         | B5    |
| 01:01-258 | ausente  | Non-interrupting Boundary signal Intermediate Event (cancelActivity=false) (Analytic)      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal, interruptivo ou não.                                                                                                                                                                                                                                         | B5    |
| 01:01-259 | ausente  | Non-interrupting Boundary signal Intermediate Event (cancelActivity=false) (Analytic)      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal, interruptivo ou não.                                                                                                                                                                                                                                         | B5    |
| 01:01-260 | ausente  | Non-interrupting Boundary signal Intermediate Event (cancelActivity=false) (Analytic)      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda de sinal, interruptivo ou não.                                                                                                                                                                                                                                         | B5    |
| 01:01-269 | ausente  | Boundary conditional Intermediate Event (Analytic)                                         | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional.                                                                                                                                                                                                                                                           | B6    |
| 01:01-270 | ausente  | Boundary conditional Intermediate Event (Analytic)                                         | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional.                                                                                                                                                                                                                                                           | B6    |
| 01:01-271 | ausente  | Boundary conditional Intermediate Event (Analytic)                                         | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional.                                                                                                                                                                                                                                                           | B6    |
| 01:01-272 | ausente  | Boundary conditional Intermediate Event (Analytic)                                         | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional.                                                                                                                                                                                                                                                           | B6    |
| 01:01-273 | ausente  | Non-interrupting Boundary conditional Intermediate Event (cancelActivity=false) (Analytic) | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional, interruptivo ou não.                                                                                                                                                                                                                                      | B6    |
| 01:01-274 | ausente  | Non-interrupting Boundary conditional Intermediate Event (cancelActivity=false) (Analytic) | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional, interruptivo ou não.                                                                                                                                                                                                                                      | B6    |
| 01:01-275 | ausente  | Non-interrupting Boundary conditional Intermediate Event (cancelActivity=false) (Analytic) | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional, interruptivo ou não.                                                                                                                                                                                                                                      | B6    |
| 01:01-276 | ausente  | Non-interrupting Boundary conditional Intermediate Event (cancelActivity=false) (Analytic) | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional, interruptivo ou não.                                                                                                                                                                                                                                      | B6    |
| 01:01-277 | ausente  | Non-interrupting Boundary conditional Intermediate Event (cancelActivity=false) (Analytic) | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o docume...`                                                            | Não há evento de borda condicional, interruptivo ou não.                                                                                                                                                                                                                                      | B6    |
| 01:01-405 | parcial  | Boundary error Intermediate Event (Common Executable)                                      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | O evento de borda de erro existe, mas é acionado à mão por uma pessoa: a falha da atividade não lança erro tipado, e não há Error, errorRef nem dado do erro.                                                                                                                                 | B4    |
| 01:01-406 | atendido | Boundary error Intermediate Event (Common Executable)                                      | PG/Node.java:13 `public record Node(String id, NodeKind kind, String label, String laneId,`                                                                                                                           | Nada: é o mesmo `id` de 01:01-220, no mesmo registro `Node`. O comportamento que falta é o de 01:01-405 e 409.                                                                                                                                                                                | B4    |
| 01:01-407 | atendido | Boundary error Intermediate Event (Common Executable)                                      | PG/Node.java:13 `public record Node(String id, NodeKind kind, String label, String laneId,`                                                                                                                           | Nada: é o mesmo `name` (rótulo) de 01:01-221. O comportamento que falta é o de 01:01-405 e 409.                                                                                                                                                                                               | B4    |
| 01:01-408 | atendido | Boundary error Intermediate Event (Common Executable)                                      | PG/Node.java:14 `String parentId, NodeData data) {`                                                                                                                                                                   | Nada no atributo: é o mesmo `attachedToRef` (`parentId`) de 01:01-222. As demais atividades são de 10:10-265 e 10:10-279.                                                                                                                                                                     | B4    |
| 01:01-409 | parcial  | Boundary error Intermediate Event (Common Executable)                                      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | O evento de borda de erro existe, mas é acionado à mão por uma pessoa: a falha da atividade não lança erro tipado, e não há Error, errorRef nem dado do erro.                                                                                                                                 | B4    |
| 01:01-410 | ausente  | Boundary error Intermediate Event (Common Executable)                                      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | O evento não recebe dado do erro.                                                                                                                                                                                                                                                             | B4    |
| 01:01-411 | ausente  | Boundary error Intermediate Event (Common Executable)                                      | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | Não há associação de saída no evento de borda.                                                                                                                                                                                                                                                | B4    |
| 01:01-586 | parcial  | Event Error                                                                                | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | Só há erro de borda acionado à mão; não há início de erro em subprocesso de evento nem fim de erro.                                                                                                                                                                                           | B4    |
| 01:01-603 | parcial  | Eventos não interruptivos                                                                  | FE/nodes/event-node.tsx:35 `data.interrupting === false ? 'non-interrupting' : 'interrupting';`; FE/model/block-notation.ts:204 `// WHY: no BPMN 2.0 o evento de borda de erro sempre interrompe a a...`              | O modo não interruptivo existe no timer de borda, que não dispara, e no erro, onde a especificação não o permite; não há mensagem, sinal, escalação nem condicional.                                                                                                                          | B1    |
| 01:01-641 | parcial  | Exception Flow                                                                             | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`                                                        | O caminho de exceção existe, mas só parte acionado à mão no erro; o de tempo não dispara e faltam os demais eventos.                                                                                                                                                                          | B1    |
| 01:01-642 | parcial  | Exception Flow: ocorrência durante a Activity                                              | PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, raise.excepti...`; RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), null));` | O evento de borda não ocorre sozinho durante a atividade: é acionado por pessoa.                                                                                                                                                                                                              | B1    |
| 02:02-144 | parcial  | BoundaryEvent com trigger Error                                                            | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                            | O evento de borda de erro existe sem campo errorCode e só é acionado pela decisão de uma pessoa na tarefa; falta o errorCode opcional e a captura de um Error lançado.                                                                                                                        | B4    |
| 02:02-145 | parcial  | BoundaryEvent com Error sem errorCode                                                      | TK/HumanTask.java:534 `if (decision.action() == TaskDecision.Action.RAISE) {`; PG/RunActions.java:214 `RunEffect effect = new RunEffect.ExceptionRaised(target.place().ref(),`                                        | Só a decisão "raise" de uma pessoa dispara o evento; falha técnica da atividade vira incidente e nenhum erro o aciona automaticamente, inclusive em tarefa automatizada.                                                                                                                      | B4    |
| 02:02-146 | ausente  | BoundaryEvent com Error com errorCode                                                      | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                            | Falta disparar o evento só quando o errorCode lançado corresponder ao configurado.                                                                                                                                                                                                            | B4    |
| 02:02-155 | ausente  | BoundaryEvent com trigger Escalation                                                       | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                            | Falta o evento de borda de Escalation (interruptivo e não interruptivo), com escalationCode opcional.                                                                                                                                                                                         | B4    |
| 02:02-156 | ausente  | BoundaryEvent com Escalation sem escalationCode                                            | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                            | Falta a captura de qualquer Escalation quando a borda não tem escalationCode.                                                                                                                                                                                                                 | B4    |
| 02:02-157 | ausente  | BoundaryEvent com Escalation com escalationCode                                            | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                            | Falta a captura só da Escalation com escalationCode correspondente.                                                                                                                                                                                                                           | B4    |
| 07:07-016 | parcial  | Activity.boundaryEventRefs                                                                 | PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExceptions()) {`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                    | Só eventos de erro e de tempo, só em tarefa humana, aprovação, tarefa automatizada e subprocesso; o disparo depende de decisão de pessoa; os demais tipos de evento de borda e as demais atividades não existem.                                                                              | B1    |
| 07:07-219 | ausente  | Activity: Completing e Event Handlers não interruptivos                                    | PG/RunStepStates.java:35 `states.put(token.ref(), waiting ? State.WAITING : State.ACTIVE);`; PG/RunStepStates.java:31 `states.put(ref, State.DONE);`                                                                  | A atividade conclui sem esperar handlers não interruptivos e não há Event Sub-Process.                                                                                                                                                                                                        | B8    |
| 07:07-220 | parcial  | Activity: criação de Event Handlers não interruptivos                                      | PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`; TK/HumanTask.java:535 `interrupting = Optional.of(endsStep);`                                                           | O evento não interruptivo pode ser acionado enquanto a etapa está ativa; não há a fase Completing que impede novos handlers.                                                                                                                                                                  | B2    |
| 07:07-221 | parcial  | Activity: interrupção (Failing ou Terminating)                                             | PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`; PG/RunActions.java:256 `\|\| RunRefs.isWithin(item.ref(), token.ref()));`                                                            | A interrupção remove a etapa e o escopo, sem estados Failing ou Terminating e sem Event Sub-Process.                                                                                                                                                                                          | B8    |
| 07:07-222 | parcial  | Activity: término das Activities aninhadas na interrupção                                  | PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`; PG/RunActions.java:256 `\|\| RunRefs.isWithin(item.ref(), token.ref()));`                                                            | O escopo interrompido remove as atividades internas; não há Event Sub-Process não interruptivo para terminar.                                                                                                                                                                                 | B8    |
| 07:07-223 | ausente  | Activity: contexto de dados na interrupção por Event Sub-Process                           | PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`; PG/RunActions.java:256 `\|\| RunRefs.isWithin(item.ref(), token.ref()));`                                                            | Não há Event Sub-Process interruptivo nem preservação e liberação do contexto de dados do escopo.                                                                                                                                                                                             | B8    |
| 10:10-145 | parcial  | Sub-Process interrompido antes da conclusão normal                                         | PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`; PG/RunCompiler.java:167 `boolean attached = candidate.kind() == NodeKind.EXCEPTION`                                                  | O motor remove as fichas internas quando uma exceção interruptiva do subprocesso é acionada, mas os gatilhos (timer, mensagem, erro lançado) não disparam sozinhos.                                                                                                                           | B1    |
| 10:10-189 | parcial  | BoundaryEvent: exceção e compensação                                                       | PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExceptions()) {`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                          | Há evento de borda de erro e de tempo em tarefa humana, aprovação, tarefa automatizada e subprocesso; falta a borda de compensação e das demais Activities.                                                                                                                                   | B9    |
| 10:10-190 | parcial  | BoundaryEvent: posição na borda                                                            | FE/model/composite.ts:159 `parentId: taskId,`                                                                                                                                                                         | O evento nasce numa posição fixa na base da atividade e a saída é sempre por baixo; permitir anexar em qualquer ponto da borda, com fluxos em qualquer direção.                                                                                                                               | B1    |
| 10:10-193 | atendido | BoundaryEvent: somente captura                                                             | PG/NodeTypes.java:264 `return new NodeType(NodeKind.EXCEPTION, NodeCategory.EVENTS,`; PG/NodeTypes.java:265 `InputLimit.NONE, OutputMode.SINGLE, List.of(EXCEPTION_OUTPUT),`                                          | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 10:10-231 | ausente  | BoundaryEvent + MessageEventDefinition                                                     | PG/NodeField.java:59 `EXCEPTION_TRIGGER("exceptionTrigger", FieldType.CHOICE,`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                               | Criar o Message Boundary Event que muda o fluxo para exceção quando a Message chega.                                                                                                                                                                                                          | B5    |
| 10:10-235 | parcial  | BoundaryEvent + TimerEventDefinition                                                       | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeField.java:61 `TIMEOUT("timeout", FieldType.DURATION, "Tempo limite", "tempo limit...`                                | A borda de tempo é modelada com duração, mas o motor não a dispara sozinho (só o acionamento por pessoa); faltam data e hora específica e ciclo.                                                                                                                                              | B3    |
| 10:10-238 | ausente  | BoundaryEvent + EscalationEventDefinition                                                  | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar Escalation (nome e escalationCode), lançamento, propagação ao escopo envolvente e captura, com a tela.                                                                                                                                                                                  | B4    |
| 10:10-239 | ausente  | BoundaryEvent + EscalationEventDefinition: padrão de interrupção                           | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`                                | Criar a borda de Escalation com o padrão não interruptivo, alterável pelo modelador.                                                                                                                                                                                                          | B4    |
| 10:10-242 | atendido | BoundaryEvent + ErrorEventDefinition: somente na borda                                     | PG/NodeTypes.java:265 `InputLimit.NONE, OutputMode.SINGLE, List.of(EXCEPTION_OUTPUT),`; PC/domain/model/ConnectionProblem.java:67 `return Optional.of(NO_INPUT);`                                                     | Nada.                                                                                                                                                                                                                                                                                         | B4    |
| 10:10-244 | parcial  | BoundaryEvent + ErrorEventDefinition: sempre interrompe                                    | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; FE/model/block-notation.ts:204 `// WHY: no BPMN 2.0 o evento de borda de erro sempre interrompe a a...`                | A plataforma oferece erro não interruptivo; a borda de erro tem de ser sempre interruptiva e de contorno sólido.                                                                                                                                                                              | B4    |
| 10:10-251 | ausente  | BoundaryEvent + ConditionalEventDefinition                                                 | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar ConditionalEventDefinition com Expression, avaliação contínua no motor, rearme (falso para verdadeiro) e tela.                                                                                                                                                                          | B6    |
| 10:10-254 | ausente  | BoundaryEvent + SignalEventDefinition                                                      | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela.                                                                                                                                                                         | B5    |
| 10:10-255 | ausente  | BoundaryEvent + SignalEventDefinition: diferença para Error                                | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela. Marcador não preenchido na captura.                                                                                                                                     | B5    |
| 10:10-258 | ausente  | BoundaryEvent Multiple (várias EventDefinitions, parallelMultiple=false)                   | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela.                                                                                                                                                                                  | B7    |
| 10:10-261 | ausente  | BoundaryEvent Parallel Multiple (parallelMultiple=true)                                    | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela. Todos os gatilhos exigidos.                                                                                                                                                      | B7    |
| 10:10-264 | parcial  | BoundaryEvent: herança de CatchEvent                                                       | PG/NodeTypes.java:264 `return new NodeType(NodeKind.EXCEPTION, NodeCategory.EVENTS,`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                               | O evento de borda não herda o modelo CatchEvent (definições, saídas de dados, parallelMultiple).                                                                                                                                                                                              | B7    |
| 10:10-265 | parcial  | BoundaryEvent.attachedTo                                                                   | FE/model/composite.ts:159 `parentId: taskId,`; PG/RunCompiler.java:167 `boolean attached = candidate.kind() == NodeKind.EXCEPTION`                                                                                    | O vínculo com a atividade existe (parentId), mas só para tarefa humana, aprovação, tarefa automatizada e subprocesso.                                                                                                                                                                         | B1    |
| 10:10-266 | atendido | BoundaryEvent.cancelActivity                                                               | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; PG/RunCompiler.java:180 `boolean interrupting = !Boolean.FALSE`                                                        | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 10:10-267 | parcial  | BoundaryEvent.cancelActivity=false: concorrência                                           | PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`; PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`                                         | Sem interromper, a ficha fica e cada acionamento abre um caminho, mas só há acionamento manual de erro/tempo; validar concorrência com os gatilhos reais (mensagem, sinal, timer, condicional).                                                                                               | B1    |
| 10:10-268 | parcial  | BoundaryEvent.cancelActivity: Error e Compensation                                         | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; FE/model/block-notation.ts:217 `return { ...exception, interrupting, adapted: !interrupting };`                        | O atributo é oferecido e executado também em erro (deveria ser sempre true); não há compensação em que ele não se aplica.                                                                                                                                                                     | B9    |
| 10:10-269 | atendido | BoundaryEvent sem EventDefinition: cancelActivity                                          | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/RunCompiler.java:35 `private static final String DEFAULT_TRIGGER = "error";`                                              | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 10:10-270 | ausente  | BoundaryEvent + MessageEventDefinition: cancelActivity                                     | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar a borda de Message com cancelActivity true ou false.                                                                                                                                                                                                                                    | B5    |
| 10:10-271 | parcial  | BoundaryEvent + TimerEventDefinition: cancelActivity                                       | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`                                | A borda de tempo aceita os dois valores, mas o motor não a dispara por tempo, então nenhum dos dois é exercido pelo timer.                                                                                                                                                                    | B2    |
| 10:10-272 | ausente  | BoundaryEvent + EscalationEventDefinition: cancelActivity                                  | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar a borda de Escalation com cancelActivity true ou false.                                                                                                                                                                                                                                 | B4    |
| 10:10-273 | parcial  | BoundaryEvent + ErrorEventDefinition: cancelActivity                                       | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; FE/model/block-notation.ts:217 `return { ...exception, interrupting, adapted: !interrupting };`                        | A borda de erro aceita cancelActivity false; recusar na validação e na tela.                                                                                                                                                                                                                  | B4    |
| 10:10-276 | ausente  | BoundaryEvent + ConditionalEventDefinition: cancelActivity                                 | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar ConditionalEventDefinition com Expression, avaliação contínua no motor, rearme (falso para verdadeiro) e tela. cancelActivity true ou false.                                                                                                                                            | B6    |
| 10:10-277 | ausente  | BoundaryEvent + SignalEventDefinition: cancelActivity                                      | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela. cancelActivity true ou false.                                                                                                                                           | B5    |
| 10:10-278 | ausente  | BoundaryEvent Multiple: cancelActivity                                                     | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | No Multiple, permitir os dois valores só se todos os gatilhos permitirem; senão, interromper.                                                                                                                                                                                                 | B7    |
| 10:10-279 | parcial  | BoundaryEvent: quantidade por Activity                                                     | FE/model/composite.ts:159 `parentId: taskId,`; PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExceptions()) {`                                                              | Várias exceções podem ser presas à mesma atividade, mas tarefa genérica, envio, for-each e demais Activities não aceitam evento de borda.                                                                                                                                                     | B1    |
| 10:10-280 | parcial  | BoundaryEvent: tipos admitidos na borda                                                    | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                                                                                               | Só Error e Timer (este sem disparo por tempo); faltam Message, Escalation, Cancel, Compensation, Conditional, Signal, Multiple e Parallel Multiple.                                                                                                                                           | B9    |
| 10:10-322 | parcial  | BoundaryEvent com cancelActivity: consumo e cancelamento                                   | PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`; PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`                                         | O acionamento interruptivo retira a ficha e as internas; não há consumo de ocorrência de evento real nem cancelamento de instâncias múltiplas (for-each não aceita evento de borda).                                                                                                          | B1    |
| 10:10-323 | parcial  | BoundaryEvent sem cancelActivity                                                           | PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`; PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`                                        | Sem interromper a atividade continua, mas a opção vale também para erro e não há mensagem, sinal ou condicional.                                                                                                                                                                              | B1    |
| 10:10-324 | atendido | BoundaryEvent: saída                                                                       | PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`; PG/RunActions.java:263 `flow.depart(place, way);`                                                                       | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 11:11-058 | ausente  | BoundaryEvent + várias EventDefinitions (Multiple)                                         | PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                            | Borda com várias definições, disparada por qualquer uma.                                                                                                                                                                                                                                      | B7    |
| 11:11-063 | atendido | BoundaryEvent sem EventDefinition                                                          | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/RunCompiler.java:35 `private static final String DEFAULT_TRIGGER = "error";`                                              | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 11:11-069 | ausente  | BoundaryEvent + Parallel Multiple                                                          | PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                            | Borda que só dispara quando todas as definições ocorrerem.                                                                                                                                                                                                                                    | B7    |
| 11:11-070 | ausente  | BoundaryEvent.parallelMultiple                                                             | PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                            | Atributo parallelMultiple na borda.                                                                                                                                                                                                                                                           | B7    |
| 11:11-100 | parcial  | BoundaryEvent: tratamento                                                                  | PG/RunActions.java:203 `static InterpreterResult raise(RunTarget target, String boundaryId,`; PG/RunActions.java:206 `if (waiting \|\| target.step().runsAsChild()) {`                                                | A exceção de borda consome, cancela ou abre um caminho a mais, mas só quando a tarefa decide "raise": não há captura de ocorrências (falha, mensagem, sinal, prazo), o tempo limite da borda nunca é armado e a borda do subprocesso embutido nunca é acionada (não há tarefa que a dispare). | B1    |
| 11:11-101 | parcial  | BoundaryEvent sem cancelamento: tipos permitidos (10.4.6)                                  | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`; PG/RunCompiler.java:180 `boolean interrupting = !Boolean.FALSE`                                                              | A plataforma permite caminho não interruptivo para "error", o que a especificação proíbe (o painel o marca como adaptação), e não tem Message, Signal nem Conditional na borda. Falta a regra por tipo (Error só interrompe).                                                                 | B1    |
| 11:11-102 | atendido | BoundaryEvent.cancelActivity = true                                                        | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; PG/RunCompiler.java:180 `boolean interrupting = !Boolean.FALSE`                                                        | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 11:11-103 | parcial  | BoundaryEvent com cancelActivity=true                                                      | PG/RunActions.java:203 `static InterpreterResult raise(RunTarget target, String boundaryId,`; PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`                            | Interrupção com remoção da ficha e do que está dentro funciona quando a tarefa decide "raise"; não há disparo por falha, prazo ou mensagem, e a borda do subprocesso embutido nunca é acionada.                                                                                               | B1    |
| 11:11-104 | atendido | Exception flow                                                                             | PG/NodeTypes.java:80 `Ports.SINGLE_OUTPUT, PortMeaning.EXCEPTION, null, null);`; PG/RunCompiler.java:187 `targetOf(graph, exception.id(), Ports.SINGLE_OUTPUT));`                                                     | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 11:11-105 | atendido | BoundaryEvent.cancelActivity = false                                                       | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; PG/RunCompiler.java:180 `boolean interrupting = !Boolean.FALSE`                                                        | Nada.                                                                                                                                                                                                                                                                                         | B1    |
| 11:11-106 | parcial  | BoundaryEvent com cancelActivity=false                                                     | PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`; PG/RunActions.java:254 `if (consume) {`                                                                                 | O caminho paralelo sem cancelar a atividade só abre por decisão "raise" da tarefa; falta o disparo por evento (mensagem, sinal, prazo, condição), inclusive repetido.                                                                                                                         | B1    |
| 11:11-107 | parcial  | BoundaryEvent não interrompível: junção com o fluxo principal                              | PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExceptions()) {`; PC/domain/model/FieldRules.java:287 `if (byTimeout && !node.data().has(NodeField.TIMEOUT)) {`              | O caminho não interruptivo pode terminar num Fim próprio, mas a validação não avisa nem impede a junção indevida com o fluxo principal (duas fichas no mesmo trecho ou junção que nunca fecha).                                                                                               | B1    |
| 11:11-109 | parcial  | Boundary handlers: acesso ao contexto                                                      | PG/RunExpressions.java:61 `RunStepData owner = scope == null ? null : data.get(scope);`; PG/RunExpressions.java:56 `RunStepData stepData = data.get(RunRefs.of(scope, step.id()));`                                   | O caminho da borda corre no escopo de fora e não lê os dados de dentro, como manda a especificação, mas a borda do subprocesso embutido nunca é acionada em execução real, e não há compensação como handler de caixa preta.                                                                  | B1    |
| 11:11-112 | parcial  | Vários handlers interrompíveis em Event Declarations diferentes                            | PG/RunCompiler.java:170 `boundaries.add(boundaryOf(graph, candidate));`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                                      | Vários eventos de exceção podem ser presos à mesma atividade, mas não há declaração de evento (errorRef etc.) que os diferencie, nem Event Sub-Process.                                                                                                                                       | B1    |
| 11:11-113 | parcial  | Vários handlers não interrompíveis para a mesma Event Declaration                          | PG/RunCompiler.java:170 `boundaries.add(boundaryOf(graph, candidate));`; PG/RunActions.java:254 `if (consume) {`                                                                                                      | Há vários caminhos não interruptivos de borda (error e timeout); faltam Escalation, Message, Signal, Timer disparado, Conditional e Multiple, o Event Sub-Process e a execução em paralelo de várias ocorrências.                                                                             | B7    |
| 11:11-117 | parcial  | Interrupting Event Handlers                                                                | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`                                | O atributo de interrupção existe só para error e timeout; faltam Escalation, Message, Signal, Conditional, Multiple e Parallel Multiple.                                                                                                                                                      | B7    |
| 11:11-118 | parcial  | Handler interrompível: interrupção da Activity                                             | PG/RunActions.java:203 `static InterpreterResult raise(RunTarget target, String boundaryId,`; PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`                            | A interrupção pela borda funciona só por decisão da tarefa; não há handler de erro inline executando no contexto do subprocesso nem interrupção disparada pelo evento em si.                                                                                                                  | B8    |
| 11:11-119 | parcial  | Boundary Error Event: fluxo e cancelamento do pai                                          | PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting(), null);`; PG/RunActions.java:256 `\|\| RunRefs.isWithin(item.ref(), token.ref()));`                                               | Os fluxos da borda são seguidos e a atividade é cancelada numa tarefa; no subprocesso embutido a borda nunca é acionada, e não há erro lançado de dentro (fim de erro) nem handler inline.                                                                                                    | B8    |
| 11:11-121 | parcial  | Non-interrupting Event Handlers                                                            | PG/NodeField.java:62 `INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a ativi...`; PG/RunActions.java:254 `if (consume) {`                                                                                | Há o comportamento não interruptivo (error adaptado e timeout); faltam Escalation, Message, Signal, Timer disparado, Conditional, Multiple e Parallel Multiple. O texto tem o erro editorial citado no próprio requisito.                                                                     | B7    |
| 11:11-124 | parcial  | BoundaryEvent não interrompível: junção de fichas paralelas                                | PG/RunSettle.java:170 `List<RunStep.Exit> ways = step.kind() == NodeKind.PARALLEL_SPLIT`; PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExceptions()) {`                   | Mesmo caso de 11-107: o modelador pode dar um Fim próprio ao caminho paralelo, mas a validação não trata a junção indevida das fichas.                                                                                                                                                        | B1    |
