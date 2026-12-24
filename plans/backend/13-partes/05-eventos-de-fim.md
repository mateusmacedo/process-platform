# Entrega 13, parte 5 (#160): eventos de fim e término da instância

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado.

Parte da [entrega 13](../13-catalogo-de-nos-bpmn.md). **Decisões**: em 24/12/2026 foi adotada a opção recomendada em todos os pontos da seção 3, inclusive nos marcados como decisão do mantenedor, pela meta que o mantenedor gravou às 11:10 (seguir pelo caminho recomendado, registrando tudo); o registro está no [relatório de decisões](../13-relatorio-de-decisoes.md).

## 1. Resumo

- Requisitos da parte: 81. Ausentes: 55. Parciais: 11. Atendidos: 15. Nenhum estado mudou em relação à lista de 24/12.
- O que existe: um Fim sem definição, que consome a ficha do caminho e grava um desfecho próprio da plataforma (`PG/RunSettle.java:68-72`); a instância conclui quando não sobra ficha (`PG/RunFlow.java:207`).
- O que não existe: término, fim de mensagem, de sinal, de erro, de escalação, de cancelamento, de compensação, Multiple e fim implícito. A busca por `terminat` no código de produção não acha nada.
- O comportamento novo desta parte é o término (T1) e o fim implícito (T5). Os demais tipos se apoiam no que as partes 1 e 13 entregam.
- Divisão: oito fatias, soma de 43 pontos, contra os 13 registrados para a parte no plano.
- O plano registra que a parte depende das partes 1 e 2. Para fechar todos os requisitos ela também depende das partes 3 (T5 e T6), 10 (T6), 13 (T7) e 17 e 18 (T8).
- Há cinco decisões que só o mantenedor pode fechar (D02, D03, D04, D12 e D13).

| Fatia | Título                                           | Requisitos | Execução (suíte) | Pontos | Depende de          |
| ----- | ------------------------------------------------ | ---------: | ---------------: | -----: | ------------------- |
| T1    | Terminate End Event                              |         14 |                6 |     13 | P1-F1, P1-F4, P2-B1 |
| T2    | Message End Event, com dados                     |         13 |                0 |      8 | P1-F4, F5, F7       |
| T3    | Fim de erro, de escalação e de sinal             |         15 |                1 |      5 | P1-F1, F2, F3       |
| T4    | Multiple End Event e fluxos de mensagem          |          6 |                2 |      5 | T1, T2, T3, P1-F9   |
| T5    | Fim sem resultado e fim implícito                |         19 |                5 |      5 | P3-F1               |
| T6    | Conclusão da instância por nível                 |          3 |                3 |      3 | T1, P3-F9, parte 10 |
| T7    | Os nove tipos: Cancel, compensação e Transaction |         10 |                5 |      3 | T4, parte 13        |
| T8    | Fim de Choreography                              |          1 |                0 |      1 | partes 17 e 18      |
| Total |                                                  |         81 |               22 |     43 |                     |

A coluna "Execução (suíte)" conta os requisitos da fatia que estão no índice da suíte de conformidade (requisitos de execução): 22 dos 81, dos quais 3 já têm caso e 19 ganham caso nas fatias.

T1 a T4 podem seguir na ordem, assim que as partes 1 e 2 estiverem na `main`. T5 espera a primeira fatia da parte 3. T6, T7 e T8 são fatias de fechamento e ficam abertas até as partes de que dependem.

Abreviações de caminho usadas neste documento:

| Sigla | Caminho                                                                               |
| ----- | ------------------------------------------------------------------------------------- |
| `PG`  | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model` |
| `PD`  | `packages/process-document/src/main/java/dev/processplatform/process/document`        |
| `PC`  | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`            |
| `PA`  | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`             |
| `RC`  | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                    |
| `RA`  | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                     |
| `RW`  | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                |
| `RP`  | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`          |
| `TK`  | `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model`     |
| `IC`  | `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`    |
| `CT`  | `packages/contracts`                                                                  |
| `CF`  | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`  |
| `FE`  | `apps/frontend/backoffice/src/app/(painel)/processos`                                 |
| `FS`  | `apps/frontend/backoffice/src`                                                        |
| `E2E` | `apps/frontend/backoffice-e2e/src`                                                    |

`P1-F1` é a fatia F1 do desenho da parte 1; `P2-B1`, a fatia B1 da parte 2; `P3-F1`, a fatia F1 da parte 3. "L12986" é a linha do texto da especificação (formal/2011-01-03).

## 2. Conferência do estado na `main`

Como foi feita: as 183 citações de código da matriz de rastreabilidade destes 81 requisitos foram comparadas, por programa, com a linha do arquivo na `main` em `8adf06af9`; todas batem. Depois, leitura do catálogo, do interpretador, da validação, do worker, do encerramento no `run`, dos contratos e do painel.

Resultado: os três estados foram confirmados. Duas observações não mudam o estado, mas pesam no desenho:

- 10:10-150 (Início exige Fim) está atendido só por via indireta: como toda saída precisa estar ligada (PC/domain/model/NodeRules.java:121 `return ValidationIssue.ofNode("no-output", node.id(),`), todo caminho acaba num Fim. O fim implícito remove essa via, e a regra precisa passar a ser explícita (T5).
- Dos quinze atendidos, só 10:10-143, 10:10-144 e 10:10-176 estão no índice da suíte, e já têm caso (`CF/EventCases.java`). Os outros doze não podem ganhar caso, porque o `ConformanceRegistryTest` recusa identificador fora do índice (`CF/ConformanceRegistryTest.java:19-24`); a T5 os prova por teste de validação, do documento e e2e.

| O que existe                                                            | Citação                                                                                                                                                                                                                                                                       | O que falta                                   |
| ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------- |
| Fim no catálogo, sem saída, com desfecho, marco e campos condicionais   | PG/NodeTypes.java:280 `private static NodeType end() {`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                             | definições de evento e entradas de dados      |
| Chegar ao Fim encerra o caminho                                         | PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                                                                                       | resultados, término e ordem entre eles        |
| A instância conclui quando não sobra ficha                              | PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`                                                                                                                                                                                                                                | fim implícito e condições de início           |
| Caminho sem continuação tem desfecho próprio                            | PG/RunStep.java:503 `public static final Outcome DEAD_END = new Outcome(OTHER,`                                                                                                                                                                                               | fim implícito concluir como Fim sem resultado |
| Publicação exige toda saída ligada e um Início                          | PC/domain/model/NodeRules.java:121 `return ValidationIssue.ofNode("no-output", node.id(),`; PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`                                                                               | aceitar o nível sem Início e sem Fim          |
| Só a execução concluída tem desfecho; o Fim leva a `completed`          | RC/domain/model/Closing.java:42 `só a execução concluída tem desfecho`; RC/domain/model/ProcessRun.java:305 `case Finished(Outcome outcome) -> close(Closing.Cause.COMPLETED,`                                                                                                | dizer que a conclusão veio de um término      |
| Causas publicadas do encerramento                                       | CT/schemas/run.closed.v1.json:106 `"enum": ["completed", "cancelled", "failed"]`                                                                                                                                                                                              | membro opcional de término                    |
| Cancelamento fecha as filhas, compensa e encerra                        | RW/adapters/in/engine/InterpreterWorkflow.java:417 `} catch (TemporalFailure interrupted) {`; RW/adapters/in/engine/InterpreterWorkflow.java:1791 `private void closeChildrenOnCancel() {`; RW/adapters/in/engine/InterpreterWorkflow.java:1248 `private void compensate() {` | o término encerra sem compensar               |
| Etapa que sai no passo que encerra a execução é projetada como decidida | RW/adapters/in/engine/InterpreterWorkflow.java:1963 `if (!expired && (decided                                                                                                                                                                                                 |                                               | ending)) {` | a etapa encerrada pelo término tem de sair como retirada |
| Filha de etapa retirada segue `cancelPropagation`                       | RW/adapters/in/engine/InterpreterWorkflow.java:1823 `private List<EffectView> withdrawnChildren(Set<String> alive,`                                                                                                                                                           | filha terminada sem compensação               |
| A atividade automática não é cancelada quando a etapa sai               | RW/adapters/in/engine/InterpreterWorkflow.java:1583 `private EffectView startActivity(RunOpenStep step) {`; RC/domain/model/RunFact.java:207 `a atividade não é cancelada`                                                                                                    | cancelamento (vem da P1-F4)                   |
| A mãe já manda sinal às filhas                                          | RW/adapters/in/engine/InterpreterWorkflow.java:1090 `private void signalChildren(Consumer<RunWorkflow> signal) {`                                                                                                                                                             | sinal de término                              |

## 3. Decisões

### 3.1 Pontos em que o texto da especificação pede decisão

#### D01. errorCode e escalationCode "se o processo for executável" (02:02-142, 02:02-153)

- **Opções:**
  - A. Todo processo publicável é executável: o código é obrigatório em todo Fim de erro e de escalação. Ganha: casa com a plataforma, que só publica para executar, e é a mesma regra que a parte 1 prevê para o lançamento. Perde: não há como publicar um processo só de documentação sem o código.
  - B. Criar o atributo `isExecutable` e exigir o código só quando verdadeiro. Ganha: literalidade. Perde: um atributo sem efeito na execução, porque toda versão publicada executa.
- **Recomendada:** A.
- **Por quê:** O texto condiciona ao `processType`, cuja tabela não tem o valor "executável"; a executabilidade é o `isExecutable`, que a plataforma não tem porque toda versão publicada roda.
- **Fonte:** L4822-4825, L4863-4866; desenho da parte 1, seção 4.3.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D02. Depois do término dentro de um Sub-Process, o processo de fora segue? (10-402, 11-253)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. O Sub-Process termina e o processo de fora segue pelo fluxo de saída; as saídas de dados são calculadas com o que existe, com aviso para o que faltar. Ganha: nenhum nível de cima é afetado, como o texto diz; é o que o Camunda 8 documenta. Perde: o texto não diz com todas as letras que o fluxo de saída é tomado.
  - B. O Sub-Process vai a Terminated e não põe ficha no fluxo de saída. Ganha: lê o ciclo de vida ao pé da letra: só a Activity concluída põe fichas. Perde: o caminho do nível de cima morre em silêncio, ou seja, o nível de cima é afetado.
  - C. Tratar como falha e abrir incidente. Ganha: uma pessoa confere antes de o processo seguir. Perde: o término é um fim desenhado, e não um erro.
- **Recomendada:** A.
- **Por quê:** O texto diz que o término do Sub-Process não afeta os níveis de cima. O mesmo vale para a atividade de chamada: a filha termina e a mãe segue.
- **Fonte:** L20062, L20067-20068, L20670-20672, L19994; documentação do Camunda 8 (https://github.com/camunda/camunda-docs/blob/main/docs/components/modeler/bpmn/terminate-events/terminate-events.md), consultada pelo Context7 e não executada.

#### D03. Como a execução terminada aparece (10-315: "terminado de forma anormal")

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Causa `completed`, com o desfecho do Fim de término, mais o membro opcional `termination` (etapa e nome) no encerramento, no `run.closed.v1`, na API e na tela ("Encerrada por término"). Ganha: mudança só aditiva: o `board`, os webhooks e o invariante do encerramento continuam valendo. Perde: o término anormal aparece num membro à parte, e não na causa.
  - B. Causa nova `terminated`. Ganha: o estado anormal fica explícito na causa. Perde: quebra o enum do `run.closed.v1`, que sistemas externos recebem por webhook, e pede `v2`.
  - C. Não distinguir. Ganha: nenhuma mudança de contrato. Perde: a pessoa não sabe se a execução percorreu o desenho ou foi encerrada.
- **Recomendada:** A.
- **Por quê:** Distingue sem quebrar quem consome.
- **Fonte:** L19885, L20658-20659; CT/schemas/run.closed.v1.json:106 `"enum": ["completed", "cancelled", "failed"]`; RC/domain/model/Closing.java:42 `só a execução concluída tem desfecho`.

#### D04. O término e a execução filha de uma atividade de chamada

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Encerrar sem compensação toda filha em curso, inclusive a de `let-finish`. Ganha: leitura literal de "todas as Activities". Perde: o `let-finish` passa a valer no cancelamento e na interrupção, mas não no término.
  - B. Seguir `cancelPropagation`: a de `cancel` (padrão) é encerrada sem compensação; a de `let-finish` segue sozinha. Ganha: um só significado para o campo, igual ao da retirada de etapa e ao recomendado para a borda na parte 2. Perde: com `let-finish`, um processo chamado continua depois do término de quem chamou.
  - C. Usar o cancelamento que já existe. Ganha: nada novo no worker. Perde: a filha compensa, contra "sem compensação".
- **Recomendada:** B.
- **Por quê:** O padrão já cumpre o texto, e o `let-finish` é escolha explícita de quem modela, hoje respeitada quando a etapa sai por outro caminho.
- **Fonte:** L10911-10913, L11539-11541, L20067-20068; RW/adapters/in/engine/InterpreterWorkflow.java:1823 `private List<EffectView> withdrawnChildren(Set<String> alive,`; ADR 0043, parágrafo "Cancelamento".

#### D05. O que o término faz com o que está em curso (10:10-016)

- **Opções:**
  - A. Retirar tudo na hora: tarefas, temporizadores, inscrições, incidentes e itens do "para cada"; pedir o cancelamento da atividade automática e registrar que o efeito pode ter ocorrido; não compensar. Ganha: "imediatamente" é cumprido. Perde: um efeito externo já enviado não volta.
  - B. Esperar as atividades automáticas em voo antes de encerrar. Ganha: o resultado do efeito fica conhecido. Perde: deixa de ser imediato.
- **Recomendada:** A.
- **Por quê:** O texto manda encerrar imediatamente, sem compensação nem tratamento de eventos; é a mesma regra recomendada na parte 2 para a interrupção.
- **Fonte:** L10912-10913, L11539-11541; parte 2, E17; parte 1, D23.

#### D06. Motivo da retirada da tarefa encerrada pelo término

- **Opções:**
  - A. Valor novo `terminated` em `task.withdrawn.v1` e nos fatos do `run`. Ganha: a linha do tempo diz o porquê. Perde: o enum do contrato muda; o `task` precisa subir antes do `run`.
  - B. Reusar `path_ended`. Ganha: nenhum contrato muda. Perde: a tela diz que o caminho terminou, quando quem encerrou foi outro caminho.
- **Recomendada:** A.
- **Por quê:** O `task.withdrawn.v1` não está entre os eventos expostos por webhook (IC/domain/model/WebhookEvent.java:11-14), e a ordem de implantação resolve a compatibilidade.
- **Fonte:** CT/schemas/task.withdrawn.v1.json; TK/WithdrawalReason.java.

#### D07. Desfecho quando caminhos paralelos chegam a Fins diferentes (gateways-fluxos#15)

- **Opções:**
  - A. Manter: vale o desfecho do último Fim alcançado na raiz; o término decide na hora, porque é o último. Cada Fim com resultado fica na linha do tempo. Ganha: o comportamento das versões publicadas não muda. Perde: o desfecho depende da ordem de chegada.
  - B. Precedência entre os tipos de desfecho. Ganha: resultado igual em qualquer ordem. Perde: regra inventada, que muda o que já roda.
  - C. Guardar a lista de todos os Fins alcançados. Ganha: nada se perde. Perde: o desfecho deixa de ser um só no contrato e nas automações.
- **Recomendada:** A.
- **Por quê:** A especificação não tem desfecho; ele é próprio da plataforma.
- **Fonte:** PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`; L11435-11441.

#### D08. Combinações e ordem das consequências de um Multiple End (10-404, 11-254)

- **Opções:**
  - A. Primeiro mensagem, sinal, escalação e compensação, na ordem do documento (as referenciadas e depois as contidas); depois o término, que retira as demais fichas do nível; por último o erro, o único que pode abrir incidente, com a ficha do Fim presa até a resolução. Ganha: todas as consequências acontecem, e um erro sem captura continua resolúvel. Perde: o erro não segue a posição dele na lista.
  - B. Ordem estrita do documento. Ganha: previsível pela lista. Perde: um término no começo apagaria o lugar de onde os outros são lançados.
  - C. Proibir o término junto de outro resultado. Ganha: validação simples. Perde: contraria 01:01-388, que exige a combinação.
- **Recomendada:** A.
- **Por quê:** O texto diz que todas ocorrem e que as definições são conjuntos ordenados, sem fixar ordem entre tipos.
- **Fonte:** L11014, L11025, L11548-11549, L12543-12544, L1508.

#### D09. Onde o fim implícito vale (10:10-148 a 10:10-152)

- **Opções:**
  - A. Aceitar o nó sem nenhuma saída ligada só no nível sem Início e sem Fim, sobre a P3-F1. A atividade sem saída num nível com Fim fica com a parte 6 (07:07-035 e 07:07-204). Ganha: segue a seção do End Event, sem tomar o que é de outra parte. Perde: até a parte 6, um nível com Fim não aceita atividade sem saída.
  - B. Aceitar saída solta em qualquer nível já. Ganha: resolve também 07:07-035. Perde: uma porta de decisão solta passa a ser silenciosa; muda requisito de outra parte.
  - C. Manter a saída obrigatória. Ganha: nada muda. Perde: quatro requisitos ficam abertos.
- **Recomendada:** A.
- **Por quê:** O Fim só é opcional junto com o Início. A regra de Activity sem saída (L7629) não tem essa condição e está na parte 6.
- **Fonte:** L11445-11455, L7629; parte 3, D17.

#### D10. Desfecho do fim implícito

- **Opções:**
  - A. "Concluído", como o Fim sem resultado. Ganha: o texto trata o fim implícito como se a ficha chegasse a um End. Perde: o nível sem Fim não nomeia desfecho.
  - B. Manter "Caminho sem continuação". Ganha: nada muda no interpretador. Perde: um fim legítimo aparece como beco sem saída.
- **Recomendada:** A.
- **Por quê:** O texto trata o fim implícito como o consumo por um End; o "Caminho sem continuação" fica para a escolha que não tem saída.
- **Fonte:** L11460-11463; PG/RunStep.java:503 `public static final Outcome DEAD_END = new Outcome(OTHER,`.

#### D11. Semântica das versões publicadas

- **Opções:**
  - A. Sem número novo de semântica; o workflow protege os desvios com `getVersion` (`bpmn-terminate`, `bpmn-end-results`). Ganha: todo comportamento novo depende de desenho que hoje não publica. Perde: o número da semântica não diz se a versão pode ter término.
  - B. Semântica nova. Ganha: isolamento explícito. Perde: mais um ramo vivo no interpretador sem versão antiga que mude.
- **Recomendada:** A.
- **Por quê:** É a regra da parte 1: só sobe o número quem muda o que já é publicável.
- **Fonte:** parte 1, D29; ADR 0043, "Semântica por versão publicada".

#### D12. `operationRef` no MessageEventDefinition de um processo executável

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. A operação embutida "publicar mensagem" (Interfaces embutidas da P1-F7) é o valor gravado na publicação quando a pessoa não escolhe outra. Ganha: cumpre o MUST sem pedir um campo técnico. Perde: o publicado ganha um valor que o rascunho não tinha.
  - B. Exigir a escolha da operação. Ganha: literal. Perde: toda mensagem pede uma Interface declarada.
  - C. Manter opcional, como no D21 da parte 1. Ganha: nada muda. Perde: não cumpre "MUST be specified for executable Processes".
- **Recomendada:** A.
- **Por quê:** A tabela exige `operationRef` em processo executável. A decisão revê o D21 da parte 1 para eventos e vale também para os eventos da P1-F4.
- **Fonte:** L12525-12531; parte 1, D21.

#### D13. Requisitos que só fecham com outra parte

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Ficam nesta parte, em fatias de fechamento (T6, T7 e T8) que dependem da outra. Ganha: a lista da parte continua íntegra e nada é dado por pronto sem prova. Perde: a parte 5 só encerra depois das partes 10, 13 e 18.
  - B. Passar para a outra parte. Ganha: a parte 5 encerra antes. Perde: muda a divisão dos requisitos já registrada.
- **Recomendada:** A.
- **Por quê:** É o padrão recomendado nas partes 1 (D33) e 2 (E27).
- **Fonte:** plano da entrega 13, tabela das partes; desenho das partes 1 e 2.

#### D14. Término e caminhos paralelos no mesmo passo

- **Opções:**
  - A. As chegadas são processadas na ordem de hoje; o término descarta as que faltam no nível; o que um caminho já produziu fica. Ganha: determinístico e sem reordenar o interpretador. Perde: se a mensagem de um caminho paralelo sai depende da ordem das conexões.
  - B. Processar o término antes das demais chegadas. Ganha: o término vence tudo no mesmo instante. Perde: ordem também arbitrária, com mais código.
- **Recomendada:** A.
- **Por quê:** A especificação não define ordem entre caminhos paralelos.
- **Fonte:** PG/RunSettle.java, laço de `conclude`; L11453-11455.

### 3.3 Onde cada pergunta em aberto e pendência que toca a parte é respondida

| Pergunta ou pendência                                                         | Resposta                                                                         |
| ----------------------------------------------------------------------------- | -------------------------------------------------------------------------------- |
| P13-04 (pontos ambíguos do texto)                                             | D01, D02, D08, D12                                                               |
| P13-05 (perguntas em aberto)                                                  | linhas abaixo                                                                    |
| P13-06 (BPMN 2.0.2 não obtida)                                                | não bloqueia; a base é a 2.0                                                     |
| Desfecho com Fins diferentes em paralelo (gateways-fluxos#15)                 | D07                                                                              |
| Fim de subprocesso escolhe caminho na mãe sem borda? (10-391)                 | exceção de modelagem de 10:10-178, que é da parte 11                             |
| A mensagem do Fim sai com outros caminhos ativos? (10-393, 11-247)            | sim: parte 1, D35                                                                |
| Alcance do término (10-402, 11-253)                                           | só o nível do Fim e o que está dentro dele (11:11-201, L20670-20672); o pai, D02 |
| O término dispara compensação ou eventos? (10-402, 11-253)                    | não: L10912-10913 (10:10-016)                                                    |
| Combinações e ordem no Multiple End (10-404, 11-254)                          | D08                                                                              |
| DataOutput do Process completo em todo Fim? (dados-participantes-artefatos#9) | requisito 09-181, da parte de dados                                              |

## 4. Desenho

### 4.1 Definições no documento e no grafo

O Fim usa os membros que a parte 1 cria no nó (`eventDefinitions` e `eventDefinitionRefs`, P1-F1). O término é mais um tipo, sem atributo próprio (11:11-073, L12645-12646):

```json
{
  "id": "fim-1",
  "type": "end",
  "data": {
    "label": "Encerrar tudo",
    "outcome": "cancelled",
    "eventDefinitions": [{ "id": "ed-9", "type": "terminate" }]
  }
}
```

O exemplo trata os dois membros do nó como campos do catálogo, ao lado de `outcome`; a posição exata é a que a P1-F1 gravar.

A mensagem (e todo resultado com dado) usa `inputMappings`, o mesmo campo do `send-message` e do `throw-event` da parte 1, como dataInput e dataInputAssociations. `PC/domain/model/CanonicalGraph.java` só inclui o que existe, e o hash das versões publicadas não muda.

### 4.2 Catálogo de nós

| `end`             | Hoje                       | Passa a ter                                                                                      |
| ----------------- | -------------------------- | ------------------------------------------------------------------------------------------------ |
| Definições        | nenhuma                    | erro, escalação, sinal e mensagem (parte 1), término (T1), cancelamento e compensação (parte 13) |
| Entradas de dados | nenhuma                    | `inputMappings` (T2)                                                                             |
| Desfecho          | `outcome` e `outcomeLabel` | igual                                                                                            |

O subconjunto permitido por posição (11:11-005, requisito da parte 1) fica em `PG/NodeTypes.java`, como a parte 1 define, e chega ao painel por `GET /v1/workspaces/{workspaceId}/node-types`. Modelo: a função do Fim, PG/NodeTypes.java:280 `private static NodeType end() {`.

### 4.3 Validação e publicação

- Término só no Fim (subconjunto por posição), na regra `EventRules` da P1.
- `errorCode` e `escalationCode` obrigatórios no Fim (D01) e `messageRef` obrigatório: as regras da P1 passam a cobrir o Fim.
- Fluxo de mensagem que sai do Fim (`declarations.collaboration.messageFlows`, P1-F9): um fluxo exige definição de mensagem; dois ou mais exigem Multiple com uma definição por fluxo; o `messageRef` do fluxo está entre as do Fim (código `end-message-flow-result`, L11583-11586).
- Fim implícito (D09): `no-output` deixa de valer para o nó sem nenhuma saída ligada no nível sem Início e sem Fim; `missing-end` novo quando há Início e não há Fim (L11452); "ciclo sem saída" e os pares de gateway passam a ver o nó sem saída como fim (`PC/domain/model/GraphPaths.java`, `reachingEnd`; `PC/domain/model/PairRules.java`, `reachesEnd`).
- Porta de decisão ou de gateway parcialmente solta continua sendo erro.

### 4.4 Interpretador puro

- `PG/RunSettle.java`, chegada ao Fim (PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`): resultados na ordem de D08, usando os efeitos da parte 1; se há término, `RunFlow.terminate(scope)`; por último o erro; então `endPath`.
- `RunFlow.terminate(scope)`: na raiz (`scope` nulo), remove todas as fichas; num subprocesso, as fichas dentro dele (`RunRefs.isWithin`), com as chegadas pendentes, as junções em espera e as coleções de "para cada" do nível. A ficha do próprio subprocesso fica, e o fechamento de escopo que já existe calcula as saídas e segue (D02). Os dados do nível são mantidos.
- Efeitos: `ScopeTerminated(scope, step, name)` novo; `ProcessFinished` passa a levar o término (etapa e nome) quando houver; `RunState` guarda o mesmo, para a visão da execução.
- Fim implícito: o nó sem saída ligada encerra o caminho com o desfecho Concluído, em vez de `DEAD_END` (PG/RunStep.java:503 `public static final Outcome DEAD_END = new Outcome(OTHER,`).
- Nenhum acontecimento novo: o término vindo da mãe é tratado no worker (4.5).
- Casos na suíte em `CF/EventCases.java`, no modelo dos três que já existem para o Fim, só para os identificadores do índice; o restante é provado por teste do interpretador.

### 4.5 Worker do Temporal

- Marcadores `bpmn-terminate` e `bpmn-end-results` em `RW/adapters/in/engine/InterpreterWorkflow.java`, com histórias novas no replay.
- Retirada: a etapa que o término encerrou sai como `StepWithdrawn` com o motivo `terminated`. A conferência vem antes da regra de "passo que encerra" (RW/adapters/in/engine/InterpreterWorkflow.java:1963 `if (!expired && (decided || ending)) {`); a etapa cuja decisão levou ao término continua projetada como decidida.
- Atividade automática: cancela o escopo de cancelamento criado pela P1-F4 e grava o fato de que o efeito pode ter ocorrido.
- Filhas de política `cancel`: sinal novo `terminate` em `RW/adapters/in/engine/RunWorkflow.java`, no modelo de `signalChildren` (RW/adapters/in/engine/InterpreterWorkflow.java:1090 `private void signalChildren(Consumer<RunWorkflow> signal) {`), no lugar de `scope().cancel()`. A mãe espera o fim delas antes de encerrar, como em `closeChildrenOnCancel`: a filha de `cancel` é iniciada com `REQUEST_CANCEL` como política de fechamento da mãe (RW/adapters/in/engine/InterpreterWorkflow.java:1713 `? ParentClosePolicy.PARENT_CLOSE_POLICY_REQUEST_CANCEL`), que, pela documentação do Temporal (https://github.com/temporalio/documentation/blob/main/docs/encyclopedia/child-workflows/parent-close-policy.mdx), pede o cancelamento quando a mãe fecha, e o cancelamento compensaria.
- A filha que recebe `terminate`: segue o caminho do cancelamento (RW/adapters/in/engine/InterpreterWorkflow.java:417 `} catch (TemporalFailure interrupted) {`) sem `compensate()`, repassa o sinal às filhas dela, encerra como `cancelled` com o motivo "encerrada pelo término do processo que a chamou". Vale mesmo pausada.
- Término alcançado com a execução pausada (vencimento de prazo): o fim fica retido no portão, como hoje (ADR 0043).

### 4.6 Serviços

| Serviço           | Mudança                                                                                                                  |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------ |
| `process`         | validação (4.3) e efeito de término na simulação (`PA/in/rest/SimulationEffectResponse.java`)                            |
| `run`             | `Closing` e `run.closed.v1` com o término; `StepWithdrawn.Reason.TERMINATED`; fato de escopo terminado na linha do tempo |
| `task`            | `WithdrawalReason.TERMINATED`; as tarefas abertas já são fechadas no encerramento da execução                            |
| `board`           | nenhuma: libera o cartão por qualquer causa (`CloseCardRun`), e o gatilho `run.closed.v1` não muda                       |
| `integration`     | nenhuma: o webhook repassa o corpo do evento                                                                             |
| `activity-worker` | honrar o cancelamento, entregue na P1-F4                                                                                 |
| `backoffice-bff`  | nenhuma rota nova; conferir na T1 se o OpenAPI dele repete o esquema do encerramento                                     |

### 4.7 Contratos

- `CT/schemas/run.closed.v1.json`: membro opcional `body.termination` `{step, name}`. Aditivo.
- `CT/schemas/task.withdrawn.v1.json`: valor `terminated` em `reason`. Implantar o consumidor do `task` antes do worker.
- `apps/backend/run/openapi/openapi.yaml`: `termination` no encerramento. `apps/backend/process/openapi/openapi.yaml`: efeito de término na simulação e o código `end-message-flow-result`.
- Nenhuma fila, tabela ou índice novo.

### 4.8 Semântica e versões publicadas

Sem número novo (D11). Versões publicadas não têm término, resultado no Fim nem saída solta; o que rodam não muda, e o hash não muda.

### 4.9 ADRs

- ADR novo "Eventos de fim e término da instância", com o próximo número livre no PR da T1 (as partes 1 a 3 reservam os anteriores): D02 a D11.
- ADR 0043: adendo curto dizendo que `cancelPropagation` também vale no término e que o término não compensa.

### 4.10 Telas

| Tela                                                                                                                                           | Rota                  | Permissão                                            | Carregando     | Vazio                                                                        | Erro                             |
| ---------------------------------------------------------------------------------------------------------------------------------------------- | --------------------- | ---------------------------------------------------- | -------------- | ---------------------------------------------------------------------------- | -------------------------------- |
| Propriedades do Fim: lista "Resultados do fim" (mensagem, sinal, erro, escalação, término) e dados                                             | `/processos`          | processes:read para ver, processes:update para mudar | o do editor    | "Sem resultado"; sem declaração, "Nada declarado em Definições" com o atalho | o problema da validação no campo |
| Canvas: marcador cheio por tipo, pentágono no Multiple, bloco pronto "Fim com término" na biblioteca                                           | `/processos`          | processes:read                                       | o do editor    | sem marcador no Fim sem resultado                                            | marca de problema no nó          |
| Simulação: passo "Término" com as etapas encerradas; fim implícito como caminho concluído                                                      | `/processos`          | processes:read                                       | o da simulação | sem efeitos                                                                  | o da simulação                   |
| Execuções: "Encerrada por término: desfecho", etapas retiradas na linha do tempo e no diagrama, filha "encerrada pelo término"                 | `/processos/execucao` | executions:read                                      | o da tela      | o da lista                                                                   | o da tela                        |
| Minhas tarefas: a tarefa encerrada sai da caixa, que só lista as abertas (`FE/tarefas/use-my-tasks.ts:22`); o motivo aparece na linha do tempo | `/processos/tarefas`  | tasks:read                                           | o da caixa     | o da caixa                                                                   | o da caixa                       |

Modelo do marcador que depende dos dados do nó: `FE/model/block-notation.ts`, `exceptionNotation`. Modelo do editor de definições: `FE/properties/event-fields.tsx`, com o diálogo Definições da parte 1. Textos da linha do tempo: `FS/shared/process/timeline-text.ts` e `FS/shared/process/activity-text.ts`.

### 4.11 Observabilidade

O que cada coisa nova da parte precisa mostrar quando roda. Valem as [regras das linhas e das medidas](./01-mensagens-sinais-erros.md#regras-das-linhas-e-das-medidas-valem-para-as-partes-1-a-5) da seção 4.11 da parte 1, e as mesmas fontes: o guia `docs/guides/observabilidade-de-recurso-novo.md`, os ADRs 0051, 0052, 0055 e 0056 e o código citado.

O término é o único comando do desenho que descarta trabalho em curso sem perguntar nem compensar. Quem abre a execução depois precisa achar três respostas: o que foi encerrado, por qual Fim, e o que pode ter ficado feito fora da plataforma.

#### O que a parte cria, contra o checklist do guia

| O que a parte cria                                                                          | Tipo no checklist              | Vem sozinho (mecanismo)                                                                                                                                 | Tem de ser escrito                                                                                                                                                                                                        | Onde (fatia)                                                                |
| ------------------------------------------------------------------------------------------- | ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- |
| Efeito `ScopeTerminated` e o fato de escopo terminado                                       | efeito do interpretador e fato | linha do tempo, outbox, registro de mudanças, correlação e `traceparent`; span `RunActivity:` da projeção                                               | cada elo do efeito ao fato e o texto, com o Fim, o nível e as contagens do que saiu (etapas, itens de "para cada", chegadas que não foram processadas, D14). Tipo proposto: `run.scope-terminated.v1` (ponto em aberto 1) | RC, RP, `FS/shared/process/timeline-text.ts` (T1)                           |
| `termination` no encerramento e em `run.closed.v1`                                          | fato e mensagem que já existem | publicação, webhook, medida `RunTransitions` por causa                                                                                                  | o membro opcional no esquema e um exemplo com ele; a contagem do término; o texto "Encerrada por término"                                                                                                                 | CT/schemas/run.closed.v1.json, CT/examples, `packages/run-persistence` (T1) |
| Motivo `terminated` nas retiradas                                                           | fato e mensagem que já existem | `task.withdrawn.v1` e os fatos `run.*-withdrawn.v1`; a falha no `task` em `WARN` (`Inbox message failed`)                                               | o valor no esquema, o exemplo e o texto do motivo em cada fato de retirada. Implantar o `task` antes: com o consumidor antigo, a recusa vira `WARN` a cada volta e a mensagem acaba na DLQ                                | CT, TK/WithdrawalReason.java, `FS/shared/process/activity-text.ts` (T1)     |
| Sinal `terminate` da mãe para as filhas                                                     | sinal do Temporal              | span `SignalExternalWorkflow:`; a linha "Filha já encerrada; o sinal fica sem destino" (InterpreterWorkflow.java:1234), que é do envio a qualquer filha | as linhas da filha que recebe e da mãe que espera                                                                                                                                                                         | InterpreterWorkflow.java, RunWorkflow.java (T1)                             |
| Cancelamento da atividade automática                                                        | workflow e atividade           | `activity_failed` ou `activity_completed` no `activity-worker`; "Atividade encerrada depois de a etapa sair; nada muda" (linha 2025)                    | o fato e o `WARN` de que o efeito pode ter ocorrido, a regra única da F4 da parte 1                                                                                                                                       | InterpreterWorkflow.java (T1)                                               |
| Fim de mensagem, de sinal, de erro e de escalação                                           | fato e mensagem da parte 1     | os fatos, a publicação, as linhas do resultado e as medidas da parte 1                                                                                  | nada além; o fato aponta para o Fim                                                                                                                                                                                       | (T2, T3)                                                                    |
| Multiple End                                                                                | efeito do interpretador        | um fato por definição, na ordem da D08                                                                                                                  | nada; o erro sem captura abre incidente por último, com o `WARN` da F1 da parte 1                                                                                                                                         | (T4)                                                                        |
| Fim implícito                                                                               | fato que já existe             | `run.closed.v1` e `RunTransitions`                                                                                                                      | nada; o desfecho passa a ser "Concluído"                                                                                                                                                                                  | (T5)                                                                        |
| Marcadores `bpmn-terminate` e `bpmn-end-results`, com `terminate.json` e `end-results.json` | workflow                       | o replay com os interceptors, quando a história está na segunda lista                                                                                   | cada história nas duas listas                                                                                                                                                                                             | `apps/backend/run/worker/src/test` (T1, T2)                                 |
| `end-message-flow-result`, `missing-end` e as recusas do Fim                                | erro novo                      | `request_completed` das rotas do `process`                                                                                                              | o texto de cada código; recusa de regra não é logada (lacuna 12 do guia)                                                                                                                                                  | PC, FE (T1 a T5)                                                            |
| Passo "Término" da simulação e telas da execução                                            | tela                           | o pedido, a partir do BFF; nenhuma rota nova                                                                                                            | texto do passo, do fato e do encerramento; estado de falha                                                                                                                                                                | FE (T1, T4, T5)                                                             |

#### Recusas, descartes e decisões que levam linha de log

Todas saem do workflow, com `run` e `operationId` no texto.

| Caso, com a decisão do desenho                                             | Nível  | Campos da linha, além de `run` e `operationId`                                              | Fatia  |
| -------------------------------------------------------------------------- | ------ | ------------------------------------------------------------------------------------------- | ------ |
| Atividade automática cancelada pelo término, com o efeito possível (D05)   | `WARN` | etapa, ativação, Fim, atividade                                                             | T1     |
| Mãe que espera as filhas antes de encerrar (4.5)                           | `INFO` | quantas filhas receberam o término e quantas seguem sozinhas por `let-finish`; uma linha só | T1     |
| Filha que recebe o término: encerra sem compensar, mesmo pausada (D04)     | `INFO` | mãe, se estava pausada, quantas compensações deixaram de rodar                              | T1     |
| Término que chega de novo, ou a uma filha que já está encerrando           | `INFO` | mãe                                                                                         | T1     |
| Término alcançado com a execução pausada: fica retido até a retomada (4.5) | `INFO` | Fim, nível                                                                                  | T1     |
| Conclusão de atividade ou de filha que chega depois do término             | `INFO` | as linhas que já existem (InterpreterWorkflow.java:2025 e :2105)                            | T1     |
| Erro do Fim que ninguém captura                                            | `WARN` | a linha do incidente da F1 da parte 1: etapa, ativação, origem e código do erro             | T3, T4 |

Sem linha nova, e por quê:

- **Etapas, tarefas, temporizadores, esperas e incidentes retirados**: cada um tem o fato de retirada com o motivo `terminated`, e o fato do término traz as contagens.
- **Término que encerra só o subprocesso** (D02): é o fato; o processo de fora segue.
- **Desfecho decidido pelo último Fim** (D07) e **ordem do Multiple End** (D08): a sequência dos fatos mostra.
- **Fim implícito** (D10): é uma conclusão como as outras.

#### Medidas

| Medida                                            | Situação                                                         | Unidade e valor                  | Quando conta                                                      | Propriedades                                                                                 | Onde (fatia)                   |
| ------------------------------------------------- | ---------------------------------------------------------------- | -------------------------------- | ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------- | ------------------------------ |
| `ScopeTerminated`                                 | proposta, no padrão da parte 1 (uma contagem por fato de evento) | `Count`: 1 por término alcançado | na gravação do fato; na raiz, o do encerramento com `termination` | `level` (`process` ou `subprocess`)                                                          | `run-persistence` (T1)         |
| `ErrorThrown`, `EscalationThrown`, `SignalThrown` | da parte 1                                                       | as de lá                         | o lançamento pelo Fim já conta, na gravação do fato               | as de lá                                                                                     | `run-persistence` (T3)         |
| `RunTransitions`                                  | já existe; nada a fazer                                          | as de hoje                       | no encerramento                                                   | `cause`: o término na raiz conta como `completed` (D03), e por isso a contagem própria acima | `RP/DynamoRuns.java`           |
| `MessageDeliveries`, `SignalBroadcastReach`       | da parte 1                                                       | as de lá                         | a mensagem e o sinal do Fim já contam em quem recebe              | as de lá                                                                                     | rotas do `run-worker` (T2, T3) |

#### Rastro

- O sinal `terminate` da mãe abre o span `SignalExternalWorkflow:` no trace dela; o recebimento na filha é silenciado, como todo sinal (RW/adapters/out/engine/WorkflowTracing.java:32), e o que a filha grava depois fica no trace do início dela. Quem liga as duas é o id da mãe na linha e no motivo do encerramento.
- A mensagem do Fim sai pela outbox com o `traceparent` do item, mesmo com a execução já encerrada quando a outra ponta a recebe.

#### O que não vai para log nem para medida

Os dados da mensagem, do sinal, do erro e da escalação do Fim (`inputMappings`), e os dados que o nível encerrado guardava. Vão o Fim, o nível, o nome da declaração, os códigos, os ids e as contagens.

#### Painel local

Um quadro no painel "Execução", sem alarme (M1): términos por nível (T1). O `WARN` do efeito possível já aparece no quadro da parte 1.

#### Como conferir na pilha local, no fechamento

| Processo de prova                                                              | O que conferir                                                                                                                                           |
| ------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Término na raiz, com tarefa, timer, espera e "para cada" abertos em outro ramo | "Encerrada por término", com um fato de retirada por item e o motivo; `ScopeTerminated` com `process`; a tarefa fora da caixa; DLQ da `task-inbox` vazia |
| Término em subprocesso, com o processo de fora em curso                        | o fato com o nível; `ScopeTerminated` com `subprocess`; a execução segue                                                                                 |
| Término com atividade automática em voo                                        | `WARN` no `run-worker`, o fato do efeito possível e a linha do `activity-worker` com o mesmo `runId`                                                     |
| Término com uma filha de `cancel`, uma de `let-finish` e uma já encerrada      | a linha da espera com as contagens; na filha, a linha sem compensar e nenhum `run.compensation-started.v1`; "Filha já encerrada" para a terceira         |
| Término alcançado durante a pausa                                              | a linha do retido, e o encerramento só depois da retomada                                                                                                |
| Fim de mensagem, de sinal, de erro e de escalação, um por processo             | as linhas e medidas da parte 1 em quem recebe; incidente com `WARN` no erro sem captura                                                                  |
| Multiple End com mensagem, sinal, término e erro                               | os fatos na ordem da D08                                                                                                                                 |
| Nível sem Início e sem Fim                                                     | desfecho "Concluído", e nada conta em `ScopeTerminated`                                                                                                  |

#### Pontos em aberto de observabilidade

1. **Tipo e corpo do fato de escopo terminado** (T1): a seção 4.6 o cita sem nome. Proposta: `run.scope-terminated.v1`, com o Fim, o nível e as contagens. Falta dizer também se ele é gravado no término da raiz, ao lado do encerramento com `termination`.
2. **Filha que não encerra** (T1): a mãe espera sem prazo. Se uma filha ficar presa, a mãe aparece aberta com um término já alcançado, e só a linha da espera diz por quê. Falta decidir se a tela mostra "encerrando" e se há limite.
3. **O que o `activity-worker` escreve quando a tentativa é cancelada** (T1): é o ponto 4 da seção 4.11 da parte 2.
4. **Qual instância terminou num Sub-Process multi-instância** (T6): o índice do item no fato depende do desenho da parte 10.
5. **Fatos, linhas e medidas de cancelamento, compensação e transação** (T7): são da parte 13; a T7 só confere.

## 5. Fatias

Cada fatia é sub-issue da #160 e cabe num PR (até 100 commits); pela rule `local-ci-first`, as fatias prontas da mesma frente saem num PR só, com um `Closes #<n>` por issue, para não repetir a esteira. Todo requisito da parte aparece em uma única fatia (conferido por programa). Os casos de conformidade entram na suíte já existente em `CF/`, só para identificadores do índice `requirements.tsv`. Os demais são provados por teste do `core` (os de validação, como 02:02-142 e 10:10-183), do interpretador, do documento, do worker e e2e.

### T1. Terminate End Event

- **Objetivo:** A pessoa marca um Fim como término; ao chegar a ele, tudo o que está ativo no mesmo nível é encerrado na hora, sem compensação nem tratamento de eventos; na raiz, a execução encerra como concluída por término; no subprocesso, o subprocesso termina e o pai segue (D02).
- **Depende de:** P1-F1, P1-F4 (cancelamento da atividade automática) e P2-B1 (interrupção de atividade).
- **Estimativa:** 13.
- **Requisitos (14: 14 ausentes):** 01:01-126, 01:01-127, 01:01-128, 01:01-129, 01:01-470, 01:01-471, 01:01-593, 08:08-211, 10:10-016, 10:10-171, 10:10-315, 11:11-073, 11:11-126, 11:11-198.
- **Ordem dentro da fatia:** Definição e catálogo; validação; interpretador e casos; worker (retirada, filhas, atividade); contratos e serviços; painel; e2e.
- **Casos novos na suíte de conformidade (6):** 08:08-211, 10:10-016, 10:10-171, 10:10-315, 11:11-126, 11:11-198.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/EventDefinition.java (da P1), PG/NodeTypes.java, PG/RunStep.java, PG/RunSettle.java, PG/RunFlow.java, PG/RunState.java, PG/RunEffect.java, PG/RunCompiler.java.
  - Documento: PD/DocumentReader.java, PD/DocumentWriter.java.
  - Validação, publicação e simulação: PC/domain/model/EventRules.java (da P1), PC/domain/model/Simulation.java, PA/in/rest/SimulationEffectResponse.java, PA/in/rest/SimulationResponse.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java, RW/adapters/in/engine/RunWorkflow.java, RW/adapters/in/engine/EffectView.java, RW/adapters/in/engine/EffectViews.java, RW/adapters/in/engine/EffectTranslation.java, apps/backend/run/worker/src/test/resources/histories/terminate.json (novo), RC/domain/model/Closing.java, RC/domain/model/InterpreterEffect.java, RC/domain/model/ProcessRun.java, RC/domain/model/RunFact.java, RA/in/rest/RunResponse.java, RP/EventBodies.java, RP/RunParts.java, TK/WithdrawalReason.java.
  - Contratos: apps/backend/process/openapi/openapi.yaml, apps/backend/run/openapi/openapi.yaml, CT/schemas/run.closed.v1.json, CT/schemas/task.withdrawn.v1.json.
  - Painel: FE/properties/event-fields.tsx, FE/model/block-notation.ts, FE/block-symbol.tsx, FE/model/draft-reading.ts, FE/simulation-step-details.ts, FE/execucao/run-texts.ts, FS/shared/api/run-contract.ts, FS/shared/api/run-contract-readers.ts, FS/shared/api/process-simulation-contract.ts, FS/shared/api/process-simulation-readers.ts, FS/shared/process/timeline-text.ts, FS/shared/process/activity-text.ts.
  - E2E e documentação: E2E/process-terminate.spec.ts (novo), E2E/support/process-service/, E2E/support/run-service/, E2E/support/execution/, CF/EventCases.java, docs/adr/ (ADR novo, D02 a D11).
  - Observabilidade: fato de escopo terminado (`run.scope-terminated.v1`, proposta) em RC/domain/model/RunFact.java e RP/EventBodies.java, com o texto em `FS/shared/process`; linhas do término (efeito possível, espera das filhas, filha sem compensar, repetido e retido na pausa) em RW/adapters/in/engine/InterpreterWorkflow.java; medida `ScopeTerminated` (proposta) na gravação do fato, em `packages/run-persistence`; exemplos de `run.closed.v1` com `termination` e de `task.withdrawn.v1` com `terminated`; quadro dos términos no painel "Execução"; `terminate.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - O término grava um fato com o Fim, o nível e as contagens do que saiu, e cada retirada leva o motivo `terminated`; todos com texto na linha do tempo e teste.
  - A atividade automática cancelada escreve `WARN` com `run`, `operationId`, etapa, ativação e atividade, e o fato diz que o efeito pode ter ocorrido.
  - A mãe escreve uma linha `INFO` com quantas filhas espera e quantas seguem sozinhas; a filha escreve `INFO` com a mãe e quantas compensações deixaram de rodar; as duas provadas por teste.
  - O término repetido e o retido na pausa escrevem `INFO`, provado por teste.
  - Cada término conta uma vez em `ScopeTerminated`, com `level` igual a `process` ou `subprocess`, provado em `DynamoRunsMetricTest`.
  - Os exemplos dos dois contratos passam na validação, e o `task` que aceita `terminated` está implantado antes do worker.
  - `terminate.json` está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`; o painel mostra os términos por nível.

### T2. Message End Event, com dados

- **Objetivo:** O Fim envia uma Message declarada, com o dado de entrada montado por expressão, pelo mesmo caminho de envio do bloco de lançamento da parte 1.
- **Depende de:** P1-F4 (mensagem e envio), P1-F5 (correlação na entrega) e P1-F7 (operação, para D12).
- **Estimativa:** 8.
- **Requisitos (13: 11 ausentes, 2 parciais):** 01:01-118, 01:01-119, 01:01-120, 01:01-121, 01:01-382, 01:01-383, 01:01-384, 01:01-385, 01:01-386, 01:01-387, 10:10-004, 10:10-040, 10:10-156.
- **Ordem dentro da fatia:** Catálogo (entradas no Fim); validação; interpretador e casos; envio pela outbox; painel; e2e.
- **Casos novos na suíte de conformidade:** nenhum, porque a fatia não tem identificador no índice; a prova é pelos outros testes.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java, PG/NodeField.java, PG/RunSettle.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/EventRules.java (da P1), PC/domain/model/DataRules.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-end-results), apps/backend/run/worker/src/test/resources/histories/end-results.json (novo).
  - Contratos: apps/backend/process/openapi/openapi.yaml.
  - Painel: FE/properties/event-fields.tsx, FE/properties/data-mappings-editor.tsx, FE/model/block-notation.ts, FE/viewer/step-details.ts.
  - E2E e testes do interpretador: E2E/process-end-results.spec.ts (novo), E2E/support/process-service/, E2E/support/execution/, packages/process-graph/src/test/.
  - Observabilidade: nenhuma linha nem medida nova: o envio usa o fato e a mensagem da F4 da parte 1, e o resultado aparece em quem recebe. `end-results.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - A mensagem do Fim grava o fato com o nome dela e o do Fim, publica com o `traceparent` do item e conta em `MessageDeliveries` em quem recebe, provado por teste.
  - Os dados de `inputMappings` não aparecem em linha de log, provado por teste.
  - `end-results.json` está nas duas listas de replay.

### T3. Fim de erro, de escalação e de sinal

- **Objetivo:** Fecha o fim de erro, de escalação e de sinal como elementos próprios: catálogo, marcador, códigos obrigatórios, lançamento pelo Fim e prova por caso.
- **Depende de:** P1-F1 (erro), P1-F2 (escalação) e P1-F3 (sinal).
- **Estimativa:** 5.
- **Requisitos (15: 15 ausentes):** 01:01-181, 01:01-182, 01:01-183, 01:01-184, 01:01-224, 01:01-225, 01:01-226, 01:01-227, 01:01-238, 01:01-239, 01:01-240, 01:01-241, 02:02-142, 02:02-153, 10:10-170.
- **Ordem dentro da fatia:** Conferir o que a parte 1 entregou; completar o que faltar no Fim; casos; marcadores; e2e.
- **Casos novos na suíte de conformidade (1):** 10:10-170.
- **Arquivos por camada:**
  - Catálogo: PG/NodeTypes.java, PG/RunSettle.java.
  - Validação: PC/domain/model/EventRules.java (da P1).
  - Painel: FE/model/block-notation.ts, FE/block-symbol.tsx, FE/model/block-factory.ts, FE/model/block-notation-keywords.ts.
  - E2E: E2E/process-end-results.spec.ts (novo na T2), CF/EventCases.java.
  - Observabilidade: nenhuma linha nem medida nova: erro, escalação e sinal lançados pelo Fim usam os fatos, as linhas e as medidas da parte 1.
- **Critério de aceite de observabilidade:**
  - Cada um dos três fins grava o fato da parte 1 com o nome do Fim e o código ou o nome da declaração, provado por teste.
  - O Fim de erro sem captura abre o incidente e escreve o `WARN` com origem e código, provado por teste.
  - O sinal do Fim conta em `SignalBroadcastReach`, inclusive zero, provado por teste.

### T4. Multiple End Event e fluxos de mensagem

- **Objetivo:** O Fim aceita várias definições, inclusive término, todas acontecem na ordem de D08, o marcador vira pentágono e os fluxos de mensagem de saída exigem o resultado certo.
- **Depende de:** T1, T2, T3 e P1-F9 (colaboração definicional com messageFlows).
- **Estimativa:** 5.
- **Requisitos (6: 6 ausentes):** 01:01-388, 10:10-044, 10:10-172, 10:10-183, 10:10-184, 11:11-055.
- **Ordem dentro da fatia:** Ordem das definições no interpretador e casos; validação dos fluxos de mensagem; painel; e2e.
- **Casos novos na suíte de conformidade (2):** 10:10-172, 11:11-055.
- **Arquivos por camada:**
  - Interpretador: PG/RunSettle.java, PG/RunStep.java.
  - Validação: PC/domain/model/EventRules.java (da P1), PC/domain/model/GraphValidator.java.
  - Painel: FE/properties/event-fields.tsx, FE/model/block-notation.ts, FE/block-symbol.tsx.
  - E2E: E2E/process-end-results.spec.ts (novo na T2), CF/EventCases.java.
  - Observabilidade: nenhuma linha nem medida nova: cada definição usa o próprio fato, e a ordem deles mostra a da D08. Entram os textos dos códigos novos, como `end-message-flow-result`.
- **Critério de aceite de observabilidade:**
  - A linha do tempo de um Multiple End mostra um fato por definição, na ordem da D08, provado por teste.
  - O erro sem captura abre o incidente por último, com o `WARN`, e os outros resultados já aparecem como lançados, provado por teste.
  - Cada código novo de validação tem texto no painel, com teste.

### T5. Fim sem resultado e fim implícito

- **Objetivo:** Nível sem Início e sem Fim publica e executa: o nó sem saída encerra o caminho como um Fim sem resultado, com desfecho Concluído; com Início, o Fim continua obrigatório por regra explícita; o que já funciona no Fim sem resultado ganha prova por teste.
- **Depende de:** P3-F1 (processo sem Início).
- **Estimativa:** 5.
- **Requisitos (19: 4 ausentes, 15 atendidos):** 01:01-111, 01:01-112, 01:01-113, 01:01-324, 01:01-325, 01:01-326, 01:01-600, 10:10-043, 10:10-143, 10:10-144, 10:10-146, 10:10-147, 10:10-148, 10:10-149, 10:10-150, 10:10-151, 10:10-152, 10:10-154, 10:10-176.
- **Ordem dentro da fatia:** Validação; interpretador e casos; simulação e painel; e2e.
- **Casos novos na suíte de conformidade (2):** 10:10-151, 10:10-152. Já existem: 10:10-143, 10:10-144, 10:10-176.
- **Arquivos por camada:**
  - Interpretador: PG/RunSettle.java, PG/RunFlow.java, PG/RunStep.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/NodeRules.java, PC/domain/model/GraphValidator.java, PC/domain/model/GraphPaths.java, PC/domain/model/PairRules.java.
  - Painel: FE/model/connections.ts, FE/model/issues.ts, FE/simulation-trail-text.ts.
  - E2E: E2E/process-implicit-end.spec.ts (novo), CF/EventCases.java.
  - Observabilidade: nenhuma linha nem medida nova: o fim implícito encerra pelo caminho de hoje. Entram os textos dos códigos novos, como `missing-end`.
- **Critério de aceite de observabilidade:**
  - O nível sem Início e sem Fim encerra com o desfecho "Concluído" na linha do tempo, em `run.closed.v1` e na tela, provado por teste.
  - A escolha sem saída continua aparecendo como "Caminho sem continuação", provado por teste.
  - Cada código novo de validação tem texto no painel, com teste.

### T6. Conclusão da instância por nível

- **Objetivo:** A conclusão considera os inícios e o gateway instanciador, e o término em Sub-Process multi-instância encerra só a instância afetada.
- **Depende de:** T1, P3-F9 (Event-Based Gateway instanciador paralelo) e parte 10 (#165, Sub-Process multi-instância).
- **Estimativa:** 3.
- **Requisitos (3: 1 ausente, 2 parciais):** 10:10-313, 11:11-200, 11:11-201.
- **Ordem dentro da fatia:** Casos sobre o que a parte 3 e a parte 10 entregarem; ajuste do interpretador se um caso falhar; e2e.
- **Casos novos na suíte de conformidade (3):** 10:10-313, 11:11-200, 11:11-201.
- **Arquivos por camada:**
  - Interpretador: PG/RunFlow.java, PG/RunSettle.java.
  - E2E: E2E/process-terminate.spec.ts (novo na T1), CF/EventCases.java.
  - Observabilidade: nenhuma linha nem medida nova; se a parte 10 der o índice da instância, ele entra no fato de escopo terminado (T1).
- **Critério de aceite de observabilidade:**
  - O término num Sub-Process multi-instância mostra qual instância terminou e que as outras seguem, provado por teste.
  - A execução que espera os eventos do gateway instanciador paralelo mostra o que falta para concluir, provado por teste ou no e2e.

### T7. Os nove tipos: Cancel, compensação e Transaction

- **Objetivo:** Com Cancel End, Compensation End e Transaction entregues pela parte 13, prova que os nove tipos e o comportamento dos demais fins valem em todos os níveis.
- **Depende de:** T4 e parte 13 (#168, compensação e transação).
- **Estimativa:** 3.
- **Requisitos (10: 4 ausentes, 6 parciais):** 01:01-588, 01:01-598, 08:08-213, 10:10-153, 10:10-314, 11:11-007, 11:11-064, 11:11-129, 11:11-199, 11:11-203.
- **Ordem dentro da fatia:** Casos por tipo e por nível; marcadores que faltarem; e2e.
- **Casos novos na suíte de conformidade (5):** 08:08-213, 10:10-314, 11:11-129, 11:11-199, 11:11-203.
- **Arquivos por camada:**
  - Catálogo: PG/NodeTypes.java.
  - Painel: FE/model/block-notation.ts, FE/block-symbol.tsx.
  - E2E: E2E/process-end-results.spec.ts (novo na T2), CF/EventCases.java.
  - Observabilidade: nenhuma linha nem medida nova: as de cancelamento, compensação e transação são da parte 13; a fatia confere os nove tipos.
- **Critério de aceite de observabilidade:**
  - Cada um dos nove tipos de Fim grava um fato com texto na linha do tempo, provado por um caso por tipo.
  - O roteiro "Como conferir na pilha local" da seção 4.11 é percorrido com os nove tipos e anotado na issue.

### T8. Fim de Choreography

- **Objetivo:** O requisito descritivo fala do Fim de Process ou Choreography; fecha quando a coreografia existir.
- **Depende de:** partes 17 e 18 (coreografia).
- **Estimativa:** 1.
- **Requisitos (1: 1 parcial):** 01:01-581.
- **Ordem dentro da fatia:** Conferência depois da parte 18.
- **Casos novos na suíte de conformidade:** nenhum, porque a fatia não tem identificador no índice; a prova é pelos outros testes.
- **Arquivos por camada:**
  - Documentação: docs/adr/ (registro no ADR da parte 18).
  - Observabilidade: nada a observar: a fatia só registra a conferência no ADR da parte 18.
- **Critério de aceite de observabilidade:**
  - A conferência diz se o Fim da coreografia usa os fatos desta parte ou se a parte 18 criou os próprios.

## 6. Riscos

- As partes 1, 2 e 3 não estão na `main`: os nomes de arquivo, de tipo e de efeito marcados como delas podem mudar na implementação, e o desenho desta parte é reconferido no começo de cada fatia.
- A mãe precisa esperar as filhas antes de encerrar. Se encerrar antes, o `Request Cancel` pede o cancelamento, e a filha compensa. Pede teste com o ambiente de teste do Temporal.
- A regra de "passo que encerra" projeta a etapa como decidida. Se a ordem das conferências sair errada, a tarefa encerrada aparece como concluída por alguém.
- Cancelar atividade em voo não desfaz o efeito. O repasse do cancelamento à chamada HTTP e ao envio de e-mail no `activity-worker` não foi conferido.
- Término alcançado durante a pausa fica retido; as tarefas podem continuar visíveis até a retomada. A T1 precisa de um caso para isso.
- O enum de `task.withdrawn.v1` muda numa versão já publicada: a ordem de implantação (consumidor antes) evita a recusa.
- O fim implícito toca regras que a parte 3 (Início implícito) e a parte 6 (atividade sem saída) também tocam; a ordem combinada evita duas versões da mesma regra.
- T6, T7 e T8 deixam a parte aberta por muito tempo; a issue #160 fica em andamento até elas.

## 7. O que não foi conferido

- Nada foi executado: nenhum teste, build ou ambiente. As afirmações sobre o comportamento vêm da leitura do código.
- A branch da P1-F1 (`feat/GH-179-bpmn-errors`), em andamento, não foi lida.
- O OpenAPI do `backoffice-bff` e os arquivos de apoio do e2e não foram lidos.
- O tratamento do cancelamento no `activity-worker` além do `RecordHeartbeat` não foi lido.
- O comportamento do Camunda 8 vem da documentação, sem execução; outros motores não foram consultados.
- A versão 2.0.2 da especificação não foi obtida (P13-06).
- As estimativas são por comparação com as fatias das partes 1 e 2, sem medição.

## Anexo: os 81 requisitos, com estado, citação e fatia

| Requisito | Estado   | Elemento                                                                  | Citação                                                                                                                                                                                                                      | O que falta                                                                                                                                                                                      | Fatia |
| --------- | -------- | ------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----- |
| 01:01-111 | atendido | endEvent (None) [sub-classe Descriptive]                                  | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/NodeTypes.java:280 `private static NodeType end() {`                                                                                                                            | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 01:01-112 | atendido | endEvent (None) [sub-classe Descriptive]                                  | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/NodeTypes.java:280 `private static NodeType end() {`                                                                                                                            | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 01:01-113 | atendido | endEvent (None) [sub-classe Descriptive]                                  | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/NodeTypes.java:280 `private static NodeType end() {`                                                                                                                            | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 01:01-118 | ausente  | messageEndEvent [sub-classe Descriptive]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-119 | ausente  | messageEndEvent [sub-classe Descriptive]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-120 | ausente  | messageEndEvent [sub-classe Descriptive]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-121 | ausente  | messageEndEvent [sub-classe Descriptive]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-126 | ausente  | terminateEndEvent [sub-classe Descriptive]                                | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T1    |
| 01:01-127 | ausente  | terminateEndEvent [sub-classe Descriptive]                                | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T1    |
| 01:01-128 | ausente  | terminateEndEvent [sub-classe Descriptive]                                | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T1    |
| 01:01-129 | ausente  | terminateEndEvent [sub-classe Descriptive]                                | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T1    |
| 01:01-181 | ausente  | signalEndEvent [sub-classe Analytic]                                      | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim por sinal: o "Fim" não lança nada.                                                                                                                                                    | T3    |
| 01:01-182 | ausente  | signalEndEvent [sub-classe Analytic]                                      | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim por sinal: o "Fim" não lança nada.                                                                                                                                                    | T3    |
| 01:01-183 | ausente  | signalEndEvent [sub-classe Analytic]                                      | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim por sinal: o "Fim" não lança nada.                                                                                                                                                    | T3    |
| 01:01-184 | ausente  | signalEndEvent [sub-classe Analytic]                                      | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim por sinal: o "Fim" não lança nada.                                                                                                                                                    | T3    |
| 01:01-224 | ausente  | errorEndEvent [sub-classe Analytic]                                       | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de erro: o "Fim" não lança erro para o nível de fora.                                                                                                                                 | T3    |
| 01:01-225 | ausente  | errorEndEvent [sub-classe Analytic]                                       | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de erro: o "Fim" não lança erro para o nível de fora.                                                                                                                                 | T3    |
| 01:01-226 | ausente  | errorEndEvent [sub-classe Analytic]                                       | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de erro: o "Fim" não lança erro para o nível de fora.                                                                                                                                 | T3    |
| 01:01-227 | ausente  | errorEndEvent [sub-classe Analytic]                                       | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de erro: o "Fim" não lança erro para o nível de fora.                                                                                                                                 | T3    |
| 01:01-238 | ausente  | escalationEndEvent [sub-classe Analytic]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de escalação.                                                                                                                                                                         | T3    |
| 01:01-239 | ausente  | escalationEndEvent [sub-classe Analytic]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de escalação.                                                                                                                                                                         | T3    |
| 01:01-240 | ausente  | escalationEndEvent [sub-classe Analytic]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de escalação.                                                                                                                                                                         | T3    |
| 01:01-241 | ausente  | escalationEndEvent [sub-classe Analytic]                                  | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | Não há fim de escalação.                                                                                                                                                                         | T3    |
| 01:01-324 | atendido | endEvent (None) [sub-classe Common Executable]                            | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/NodeTypes.java:280 `private static NodeType end() {`                                                                                                                            | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 01:01-325 | atendido | endEvent (None) [sub-classe Common Executable]                            | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/NodeTypes.java:280 `private static NodeType end() {`                                                                                                                            | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 01:01-326 | atendido | endEvent (None) [sub-classe Common Executable]                            | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/NodeTypes.java:280 `private static NodeType end() {`                                                                                                                            | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 01:01-382 | ausente  | messageEndEvent [sub-classe Common Executable]                            | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-383 | ausente  | messageEndEvent [sub-classe Common Executable]                            | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-384 | ausente  | messageEndEvent [sub-classe Common Executable]                            | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-385 | ausente  | messageEndEvent [sub-classe Common Executable]                            | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-386 | ausente  | messageEndEvent [sub-classe Common Executable]                            | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-387 | ausente  | messageEndEvent [sub-classe Common Executable]                            | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                        | O fim não tem resultado de mensagem: o bloco "Fim" só tem desfecho, rótulo do desfecho e marco. Falta o tipo de fim, a mensagem, o dado de entrada e o envio na execução.                        | T2    |
| 01:01-388 | ausente  | terminateEndEvent [sub-classe Common Executable]                          | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T4    |
| 01:01-470 | ausente  | TerminateEventDefinition [sub-classe Common Executable, classes de apoio] | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T1    |
| 01:01-471 | ausente  | TerminateEventDefinition [sub-classe Common Executable, classes de apoio] | FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                    | Não há fim de término: o "Fim" encerra só o caminho dele, e não as demais fichas da instância. Falta o tipo de fim e o cancelamento de tudo o que está em andamento.                             | T1    |
| 01:01-581 | parcial  | End Event                                                                 | PG/NodeKind.java:28 `END("end", "Fim"),`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                                                       | Há o fim de caminho em processo; não há coreografia.                                                                                                                                             | T8    |
| 01:01-588 | ausente  | Event Cancel                                                              | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o documento...`; PG/NodeTypes.java:263 `private static NodeType exception() {`                                                                | Não há eventos do tipo Cancelamento.                                                                                                                                                             | T7    |
| 01:01-593 | ausente  | Event Terminate                                                           | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o documento...`; PG/NodeTypes.java:263 `private static NodeType exception() {`                                                                | Não há eventos do tipo Término.                                                                                                                                                                  | T1    |
| 01:01-598 | parcial  | End Event: result                                                         | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                       | O fim registra um desfecho próprio; não há os resultados do BPMN (mensagem, erro, sinal e demais).                                                                                               | T7    |
| 01:01-600 | atendido | End Event só lança                                                        | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; FE/model/conversion.ts:107 `end: ['outcome', 'outcomeLabel', 'milestone'],`                                                        | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 02:02-142 | ausente  | EndEvent com resultado Error                                              | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/NodeField.java:73 `"rejected", "cancelled", "expired", "other"),`                                                               | O Fim só tem desfecho, nome do desfecho e marco; falta o End Event de erro com Error e errorCode obrigatório, que lance o erro e seja capturado pela borda.                                      | T3    |
| 02:02-153 | ausente  | EndEvent com resultado Escalation                                         | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/NodeField.java:73 `"rejected", "cancelled", "expired", "other"),`                                                               | Falta o End Event de Escalation com escalationCode obrigatório que lance a Escalation.                                                                                                           | T3    |
| 08:08-211 | ausente  | EndEvent + TerminateEventDefinition em SubProcess                         | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o documento...`; PG/NodeKind.java:27 `SUBPROCESS("subprocess", "Subprocesso"),`                                                               | Falta o fim terminate encerrando o subprocesso de forma anormal.                                                                                                                                 | T1    |
| 08:08-213 | parcial  | EndEvent (demais tipos) em SubProcess                                     | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`                                                                          | Só o fim sem tipo (com desfecho); faltam os fins de mensagem, sinal, erro, escalonamento, compensação e os demais, com o comportamento de cada um.                                               | T7    |
| 10:10-004 | parcial  | ThrowEvent                                                                | PG/NodeTypes.java:281 `return new NodeType(NodeKind.END, NodeCategory.EVENTS, InputLimit.MANY...`; PG/NodeTypes.java:282 `OutputMode.NONE, List.of(),`                                                                       | O Fim só encerra com um desfecho; não há Result lançado, evento intermediário de lançamento nem transporte de informação entre escopos.                                                          | T2    |
| 10:10-016 | ausente  | TerminateEventDefinition: terminação                                      | PG/NodeTypes.java:281 `return new NodeType(NodeKind.END, NodeCategory.EVENTS, InputLimit.MANY...`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                  | Criar o Terminate End Event: encerrar todas as atividades e instâncias múltiplas do processo, sem compensação nem tratamento de eventos.                                                         | T1    |
| 10:10-040 | parcial  | ThrowEvent: herança de Event                                              | PG/NodeTypes.java:281 `return new NodeType(NodeKind.END, NodeCategory.EVENTS, InputLimit.MANY...`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                  | Só o Fim é evento de lançamento e não tem o modelo ThrowEvent (definições, entradas de dados, inputSet).                                                                                         | T2    |
| 10:10-043 | atendido | ThrowEvent sem EventDefinition (throw None)                               | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; FE/model/block-notation.ts:85 `bpmnName: 'Evento de fim',`                                                                         | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 10:10-044 | ausente  | ThrowEvent com mais de uma EventDefinition (throw Multiple)               | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                                     | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela.                                                                                     | T4    |
| 10:10-143 | atendido | EndEvent: consumo de token                                                | PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`; PG/RunSettle.java:70 `flow.endPath(place,`                                                                                                                        | nada; caso já na suíte                                                                                                                                                                           | T5    |
| 10:10-144 | atendido | Conclusão do Process: tokens consumidos                                   | PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`; PG/RunFlow.java:212 `addEffect(new RunEffect.ProcessFinished(outcome));`                                                                                                     | nada; caso já na suíte                                                                                                                                                                           | T5    |
| 10:10-146 | atendido | EndEvent: independência entre níveis                                      | PC/domain/model/GraphValidator.java:88 `List<ValidationIssue> issues = new ArrayList<>(startIssues(starts));`; PC/domain/model/GraphValidator.java:180 `List<ValidationIssue> found = validateLevel(inner, node, published,` | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 10:10-147 | atendido | Vários EndEvent no mesmo nível                                            | PG/NodeTypes.java:281 `return new NodeType(NodeKind.END, NodeCategory.EVENTS, InputLimit.MANY...`; PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`                                                                 | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 10:10-148 | ausente  | EndEvent: opcionalidade                                                   | PC/domain/model/NodeRules.java:90 `for (OutputPort port : Ports.outputsOf(node)) {`; PC/domain/model/NodeRules.java:92 `issues.add(unlinkedOutput(node, port));`                                                             | Toda saída tem de estar ligada, o que obriga o Fim; permitir nível sem End Event.                                                                                                                | T5    |
| 10:10-149 | ausente  | EndEvent implícito                                                        | PC/domain/model/NodeRules.java:90 `for (OutputPort port : Ports.outputsOf(node)) {`                                                                                                                                          | Não há End implícito; permitir elemento sem saída encerrando o caminho sem resultado.                                                                                                            | T5    |
| 10:10-150 | atendido | EndEvent exigido quando há StartEvent                                     | PC/domain/model/NodeRules.java:90 `for (OutputPort port : Ports.outputsOf(node)) {`; PC/domain/model/NodeRules.java:92 `issues.add(unlinkedOutput(node, port));`                                                             | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 10:10-151 | ausente  | Process sem EndEvent: fim de caminho                                      | PC/domain/model/NodeRules.java:90 `for (OutputPort port : Ports.outputsOf(node)) {`; PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`                                                                                          | Aceitar elementos sem Sequence Flow de saída como fim de caminho.                                                                                                                                | T5    |
| 10:10-152 | ausente  | Process sem EndEvent: conclusão                                           | PC/domain/model/NodeRules.java:90 `for (OutputPort port : Ports.outputsOf(node)) {`; PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`                                                                                          | Consumir o token ao concluir o último Flow Object quando não houver End Event.                                                                                                                   | T5    |
| 10:10-153 | parcial  | EndEvent: tipos (resultados) admitidos                                    | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/NodeField.java:73 `"rejected", "cancelled", "expired", "other"),`                                                               | Só existe o End None (com desfecho próprio); faltam Message, Escalation, Error, Cancel, Compensation, Signal, Terminate e Multiple.                                                              | T7    |
| 10:10-154 | atendido | EndEvent sem EventDefinition (None)                                       | PG/NodeTypes.java:281 `return new NodeType(NodeKind.END, NodeCategory.EVENTS, InputLimit.MANY...`; PG/RunSettle.java:70 `flow.endPath(place,`                                                                                | nada no comportamento; fora do índice da suíte, falta a prova por teste na fatia                                                                                                                 | T5    |
| 10:10-156 | ausente  | EndEvent + MessageEventDefinition                                         | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; IC/domain/model/WebhookEvent.java:14 `RUN_CLOSED("run.closed", 1);`                                                                | Criar o Message End Event que envia uma Message a um Participant; o webhook run.closed não é modelado no evento.                                                                                 | T2    |
| 10:10-170 | ausente  | EndEvent + SignalEventDefinition                                          | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                                     | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela.                                                                            | T3    |
| 10:10-171 | ausente  | EndEvent + TerminateEventDefinition                                       | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                                     | Criar o Terminate End Event: encerrar todas as atividades e instâncias múltiplas do processo, sem compensação nem tratamento de eventos.                                                         | T1    |
| 10:10-172 | ausente  | EndEvent com várias EventDefinitions (Multiple)                           | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                                     | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela.                                                                                     | T4    |
| 10:10-176 | atendido | EndEvent: sumidouro de tokens                                             | PG/RunSettle.java:70 `flow.endPath(place,`; PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`                                                                                                                                   | nada; caso já na suíte                                                                                                                                                                           | T5    |
| 10:10-183 | ausente  | EndEvent: resultado com Message Flow de saída                             | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lan...`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                       | Exigir Result Message ou Multiple quando o End tiver Message Flow de saída.                                                                                                                      | T4    |
| 10:10-184 | ausente  | EndEvent: resultado com mais de um Message Flow                           | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lan...`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                       | Exigir Result Multiple quando houver mais de um Message Flow de saída.                                                                                                                           | T4    |
| 10:10-313 | parcial  | Process: condições de conclusão da instância                              | PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`; PG/RunFlow.java:212 `addEffect(new RunEffect.ProcessFinished(outcome));`                                                                                                     | A execução conclui quando não restam fichas; a condição sobre o Parallel Gateway instanciador não existe.                                                                                        | T6    |
| 10:10-314 | parcial  | EndEvent: comportamento ao chegar o token                                 | PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`; PG/RunSettle.java:70 `flow.endPath(place,`                                                                                                                        | Ao chegar ao Fim só se registra o desfecho; não há envio de Message, emissão de Signal nem os demais resultados.                                                                                 | T7    |
| 10:10-315 | ausente  | EndEvent + TerminateEventDefinition: término anormal                      | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                                     | Criar o Terminate End Event: encerrar todas as atividades e instâncias múltiplas do processo, sem compensação nem tratamento de eventos.                                                         | T1    |
| 11:11-007 | ausente  | CancelEventDefinition e TerminateEventDefinition                          | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome que o documento...`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                     | Criar CancelEventDefinition e TerminateEventDefinition (sem atributos próprios); os efeitos estão nos requisitos de fim e de transação.                                                          | T7    |
| 11:11-055 | ausente  | EndEvent + várias EventDefinitions (Multiple)                             | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                                                                                     | Fim com várias definições, executando todas as consequências.                                                                                                                                    | T4    |
| 11:11-064 | parcial  | EndEvent sem EventDefinition                                              | PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`                                                                          | O Fim sem definição executa na raiz e no subprocesso embutido; falta o subprocesso do tipo Transaction (e os demais tipos), onde ele também vale.                                                | T7    |
| 11:11-073 | ausente  | TerminateEventDefinition                                                  | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`                                                                          | Criar a TerminateEventDefinition do Fim.                                                                                                                                                         | T1    |
| 11:11-126 | ausente  | EndEvent + TerminateEventDefinition                                       | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`                                                                          | Fim Terminate que termina todas as atividades ativas do processo (tarefas, timers, chamadas e incidentes).                                                                                       | T1    |
| 11:11-129 | parcial  | EndEvent: demais tipos                                                    | PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                                                      | O Fim sem definição conclui o caminho e a instância ou o subprocesso terminam quando não resta ficha; não há nenhum comportamento por definição (mensagem, sinal, erro, escalação, compensação). | T7    |
| 11:11-198 | ausente  | EndEvent + Terminate no nível de Process                                  | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`                                                                          | Fim Terminate que encerra a instância de forma anormal sem afetar outras.                                                                                                                        | T1    |
| 11:11-199 | ausente  | EndEvent (demais tipos) no nível de Process: comportamento                | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunFlow.java:178 `void endPath(RunPlace place, RunStep.Outcome ending) {`                                                       | Comportamento dos fins com definição no nível do processo (enviar mensagem, sinal, erro, escalação).                                                                                             | T7    |
| 11:11-200 | parcial  | Conclusão da instância de Process                                         | PG/RunFlow.java:207 `if (!tokens.isEmpty()) {`; PG/RunFlow.java:212 `addEffect(new RunEffect.ProcessFinished(outcome));`                                                                                                     | A instância conclui quando não resta ficha, com um só Início; falta a condição sobre vários Início e gateway de eventos inicial, que não existem.                                                | T6    |
| 11:11-201 | ausente  | EndEvent + Terminate no nível de Sub-Process                              | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunSettle.java:68 `if (step.kind() == NodeKind.END) {`                                                                          | Fim Terminate em subprocesso, que encerra só a instância dele (inclusive só a instância afetada na multi-instância).                                                                             | T6    |
| 11:11-203 | ausente  | EndEvent (demais tipos) no nível de Sub-Process: comportamento            | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MILESTONE,`; PG/RunSettle.java:186 `boolean finished = token.state() == RunToken.State.SCOPE`                                                   | Comportamento dos fins com definição dentro de subprocesso.                                                                                                                                      | T7    |
