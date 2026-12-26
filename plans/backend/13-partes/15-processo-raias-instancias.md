# Entrega 13, parte 15 (#170): processo, raias e instâncias

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo do repositório foi alterado.

## Escopo revisto em 25/12/2026

O mantenedor trocou o critério da entrega: em vez da especificação inteira, vale o uso prático em processos internos de empresas. A entrega 13 termina na primeira etapa. A segunda etapa e o que saiu estão na milestone "BPMN: próximas etapas". O desenho abaixo continua valendo como referência; onde ele pede mais do que esta tabela, vale a tabela.

| Fatia | Nome                                                    | Situação       | Pontos | O que fica, ou por que saiu                                                                                                                                        |
| ----- | ------------------------------------------------------- | -------------- | -----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| F1    | Raia na forma do BPMN (retângulo fechado e rótulo)      | Na `main`      |      - | -                                                                                                                                                                  |
| F10   | Atividade não modelada (tarefa avulsa)                  | Primeira etapa |      5 | "Faltou um documento": quem conduz abre uma tarefa a mais naquela execução. Fica: a tarefa avulsa, com histórico. Sai: a dependência de processo aberto e fechado. |
| F4    | Raias horizontais e em matriz                           | Segunda etapa  |      5 | O desenho de outras ferramentas costuma vir na horizontal, e aqui a raia é vertical. Fica: escolher a direção. Sai: matriz.                                        |
| F2    | Atributos da instância nas expressões (processo.estado) | Fora           |      - | Nenhuma condição real pergunta se o próprio processo está ativo.                                                                                                   |
| F3    | Conjuntos de raias, sub-raias e raias em subprocesso    | Fora           |      - | A raia de hoje atende. Perdem-se raias dentro de raias (cinco requisitos da Descriptive); a importação as achata, com aviso.                                       |
| F5    | Elemento de partição da raia                            | Fora           |      - | Sai com a 9.3 e a F3.                                                                                                                                              |
| F6    | Tipos de processo: processType e isExecutable           | Fora           |      - | Processo que nunca executa: o rascunho já serve de documentação.                                                                                                   |
| F7    | Processo público                                        | Fora           |      - | Processo público: sem uso fora da troca formal entre empresas.                                                                                                     |
| F8    | supports: um processo apoia outro                       | Fora           |      - | Idem.                                                                                                                                                              |
| F9    | isClosed: interações não modeladas                      | Fora           |      - | Idem.                                                                                                                                                              |
| F11   | Auditing, Monitoring e atributos de FlowElement         | Fora           |      - | Linha do tempo, medidas e trace já existem.                                                                                                                        |
| F12   | Atividade sem Sequence Flow de entrada                  | Fora           |      - | Quem modela liga ao Início.                                                                                                                                        |
| F13   | Estado da instância e instâncias de escopo              | Fora           |      - | A tela já mostra a situação da execução.                                                                                                                           |

## 1. Resumo

- Requisitos da parte: 93. Ausentes: 47. Parciais: 34. Atendidos: 12. Nenhum estado mudou em relação à lista de 24/12.
- A plataforma não tem, no código, `LaneSet`, sub-raias, matriz, `partitionElement`, `processType`, `isExecutable`, `isClosed` de processo (o `ProcessRun.isClosed` que existe diz que a execução foi encerrada), `supports`, `Auditing`, `Monitoring` nem instância de escopo como entidade. A raia é `id` e `name` (`PG/Lane.java:9` `public record Lane(String id, String name) {`) e o desenho é uma lista plana (`PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`).
- Divisão: 13 fatias, soma de 110 pontos, contra os 13 registrados para a parte (D33 e D43).
- **Observabilidade** acrescentada em 24/12/2026, depois da cobrança do mantenedor: a seção 4.11, um item em cada fatia e as decisões D34 a D43. O total era de 108 pontos; só a F2 mudou, de 3 para 5.
- Dependência do plano (parte 9, #164): só a F5 (04:04-172, 173, 176 e 177) precisa dela, pelo `Resource`. Os outros 89 requisitos não dependem. A F1 pode começar já; a F2 também, com um arquivo dentro de `properties/`. As demais esperam o merge da F1 da jarvis (#179), porque mexem em `Graph.java`, `DocumentReader.java`, `DocumentWriter.java`, `document.ts` e `properties/`.
- A premissa da divisão entre as sessões não se confirma por inteiro: as raias e os atributos do processo moram em arquivos que o primeiro pacote da jarvis altera. Nenhuma fatia da parte 15, além da F1, fica fora deles.
- Há catorze decisões que só o mantenedor fecha: D02, D07, D08, D10, D20, D21, D22, D24, D32, D33 e, da observabilidade, D34, D35, D36 e D37. Cada uma tem a recomendada, que vale enquanto ele não responder.

| Fatia | Título                                                  | Requisitos | Pontos | Depende de                                                                                                                                                                        | Toca arquivos da jarvis |
| ----- | ------------------------------------------------------- | ---------: | -----: | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------- |
| F1    | Raia na forma do BPMN (retângulo fechado e rótulo)      |          3 |      2 | nenhuma                                                                                                                                                                           | não                     |
| F2    | Atributos da instância nas expressões (processo.estado) |          1 |      5 | nenhuma (os valores além de Active chegam com as partes que criam os estados, ver F13); mexe nos mesmos arquivos de expressão da fatia 9.5 (raiz atividades): uma depois da outra | sim                     |
| F3    | Conjuntos de raias, sub-raias e raias em subprocesso    |         22 |     13 | F1 da parte 1 (#179) na main; F1 desta parte                                                                                                                                      | sim                     |
| F4    | Raias horizontais e em matriz                           |          6 |      8 | F3 desta parte; parte 16 para o que depende de Pool                                                                                                                               | sim                     |
| F5    | Elemento de partição da raia                            |          4 |      8 | F3 desta parte; fatias 9.3 (Resource declarado) e 9.4 (ResourceRole nos nós) da parte 9 (#164); outros tipos entram com as partes 1 (F7), 16 e 19                                 | sim                     |
| F6    | Tipos de processo: processType e isExecutable           |         14 |     13 | F1 da parte 1 (#179) na main; usa o membro process da fatia 9.7 (ou o cria, se vier antes)                                                                                        | sim                     |
| F7    | Processo público                                        |          6 |      8 | F6 desta parte; parte 16 para usar o público num Pool; parte 4 para o temporizador por definição de evento; D20                                                                   | sim                     |
| F8    | supports: um processo apoia outro                       |          7 |      8 | F6 e F7 desta parte; F4 da parte 1 (#182) para Receive Task e mensagens; parte 4 para o lançamento de mensagem; D21                                                               | sim                     |
| F9    | isClosed: interações não modeladas                      |          5 |      8 | F6 desta parte; F3 e F4 da parte 1 (#181, #182) para sinais e mensagens; D24                                                                                                      | sim                     |
| F10   | Atividade não modelada (tarefa avulsa)                  |          1 |      8 | F9 desta parte; F1 da parte 1 (#179); D22                                                                                                                                         | sim                     |
| F11   | Auditing, Monitoring e atributos de FlowElement         |         14 |     13 | F6 desta parte; D02, D07 e D08; parte 19 para categoryValueRef e documentation dos elementos; parte 20 para a forma XML                                                           | sim                     |
| F12   | Atividade sem Sequence Flow de entrada                  |          2 |      3 | F1 da parte 3 (Início implícito, jarvis); F1 da parte 1 (#179); exceções fecham com as partes 11 e 13                                                                             | sim                     |
| F13   | Estado da instância e instâncias de escopo              |          8 |     13 | F2 desta parte; partes 1, 2, 5, 10, 11 e 13 para os estados; partes 14, 16, 17 e 18 para o conteúdo do escopo                                                                     | sim                     |
| Total |                                                         |         93 |    110 |                                                                                                                                                                                   |                         |

Abreviações de caminho usadas neste documento:

| Sigla | Caminho                                                                                    |
| ----- | ------------------------------------------------------------------------------------------ |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`      |
| PP    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out`   |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`             |
| CEL   | `packages/process-cel/src/main/java/dev/processplatform/process/cel`                       |
| CF    | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`       |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`                 |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`                  |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                         |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                          |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                     |
| BC    | `apps/backend/board/core/src/main/java/dev/processplatform/board/core`                     |
| BA    | `apps/backend/board/src/main/java/dev/processplatform/board/adapters`                      |
| IC    | `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`         |
| TK    | `apps/backend/task/core/src/main/java/dev/processplatform/task/core`                       |
| CT    | `packages/contracts`                                                                       |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                      |
| SCSS  | `apps/frontend/backoffice/src/scss`                                                        |
| TF    | `infra/terraform/envs/local/data/main.tf`                                                  |
| SPEC  | `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`                                     |
| ADR   | `docs/adr`                                                                                 |
| GUIA  | `docs/guides`                                                                              |
| OB    | `packages/outbox/src/main/java/dev/processplatform/outbox`                                 |
| RE    | `packages/rest-errors/src/main`                                                            |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`               |
| TP    | `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`             |
| RWT   | `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker`                     |
| TX    | `apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer`               |
| IA    | `apps/backend/integration/src/main/java/dev/processplatform/integration/adapters`          |
| IX    | `apps/backend/integration/consumer/src/main/java/dev/processplatform/integration/consumer` |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                           |
| SH    | `apps/frontend/backoffice/src/shared`                                                      |
| INT   | `apps/frontend/backoffice/src/app/(painel)/administracao/integracoes`                      |
| OST   | `infra/terraform/modules/observability-stack`                                              |

## 2. Conferência do estado na `main`

Como foi feita:

1. A conferência da parte (`conferencia-15/conferencia.json`, no mesmo diretório deste arquivo) releu os 93 requisitos na `main` em `8adf06af9`: 12 atendidos, 34 parciais, 47 ausentes, 444 citações de código, nenhuma divergente.
2. Este desenho releu os caminhos que as decisões tocam (modelo, documento, validação, publicação, partida, webhooks, expressões e painel) e conferiu por script as próprias citações de código e do texto da especificação.
3. Não achei erro na conferência. Acrescento três fatos que mudam o desenho (abaixo, marcados com "novo").

O que a plataforma tem hoje:

| Grupo                 | O que existe                                                             | Citação                                                                                                                                                                                                                                                | O que falta                                                     |
| --------------------- | ------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------- |
| Raia no modelo        | `id` e `name`, uma lista só, no nível principal                          | `PG/Graph.java:10` `subprocesso é outro, sem raias`                                                                                                                                                                                                    | `LaneSet`, sub-raias, matriz, partition element, `flowNodeRefs` |
| Pertença à raia       | `laneId` no nó                                                           | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                                                                                                                                                          | lista na raia; evento preso e subprocesso                       |
| Documento             | versão 2, `lanes` obrigatório, canvas interno sem raias                  | `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));` e `PD/DocumentReader.java:65` `return Graph.of(nodes, edges);`                                                                                    | `laneSets` por nível e o membro `process`                       |
| Forma canônica        | `lanes` entra no hash; `laneId` no nó                                    | `PC/domain/model/CanonicalGraph.java:47` `members.put("lanes", array(lanes(graph.lanes())));`                                                                                                                                                          | membros novos só quando houver conteúdo                         |
| Papel da etapa        | campo Papel ou nome da raia                                              | `PG/RunCompiler.java:114` `private static String roleOf(Level level, Node node) {`                                                                                                                                                                     | regra para vários conjuntos                                     |
| Atribuição da tarefa  | responsável e responsável do cartão; a raia não atribui                  | `RW/adapters/in/engine/EffectViews.java:56` `assigneeOf(open.assignee(), cardAssignee),`                                                                                                                                                               | decisão D10                                                     |
| Atividade sem entrada | erro de publicação                                                       | `PC/domain/model/NodeRules.java:73` `if (node.type().input() != InputLimit.NONE && incoming.isEmpty()) {`                                                                                                                                              | instanciar com o processo                                       |
| Começo da execução    | uma ficha no Início                                                      | `PG/Interpreter.java:27` `RunPlace start = RunPlace.in(plan, null, plan.startId());`                                                                                                                                                                   | várias fichas                                                   |
| Expressões            | só `etapas`, `entrada` e `formulario`                                    | `CEL/CelExpressionEngine.java:79` `: List.of(STEPS_ROOT, INPUT_ROOT);`                                                                                                                                                                                 | `processo.estado`                                               |
| Partida               | recusa só versão ausente ou desativada                                   | `RC/domain/model/ProcessRun.java:274` `private static Optional<String> startRefusal(` e `BC/domain/model/BindingActivation.java:104` `private void refuseProcess(BindingTerms terms, List<FieldRefusal> refusals) {`                                   | recusar processo não executável                                 |
| Webhooks              | `task.decided` e `run.closed` saem sempre                                | `IC/domain/model/WebhookEvent.java:13` `TASK_DECIDED("task.decided", 1),` e `IC/application/service/FanOutEvent.java:67` `return subscriptions.listIn(event.workspace())`                                                                              | respeitar `isClosed`                                            |
| Entrada externa       | sinal sem espera é recusado                                              | `RC/application/service/DeliverExternalSignal.java:71` `return refused(Refused.Reason.ACTIVATION_NOT_WAITING);`                                                                                                                                        | interação não modelada                                          |
| Estado da execução    | `active`, `paused`, `cancelling`, `closed` e causa                       | `RC/domain/model/Lifecycle.java:8` `ACTIVE("active"),` e `RC/domain/model/Closing.java:19` `COMPLETED("completed"),`                                                                                                                                   | `state` do BPMN e instâncias de escopo                          |
| Forma da raia         | duas linhas verticais de 8000 px e nome sobre uma linha                  | `FE/lanes-layer.tsx:13` `const LANE_DEPTH = 8000;`, `SCSS/_custom.scss:557` `border-right: 1px solid var(--cui-border-color);` e `SCSS/_custom.scss:565` `border-bottom: 1px solid var(--cui-border-color);`                                           | retângulo fechado e rótulo sem linha                            |
| Tela das raias        | criar, renomear, ordenar, largura; sem remover; só no processo principal | `FE/process-editor.tsx:101` `<LanesEditor lanes={editor.lanes} commands={editor} />` e `FE/process-editor.tsx:231` `lanes={editor.path.length === 0 ? editor.lanes : []}`                                                                              | árvore de conjuntos                                             |
| Suíte de conformidade | casos de raia e de instância                                             | `CF/ProcessCases.java:46` `"A raia não muda o caminho da execução",`, `CF/ProcessCases.java:49` `"O nome da raia vira o papel da etapa que não declara um",`, `CF/ProcessCases.java:55` `"A instância não conclui uma etapa fora da ordem do modelo",` | 22 requisitos de execução sem caso                              |

Fatos novos:

- **Novo**: a validação recusa qualquer raiz de expressão que não seja `etapas`, `entrada` ou `formulario`. Sem mudar isto, `processo.estado` não publica: `PC/domain/model/ExpressionFinding.java:62` `return error("\"" + root + "\" não é um dado conhecido; use "`.
- **Novo**: publicar compara o hash da revisão com o do grafo lido e lança `IllegalArgumentException` se diferir (`PC/domain/model/ProcessDefinition.java:164` `private static void requireSameGraph(DraftRevision draft, Graph graph) {`). A forma canônica das raias de hoje não pode mudar (D12).
- **Novo**: o painel grava o rascunho só com `version`, `lanes` e `graph` (`FE/model/draft.ts:74` `lanes: document.lanes,`; `FE/model/draft.ts:215` `if (!Array.isArray(lanes) || !lanes.every(isLane)) {`). Membro novo no documento precisa entrar no modelo do painel na mesma fatia, ou é perdido no salvamento. O serviço, ao contrário, preserva chave desconhecida (`PD/GraphDocument.java:21` `public record GraphDocument(Graph graph, ObjectNode document) {`).

Dependências entre partes que a conferência e a leitura dos rascunhos das partes 1 a 5 mostram:

- A parte 6 (`isImmediate`) precisa do `isExecutable` desta parte: 04:04-189 e 03:03-113 falam do processo não executável.
- As partes 4 e 5 decidiram exigir `escalationCode` e `errorCode` em toda publicação porque `isExecutable` não existia (`tmp/bpmn-13/partes/04-eventos-intermediarios.md:84` `#### D02. 02:02-154`; `tmp/bpmn-13/partes/05-eventos-de-fim.md:81` `#### D01. errorCode e escalationCode`). Quando a F6 entrar, essas recusas passam a valer só para o executável.
- A parte 3 (F1) entrega o Início implícito e a ficha do nó sem entrada (`tmp/bpmn-13/partes/03-inicio-por-evento.md:469` `### F1. Vários Inícios, Início implícito e escolha do Início`), de que a F12 parte.

## 3. Decisões

Cada decisão traz as opções, a recomendada, o porquê e a fonte. As linhas `L` são do texto da especificação. Nenhuma está tomada: vale depois de registrada no relatório de decisões da entrega.

### 3.1 Pontos em que o texto da especificação pede decisão (10 pontos, 8 decisões)

#### D01. 01:01-569: a Lane é subdivisão do Process ou do Pool?

- **Opções:**
  - A. A Lane pertence ao Process (ou SubProcess) por um LaneSet e é desenhada dentro do Pool quando houver um (parte 16). Ganha: segue o diagrama de classes e o XSD e funciona sem Pool. Perde: a frase da Table 7.2 fica só como regra de desenho.
  - B. A Lane pertence ao Pool. Ganha: segue a Table 7.2 ao pé da letra. Perde: processo privado sem Pool não teria raias, e as raias de hoje deixariam de existir.
- **Escolhida:** A (recomendada).
- **Por quê:** O capítulo 10.7 diz que a Lane fica num LaneSet e o LaneSet num Process; a Table 7.2 resume o desenho.
- **Fonte:** `SPEC:14152` `Figure 10.126 shows the Lane class diagram.`; `SPEC:14065` `A Lane is a sub-partition within a Process (often within a Pool)`; Table 7.2 (L3177).

#### D02. 03:03-022 e 023 contra 04:04-202 e 205: onde valem Auditing e Monitoring

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. No Process e em todo FlowElement (nós e ligações). Ganha: atende 04:04-202 e 205, o XSD tFlowElement e o gancho do processo. Perde: a cláusula 'recusar fora do processo' escrita no 'Falta' de 03:03-022 e 023 não é implementada.
  - B. Só no Process, recusando nos elementos. Ganha: segue a descrição do atributo (L5003 a L5007). Perde: 04:04-202 e 205 ficam sem atender e o XSD tFlowElement é contrariado.
  - C. No Process e nos elementos, com os dados do elemento ignorados na execução. Ganha: aceita o XSD. Perde: atributo sem efeito, o que a definição de 24/12 não permite.
- **Escolhida:** A (recomendada).
- **Por quê:** Duas linhas normativas (10.9 e 10.10) e o XSD pedem os elementos; a descrição de 8.3.7 é a única em contrário. É mudança de escopo de um requisito confirmado, e por isso o mantenedor fecha.
- **Fonte:** `SPEC:5003` `auditing: Auditing [0..1] A hook for specifying audit related properties. Auditing can only be`; `SPEC:14301` `This element is used by FlowElements and Process.`; `SPEC:14313` `This element is used by FlowElements and Process.`; XSD tFlowElement (L5490).

#### D03. 04:04-128: valor de isExecutable ausente

- **Opções:**
  - A. Ausente vale verdadeiro no processo None ou Private, e falso no Public. Ganha: as versões e os rascunhos de hoje continuam executáveis. Perde: o padrão é escolha da plataforma, porque a tabela não dá um.
  - B. Ausente vale falso em todos. Ganha: regra única. Perde: todo processo publicado hoje deixaria de iniciar.
  - C. Exigir o valor na publicação. Ganha: nada implícito. Perde: todo rascunho existente passa a não publicar.
- **Escolhida:** A (recomendada).
- **Por quê:** É o comportamento de hoje, e o texto fixa só o caso do processo público.
- **Fonte:** `SPEC:7371` `For public Processes, no value has the same semantics as if the value`; `PC/domain/model/ProcessVersion.java:42` `VersionState.ACTIVE, Semantics.CURRENT);`.

#### D04. 04:04-132: 'The value MAY not be true' para processo público

- **Opções:**
  - A. Proibir: publicação recusa Public com isExecutable verdadeiro. Ganha: coerente com 'ausente vale falso' e com a recomendação da lista. Perde: leitura mais estrita de um MAY mal redigido.
  - B. Permitir com aviso. Ganha: não recusa nada. Perde: um processo público poderia iniciar execução.
- **Escolhida:** A (recomendada).
- **Por quê:** O processo público mostra só o que interessa a quem é de fora e não descreve a execução.
- **Fonte:** `SPEC:7372` `were false. The value MAY not be true for public Processes.`; `SPEC:7345` `A public Process shows only those flow elements that are relevant to`.

#### D05. 04:04-173: partition element do mesmo tipo quando ele é opcional

- **Opções:**
  - A. Por LaneSet: ou nenhuma raia tem partition element, ou todas têm, do mesmo tipo. Ganha: cumpre o MUST e mantém as raias de hoje (nenhuma tem). Perde: não há conjunto misto.
  - B. Exigir o mesmo tipo só entre as raias que têm, aceitando mistura. Ganha: mais flexível. Perde: o MUST diz todas as raias.
  - C. Exigir partition element em toda raia. Ganha: literal. Perde: todo processo com raias de hoje deixa de publicar.
- **Escolhida:** A (recomendada).
- **Por quê:** É a recomendação da própria lista e a única que cumpre o MUST sem quebrar o que existe.
- **Fonte:** `SPEC:14179` `a single LaneSet MUST define partition element of the same type`.

#### D06. 04:04-176 e 177: partitionElement e partitionElementRef têm a mesma descrição

- **Opções:**
  - A. Os dois: um elemento contido na raia (por valor) e uma referência por id a um elemento do documento; a publicação aceita só um dos dois por raia. Ganha: atende os dois atributos sem valor ambíguo. Perde: mais estrito que o XSD, que deixa os dois; a importação (parte 20) precisa escolher a referência.
  - B. Só a referência. Ganha: um caminho só. Perde: 04:04-176 fica sem atender.
  - C. Os dois na mesma raia, a referência vence. Ganha: igual ao XSD. Perde: um valor gravado que não tem efeito.
- **Escolhida:** A (recomendada).
- **Por quê:** O XSD declara um elemento contido e um atributo por referência, que são as duas formas.
- **Fonte:** `SPEC:14390` `<xsd:element name="partitionElement" type="tBaseElement" minOccurs="0" maxOccurs="1"/>`; XSD tLane, atributo partitionElementRef (L14396).

#### D07. 04:04-203: quais são os atributos de Auditing da plataforma

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Só atributos de extensão (nome e valor definidos por quem modela), gravados em cada registro da linha do tempo do elemento. Ganha: usa o mecanismo que o texto cita e nada mais. Perde: o gancho não muda comportamento.
  - B. A mais dois atributos da plataforma: recordData (a linha do tempo guarda os valores de entrada e de saída da etapa) e requireReason (decidir a tarefa exige justificativa). Ganha: efeito real na execução e na tela. Perde: extensão da plataforma a manter; guardar valores pede cuidado com dado pessoal.
  - C. B mais prazo de retenção e mascaramento de campos. Ganha: trilha completa. Perde: ciclo de vida de dado novo no armazenamento e custo.
- **Escolhida:** B (recomendada).
- **Por quê:** O XSD tAuditing só estende tBaseElement; sem um atributo com efeito, o requisito fica conceitual. A decisão é de produto.
- **Fonte:** `SPEC:14302` `attributes is out of scope of this specification. BPMN 2.0 implementations can define their own set`; `SPEC:14364` `<xsd:complexType name="tAuditing">`.

#### D08. 04:04-206: quais são os atributos de Monitoring da plataforma

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Só atributos de extensão, gravados na linha do tempo. Ganha: nada de regra nova. Perde: o gancho não muda comportamento.
  - B. A mais expectedDuration (ISO 8601) no processo e no elemento: a execução marca e lista o que passou do esperado. Ganha: efeito visível sem infraestrutura nova. Perde: não há série histórica.
  - C. B mais métricas emitidas para o painel de observabilidade (ADR 0051). Ganha: gráficos e alertas. Perde: rótulo de métrica por processo e por elemento tem cardinalidade alta, e o ambiente de métricas é só local hoje.
- **Escolhida:** B (recomendada).
- **Por quê:** Monitoramento sem comparação com um esperado não informa nada; B mede sem criar série nova. A decisão é de produto.
- **Fonte:** `SPEC:14314` `attributes is out of scope of this specification. BPMN 2.0 implementations can define their own set`; `SPEC:14423` `<xsd:complexType name="tMonitoring">`; ADR 0051.
- **Ver também:** a D36, que propõe a medida com o formato que a base já tem.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D09. SubProcess tem LaneSet próprio, e ele muda quem executa? (subprocessos-chamadas-transacoes#5)

- **Opções:**
  - A. Sim, o canvas do subprocesso tem os próprios LaneSets, e a raia não atribui a tarefa (igual ao nível principal). Ganha: segue o XSD tSubProcess e o texto de que a raia não tem uso definido. Perde: nada do que existe.
  - B. Não: raias só no processo principal. Ganha: nada a mudar. Perde: 03:03-030 e 04:04-089 ficam sem atender.
- **Escolhida:** A (recomendada).
- **Por quê:** FlowElementsContainer tem laneSets 0..*, e só a coreografia fica de fora.
- **Fonte:** `SPEC:5044` `LaneSets are not used for Choreographies or Sub-Choreographies.`; `SPEC:9649` `<xsd:complexType name="tSubProcess">` (com laneSet na L9653); `SPEC:14101` `BPMN does not specify the usage of Lanes.`.

#### D10. A raia passa a atribuir a tarefa?

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Não. A raia segue como organização; o nome dela continua sendo o texto do papel da etapa, e quem atribui é o campo Responsável e os recursos (parte 9). O texto da tela deixa de dizer 'uma raia por papel responsável'. Ganha: o BPMN não dá uso definido à raia, e a execução não muda. Perde: quem espera que a raia distribua a tarefa precisa usar o Responsável.
  - B. Raia com partition element de papel ou pessoa vira responsável padrão das tarefas humanas sem responsável. Ganha: a raia passa a valer na execução. Perde: regra da plataforma fora do BPMN e sobreposta à parte 9.
- **Escolhida:** A (recomendada).
- **Por quê:** Hoje a execução real já não atribui pela raia, e o texto deixa o uso da raia com quem modela. É decisão de produto.
- **Fonte:** `SPEC:14101` `BPMN does not specify the usage of Lanes.`; `RW/adapters/in/engine/EffectViews.java:56` `assigneeOf(open.assignee(), cardAssignee),`; `FE/properties/lanes-editor.tsx:90` `Raias por papel responsável: criar, renomear, mudar a ordem e a largura`.

#### D11. Onde moram os atributos do processo

- **Opções:**
  - A. No documento do processo, no membro novo process que a parte 9 propõe para process.resources (D27 dela), versionado e imutável na versão. Ganha: um membro só para os atributos do Process, e run, board e process leem do documento que já recebem. Perde: toca Graph, DocumentReader e DocumentWriter, que o primeiro pacote da jarvis altera; o nome se parece com data.process, o canvas do subprocesso.
  - B. Na ProcessDefinition (fora da versão). Ganha: não toca o documento. Perde: mudar o atributo mudaria o comportamento de versões já publicadas.
  - C. Dentro de declarations (parte 1). Ganha: um membro só. Perde: mistura atributo do Process com elemento raiz (Definitions).
- **Escolhida:** A (recomendada).
- **Por quê:** A versão publicada é o grafo exato e imutável; o que muda a execução precisa estar nela. O nome segue o desenho da parte 9, para as duas partes não criarem dois membros.
- **Fonte:** `docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md:20` `**Publicar é gravar a versão imutável.**`; `PD/DocumentValues.java:46` `case GRAPH -> DocumentReader.level(path.object(json), path);`; parte 1, D08; desenho da parte 9, D27.

#### D12. Forma do LaneSet no modelo, no documento e no hash

- **Opções:**
  - A. Membro laneSets por nível, com Lane.flowNodeRefs como fonte; documento antigo (lanes mais node.data.laneId) é lido como um LaneSet implícito e volta a ser escrito e resumido na forma antiga enquanto for simples. Ganha: documento e hash das versões e dos rascunhos de hoje não mudam. Perde: duas formas de escrita no leitor e no escritor.
  - B. Documento versão 3, com migração. Ganha: uma forma só. Perde: muda o hash de rascunhos já gravados, e a publicação compara o hash da revisão com o do grafo lido.
  - C. Manter a lista plana e acrescentar parentId na raia. Ganha: mudança pequena. Perde: não há LaneSet, nem vários conjuntos, nem matriz.
- **Escolhida:** A (recomendada).
- **Por quê:** A pertença do BPMN é a lista flowNodeRefs na raia; a forma canônica antiga precisa continuar byte a byte igual, senão publicar um rascunho antigo quebra.
- **Fonte:** `SPEC:14162` `Each LaneSet and its Lanes can partition the Flow Nodes in a different way.`; `PC/domain/model/CanonicalGraph.java:47` `members.put("lanes", array(lanes(graph.lanes())));`; `PC/domain/model/ProcessDefinition.java:164` `private static void requireSameGraph(DraftRevision draft, Graph graph) {`.

#### D13. De qual raia sai o papel quando há vários LaneSets, sub-raias ou subprocesso

- **Opções:**
  - A. Do campo Papel; sem ele, do nome da raia mais interna que contém o nó no primeiro LaneSet do nível. Canvas interno sem LaneSet próprio continua resolvendo nas raias do processo principal, como hoje. Ganha: documento antigo se comporta igual. Perde: os outros conjuntos não influem no papel.
  - B. Marcar um LaneSet como 'de papéis'. Ganha: escolha explícita. Perde: atributo que o BPMN não tem.
  - C. Juntar os nomes de todas as raias. Ganha: nada se perde. Perde: texto de papel que não nomeia ninguém.
- **Escolhida:** A (recomendada).
- **Por quê:** O primeiro conjunto é o equivalente da lista única de hoje.
- **Fonte:** `PG/RunCompiler.java:114` `private static String roleOf(Level level, Node node) {`; `PG/RunCompiler.java:314` `return compileLevel(new Level(process, level.lanes(), level.published(),`.

#### D14. Nomes de raia repetidos

- **Opções:**
  - A. Único entre as raias do mesmo LaneSet; repetido em conjuntos ou ramos diferentes é aceito. Ganha: permite matriz e 'Gerente' em dois departamentos. Perde: o texto do papel pode se repetir.
  - B. Único no processo inteiro. Ganha: papel sem ambiguidade. Perde: recusa organizações comuns de sub-raias.
- **Escolhida:** A (recomendada).
- **Por quê:** A regra de hoje existe para o papel não ficar ambíguo dentro de uma partição; a especificação não pede nome único.
- **Fonte:** `PC/domain/model/LaneRules.java:31` `issues.add(ValidationIssue.ofLane("duplicate-lane", lane.id(),`.

#### D15. Orientação horizontal e matriz

- **Opções:**
  - A. A orientação é apresentação, gravada por LaneSet no documento (como a largura), fora do modelo e do hash; a matriz é a tela mostrando um conjunto vertical e um horizontal ao mesmo tempo, com seletor para os demais. Ganha: igual ao BPMN DI (isHorizontal é da forma) e sem tocar o interpretador. Perde: a escolha do que exibir é só de tela.
  - B. Orientação no modelo semântico. Ganha: o serviço a conhece. Perde: mudar o desenho mudaria o hash e criaria versão.
  - C. Matriz como sub-raias. Ganha: um mecanismo só. Perde: linhas e colunas são duas partições, e não uma árvore.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto trata matriz e aninhamento como coisas distintas, e a orientação é atributo do diagrama.
- **Fonte:** `SPEC:14103` `Lanes can be nested (see Figure 10.125) or defined in a matrix.`; `SPEC:17129` `+ isHorizontal : Boolean [0..1]`.

#### D16. Como o partition element determina os nós da raia

- **Opções:**
  - A. Regra única: a raia com partition element contém os nós que referenciam aquele elemento; o editor calcula e mantém flowNodeRefs, e a publicação recusa divergência ou nó que cai em duas raias. Cada tipo entra quando a parte dele existir: Resource (9, pelo resourceRef dos ResourceRole do nó), Interface (1, F7), Participant (16), CategoryValue (19). Ganha: atende 'a tool can determine' sem lista fixa. Perde: nó de raia particionada não se move à mão.
  - B. O editor só sugere, com botão de preencher. Ganha: liberdade de arraste. Perde: flowNodeRefs pode contrariar o partition element.
  - C. Só validar com aviso. Ganha: pouco código. Perde: a ferramenta não determina nada.
- **Escolhida:** A (recomendada).
- **Por quê:** A Table 10.135 diz que flowNodeRefs é a lista particionada de acordo com o partitionElement.
- **Fonte:** `SPEC:14179` `a single LaneSet MUST define partition element of the same type`; Table 10.135 (L14189 a L14200).

#### D17. Validação do processo não executável e do público

- **Opções:**
  - A. Perfil próprio: as regras de estrutura continuam como erro (ligações, pares, ciclos, raias) e as de informação de execução viram aviso (responsável, prazo, agenda, duração, expressões, mapeamentos, atividade, conexão, chamada, desfecho). Ganha: publica a documentação sem expressões formais. Perde: dois perfis a manter.
  - B. Mesma validação para todos. Ganha: nada novo. Perde: 04:04-130 e 152 ficam sem atender.
  - C. Sem validação. Ganha: publica qualquer desenho. Perde: diagrama quebrado vira versão.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto diz que a informação de execução normalmente não é incluída, e não que o desenho pode ser incoerente.
- **Fonte:** `SPEC:7371` `For public Processes, no value has the same semantics as if the value`; L7366 a L7370 (processo não executável); `PC/application/service/PublishVersion.java:157` `if (issues.stream().anyMatch(i -> i.severity() == Severity.ERROR)) {`.

#### D18. Simulação de processo não executável

- **Opções:**
  - A. Recusar com mensagem própria. Ganha: não sugere que há semântica de execução. Perde: não há ensaio do desenho documental.
  - B. Simular, pedindo à pessoa cada escolha. Ganha: ensaio. Perde: sem expressões e sem configuração, o resultado é inventado em parte.
- **Escolhida:** A (recomendada).
- **Por quê:** O processo não executável foi modelado para documentar, não para executar.
- **Fonte:** L7366 a L7370; `PC/domain/model/Simulation.java:70` `RunLevel plan = RunLevel.of(graph, published, semantics, activities);`.

#### D19. O que um processo público pode conter

- **Opções:**
  - A. Só o que comunica e ordena: eventos, envio e recebimento, gateways e anotação; atividade interna é erro de publicação. Exclusive Gateway sem condição e temporizador sem duração são aceitos. Ganha: cumpre 'only those flow elements'. Perde: Service Task ligada a um participante só entra quando houver Message Flow (parte 16).
  - B. Aviso em vez de erro. Ganha: flexível. Perde: o público exporia atividade interna.
  - C. Sem restrição. Ganha: nada novo. Perde: 04:04-154 fica sem atender.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto diz que as demais atividades internas não aparecem no processo público.
- **Fonte:** `SPEC:7477` `Only those Activities that are used to communicate to the other Participant(s), plus the`; `SPEC:14294` `Gateway have conditionExpressions, the private Process will determine`; `SPEC:14295` `Another example is a Timer Event with no EventDefinition.`.

#### D20. 04:04-126: quem de fora enxerga um processo público

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Só quem é do workspace; o consumidor externo vê pelo diagrama da Collaboration (16) e pelo XML (20). Ganha: nenhuma porta nova. Perde: 'publicamente visível' não é atendido por si.
  - B. A integração de entrada (client de máquina, ADR 0048), com permissão própria, lê por rota nova os processos públicos do workspace; o integration consulta o process (ADR 0024). Ganha: visível a sistemas de fora com credencial revogável. Perde: rota nova e mais alcance para o token de máquina.
  - C. Link público sem login. Ganha: literal. Perde: expõe conteúdo do workspace sem credencial, contra o espírito da rule login-required.
- **Escolhida:** B (recomendada).
- **Por quê:** A entrada externa por integração é a única porta de fora que o repositório já tem. Quem vê o quê é decisão de produto e de segurança.
- **Fonte:** `SPEC:7345` `A public Process shows only those flow elements that are relevant to` (L7347: publicamente visíveis); `apps/backend/AGENTS.md:32` `**Serviço pode consultar serviço; operação entre eles, só por mensagem**`; ADR 0048; `PA/in/rest/OpenToMachine.java:16` `public @interface OpenToMachine {`.

#### D21. 04:04-193 a 198: o que é 'reconhecer' que uma instância vale para outro processo

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Só a declaração supports, exibida. Ganha: simples; o texto diz que a associação é intenção. Perde: 04:04-193 e 195 pedem instâncias válidas, e nada as reconheceria.
  - B. Conferência por instância: a execução mostra se os passos dela valem para o processo apoiado, casando por nome de mensagem (envio e recebimento contra eventos) e, sem mensagem, por nome do elemento; atividade a mais é aceita quando o apoiado não é fechado. Ganha: responde sobre instâncias, como o texto, sem bloquear nada. Perde: o casamento por nome é escolha da plataforma e pode acusar diferença só de texto.
  - C. Equivalência entre os dois modelos, na publicação. Ganha: resposta antes de executar. Perde: custo alto em modelos com ciclos, e o texto só exige que as instâncias pareçam instâncias do outro.
- **Escolhida:** B (recomendada).
- **Por quê:** O requisito fala de instâncias e da ordem das mensagens; a regra de casamento é de produto.
- **Fonte:** `SPEC:14249` `Modelers can declare that they intend all instances of one Process will be valid for another Process`; `SPEC:14261` `It is only REQUIRED that instances of the Process appear as if they could be instance of the other`; `SPEC:14264` `using Events instead of Tasks.`.

#### D22. 04:04-182: o que é uma atividade não modelada na plataforma

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Tarefa avulsa pelo interpretador: quem gerencia execuções a cria durante uma etapa ativa; abre uma tarefa humana sem ligação no fluxo, com linha do tempo e replay. Ganha: o motor continua sendo a verdade. Perde: muda RunEvent e Interpreter e pede tela e contrato novos.
  - B. Só no run (projeção e task), sem o workflow. Ganha: menos código. Perde: contraria 'o motor é a verdade', e a instância poderia concluir com a atividade aberta.
  - C. Só registrar o que aconteceu fora, como anotação da execução. Ganha: mínimo. Perde: a atividade não é executada na instância.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto fala em atividades executadas na instância, entre as modeladas. Quem pode criar e o que a tarefa carrega são escolhas de produto.
- **Fonte:** L14211 a L14216; `RC/domain/model/ProcessRun.java:67` `NOTE: o motor é a verdade.`; `RC/domain/model/RunPermission.java:8` `MANAGE("executions:manage"),`.

#### D23. A instância espera a tarefa avulsa para concluir?

- **Opções:**
  - A. Sim: enquanto houver avulsa aberta a instância não conclui; a pessoa pode cancelá-la. Ganha: segue a condição de conclusão do processo. Perde: uma avulsa esquecida segura a execução.
  - B. Não: concluir o fluxo retira as avulsas abertas. Ganha: a execução não fica presa. Perde: trabalho pedido some, e o texto diz que não pode haver atividade ativa na instância concluída.
- **Escolhida:** A (recomendada).
- **Por quê:** Uma instância só está concluída sem ficha e sem atividade ativa.
- **Fonte:** `SPEC:19880` `No Activity of the Process is still active.`.

#### D24. Efeito de isClosed na entrada e nos webhooks

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Aberto (padrão): sinal ou mensagem que nenhum elemento do processo espera, pelo nome, é aceito e registrado como interação não modelada, e a pessoa pode registrar uma na execução (o que o desenho espera mais adiante continua como na parte 1, D18); fechado: recusa como hoje e não entrega task.decided nem run.closed aos webhooks, deixando a entrega marcada como suprimida. Ganha: cumpre os dois lados. Perde: quem assina esses eventos para de recebê-los nos processos fechados, e o aberto passa a aceitar o que hoje recusa.
  - B. Só recusar as avulsas quando fechado, sem mexer em entrada nem em webhook. Ganha: integrações iguais. Perde: 04:04-137, 138 e 184 ficam sem atender.
  - C. Fechado suprime, aberto continua recusando a entrada sem espera. Ganha: entrada igual à de hoje. Perde: o MAY do processo aberto não é oferecido (04:04-184).
- **Escolhida:** A (recomendada).
- **Por quê:** A lista confirmada pede os webhooks no alcance de isClosed; o efeito sobre quem integra é decisão de produto.
- **Fonte:** `SPEC:7378` `IsClosed: boolean = false`; L7378 a L7381 e L14220 a L14225; `IC/domain/model/WebhookEvent.java:14` `RUN_CLOSED("run.closed", 1);`; `RC/application/service/DeliverExternalSignal.java:71` `return refused(Refused.Reason.ACTIVATION_NOT_WAITING);`.

#### D25. Atividade sem entrada: sobreposição com a parte 3

- **Opções:**
  - A. A parte 3 (F1, jarvis) entrega o mecanismo de várias fichas no começo; a parte 15 o estende à atividade sem entrada em nível que tem Início, no processo e no subprocesso, depois dela. Ganha: um mecanismo só. Perde: os dois requisitos esperam a parte 3.
  - B. A parte 15 faz primeiro. Ganha: independe da parte 3. Perde: os mesmos arquivos mudam duas vezes, em duas sessões.
- **Escolhida:** A (recomendada).
- **Por quê:** A parte 3 já decidiu aceitar o nó sem entrada com uma ficha própria; 07:07-030 é o caso da atividade, com ou sem Início.
- **Fonte:** `tmp/bpmn-13/partes/03-inicio-por-evento.md:251` `#### D17. Processo sem Start Event`; `SPEC:7616` `If the Activity does not have an incoming Sequence Flow, then the Activity MUST be instantiated when the`; `SPEC:11095` `All Flow Objects that do not have an incoming Sequence Flow`; `PC/domain/model/NodeRules.java:73` `if (node.type().input() != InputLimit.NONE && incoming.isEmpty()) {`.

#### D26. Valores do atributo state da instância

- **Opções:**
  - A. Os do ciclo de vida de Activity, com None antes de existir: registrada sem motor é Ready; ativa ou pausada é Active; fluxo acabado com avulsa ou tratador aberto é Completing; cancelando é Terminating; encerrada é Completed, Terminated (cancelada ou migrada) ou Failed; Failing, Compensating, Compensated e Withdrawn entram com as partes 1, 2, 7 e 13. Ganha: valores da especificação sem mudar o ciclo de vida da plataforma. Perde: pausada e migrada não têm par no BPMN.
  - B. Trocar o ciclo de vida da plataforma pelos valores do BPMN. Ganha: um vocabulário só. Perde: muda API, filtros e telas que usam active, paused, cancelling e closed.
- **Escolhida:** A (recomendada).
- **Por quê:** A especificação pede o atributo legível; o ciclo de vida da plataforma tem estados que o BPMN não tem. O mapa é o mesmo que a parte 9 usa para o state da tarefa (D23 dela), e a raiz processo segue a raiz atividades da D22 dela.
- **Fonte:** `SPEC:7426` `state: string = None`; `SPEC:19961` `An Activity is Ready for execution if the REQUIRED number of tokens is available`; `RC/domain/model/Lifecycle.java:8` `ACTIVE("active"),`; `RC/domain/model/Closing.java:19` `COMPLETED("completed"),`.

#### D27. Onde nascem as instâncias de escopo (11:11-132 e 133)

- **Opções:**
  - A. No interpretador: cada processo, subprocesso, atividade e corpo de multi-instância ativado vira uma instância de escopo com estado, gravada pelo run e consultável. Ganha: uma semântica só, testável na suíte. Perde: efeitos novos no workflow, com getVersion e histórico de replay.
  - B. Derivar na projeção do run, pelos efeitos que já existem. Ganha: workflow intocado. Perde: estados de erro, compensação e cancelamento não aparecem nas ativações.
- **Escolhida:** A (recomendada).
- **Por quê:** O ciclo de vida do escopo é semântica de execução, e o interpretador puro é a única.
- **Fonte:** `SPEC:13014` `Scope instances in turn have a lifecycle containing among others the states:`; `PG/RunState.java:24` `public record RunState(Status status, List<RunToken> tokens, int nextToken,`; ADR 0039.

#### D28. Número de semântica

- **Opções:**
  - A. Nenhum número novo: todo comportamento desta parte depende de dado que versão publicada não tem (membro process, laneSets, atividade sem entrada); mudança de comandos no workflow leva getVersion próprio. Ganha: nada muda no que está no ar. Perde: a fronteira não aparece num número.
  - B. Semântica nova. Ganha: fronteira explícita. Perde: número sem comportamento que versão antiga pudesse ter.
- **Escolhida:** A (recomendada).
- **Por quê:** É o critério da parte 1: o número só sobe quando muda o que já é publicável.
- **Fonte:** `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:357` `#### D29. Número de semântica`; `docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md:21` `**Semântica por versão publicada.**`; `PG/Semantics.java:27` `public static final Semantics CURRENT = new Semantics(THIRD_NUMBER);`.

#### D29. Onde ficam as telas

- **Opções:**
  - A. Tudo em telas que já existem: coluna da esquerda do editor (conjuntos de raias e botão Propriedades do processo), diagrama e painel da execução, tarefas, integrações e vínculo do quadro. Ganha: sem rota, menu nem permissão nova. Perde: a coluna do editor fica mais cheia.
  - B. Rota própria para as propriedades do processo. Ganha: espaço. Perde: separa o atributo do desenho que ele governa.
- **Escolhida:** A (recomendada).
- **Por quê:** As raias já são editadas na coluna da esquerda, e a parte 1 põe as definições no mesmo lugar.
- **Fonte:** `FE/process-editor.tsx:101` `<LanesEditor lanes={editor.lanes} commands={editor} />`; `apps/frontend/backoffice/src/layout/nav.ts:94` `href: '/processos',`; parte 1, D31.

#### D30. documentation e extensões (BaseElement) de processo, LaneSet e Lane

- **Opções:**
  - A. Um registro comum no process-graph (documentation e extensionValues), criado aqui e reusado pela parte 19 nos nós e nas ligações. Ganha: uma forma só. Perde: as duas partes precisam combinar o nome antes.
  - B. Campos soltos em cada tipo. Ganha: independe da parte 19. Perde: duplicação.
- **Escolhida:** A (recomendada).
- **Por quê:** 01:01-139 (parte 19) já cobra descrição nas raias e nos demais elementos.
- **Fonte:** plans/backend/13-requisitos/artefatos-e-notacao.md, 01:01-139; `SPEC:14162` `Each LaneSet and its Lanes can partition the Flow Nodes in a different way.` (herança de BaseElement na L14164).

#### D31. O que começa antes da parte 9 e do primeiro pacote da jarvis

- **Opções:**
  - A. F1 e F2 já; F3, F4 e F6 em diante depois do merge da F1 da jarvis (#179); só a F5 espera a parte 9. Ganha: começa agora sem conflito. Perde: a friday fica com pouco trabalho da parte 15 até o #179.
  - B. Começar a F3 numa branch em paralelo e rebasear. Ganha: tempo. Perde: conflito certo em Graph, DocumentReader, DocumentWriter, document.ts e properties/.
  - C. Esperar a parte 9 inteira, como o plano diz. Ganha: ordem do plano. Perde: 89 dos 93 requisitos não dependem dela.
- **Escolhida:** A (recomendada).
- **Por quê:** A dependência do plano só se confirma no partition element; o resto depende de arquivos, e não de recursos.
- **Fonte:** `plans/backend/13-catalogo-de-nos-bpmn.md:65` `[Processo, raias e instâncias]`; `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`; `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:499` `record Graph(nodes, edges, lanes, declarations)`.

#### D32. Requisitos que só fecham com outra parte

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Ficam na parte 15: o mecanismo é construído aqui, e a linha vira 'atendido' quando a parte dependente entregar. Ganha: a lista confirmada não muda. Perde: a issue #170 não fecha sozinha.
  - B. Movê-los para as partes dependentes. Ganha: cada parte fecha inteira. Perde: muda listas e contagens confirmadas.
- **Escolhida:** A (recomendada).
- **Por quê:** Mover requisito é mudança de escopo, que é do mantenedor. É o mesmo ponto da D33 da parte 1.
- **Fonte:** Parte 1, D33; anexo deste desenho.

#### D33. Estimativa da parte

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.**

- **Opções:**
  - A. Registrar 110 pontos, por fatia, no lugar dos 13 (108 antes da observabilidade, D43). Ganha: tamanho medido. Perde: o total da entrega sobe.
  - B. Comprimir as fatias para somar 13. Ganha: total igual. Perde: número sem base.
- **Escolhida:** A (recomendada).
- **Por quê:** São 81 requisitos a implementar, em até oito camadas, contra 13 pontos registrados.
- **Fonte:** `plans/backend/13-catalogo-de-nos-bpmn.md:65` `[Processo, raias e instâncias]`; relatório da entrega, 24/12 12:50 (parte 1: 34 para 128).

#### D34. Painel e alerta do que a parte registra

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.** A pergunta é a mesma nas outras partes da entrega.

- **Opções:**
  - A. Um dashboard local de execuções, no Grafana que já existe, que lê do Loki os avisos e as linhas de medida, sem alarme. É um só para a entrega: a primeira fatia que precisar cria o arquivo, e as outras acrescentam quadros. Ganha: quem opera vê a recusa e o atraso sem saber a consulta, e nenhuma ferramenta entra. Perde: pede uma frase nova no ADR 0051, guarda só 24 h e usa consultas que ninguém executou ainda.
  - B. O dashboard e também alarmes. Ganha: a falha avisa alguém. Perde: contraria o ADR 0011, que segura alarmes até haver serviço em produção, e no ambiente local não há a quem avisar.
  - C. Nenhum dos dois; as consultas ficam no guia. Ganha: nada a manter. Perde: quem opera precisa saber o que procurar.
- **Escolhida:** A (recomendada).
- **Por quê:** A rule de observabilidade pede o painel ou o alerta já no plano, e o ADR 0051 libera a pilha local. O alarme continua à espera do gatilho.
- **Fonte:** `.agents/rules/observability-delivery.md:19` `(log, medida, trace, painel ou alerta)`; `ADR/0011-estrutura-profissional-do-terraform.md:37` `Alarmes e observabilidade`; `ADR/0051-pilha-local-de-observabilidade.md:12` `Alarmes, retenção longa e AWS real seguem no gatilho do ADR 0011`; `ADR/0051-pilha-local-de-observabilidade.md:19` `- **Painéis**: serviços, um serviço em detalhe e a pilha`.

#### D35. As lacunas da base que esta parte atravessa

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.** A pergunta é a mesma nas outras partes da entrega. As lacunas que aparecem aqui:

1. O `process` e o `integration` não põem `workspaceId` nem `operationId` na linha do pedido (F3, F5, F6, F7 e F12). O `LogContext` mora na lib `outbox`, que não está entre as seis libs que o `process` usa, a partir de `apps/backend/process/build.gradle:29` `implementation project(':process-core')`.
2. O `code` da recusa não está em log nem em medida: um `409` ou um `422` não diz a regra (F3, F5, F6, F7, F9, F10 e F11).
3. O `integration-consumer` não mede a idade da mensagem (F9).
4. O workflow que falha ao carregar a versão fecha a execução sem linha de log: `RW/adapters/in/engine/InterpreterWorkflow.java:669` `private boolean fail(String reason) {` (F6 e F12). Esta não está na lista do guia.
5. O valor inicial de campo que não se calcula fica em branco, sem registro: `PG/RunOpenSteps.java:110` `expressão, o que não pôde ser calculado e o valor que não serve ao tipo` (F2). Esta também não está.

- **Opções:**
  - A. Uma issue só para a base, antes da F3. Ganha: as partes não mexem nos mesmos arquivos, e o conserto vale também para o que já existe. Perde: uma issue a mais antes da fatia.
  - B. Cada fatia conserta o que toca. Ganha: nada espera. Perde: conserto repetido e conflito entre as duas sessões.
  - C. Aceitar as lacunas. Ganha: nada a fazer. Perde: contraria a rule de observabilidade.
- **Escolhida:** A (recomendada).
- **Por quê:** As lacunas estão em libs e adaptadores comuns a todas as partes. As fatias daqui não esperam por ela: a linha que cada uma escreve já leva os ids e o motivo no texto.
- **Fonte:** `GUIA/observabilidade-de-recurso-novo.md:530` ``4. **`process`, `access` e `integration` sem `workspaceId` e `operationId` no `mdc`.**``; `GUIA/observabilidade-de-recurso-novo.md:538` ``12. **O `code` da recusa não está em log nem em medida**``; `GUIA/observabilidade-de-recurso-novo.md:536` ``10. **A `MessageAge` não existe no `integration-consumer`**``; `apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `` `domain`: erro esperado, sem log ``.

#### D36. A medida do Monitoring, diante da base que já existe

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.** Completa a D08, que recusou a métrica por causa da cardinalidade.

- **Opções:**
  - A. Uma medida só, `MonitoredElementDuration` (ms), escrita quando termina um elemento ou processo com `monitoring`. A única dimensão é `Service`; o elemento, o processo, o esperado e se passou do esperado vão como propriedades da linha. Ganha: duração e atraso por elemento na busca, sem uma série por processo, e só do que a pessoa mandou monitorar. Perde: uma constante na lib `outbox`, e a etapa que passou do esperado e não terminou só aparece na tela.
  - B. Só a marca na tela, como está na D08. Ganha: nada novo. Perde: o monitoramento declarado no desenho não chega ao log, à medida nem ao trace.
  - C. A, mais um aviso no instante em que o esperado vence, por timer no workflow. Ganha: o atraso é registrado na hora. Perde: um timer por elemento monitorado, com comando novo no histórico, marcador e replay.
- **Escolhida:** A (recomendada).
- **Por quê:** O que a opção C da D08 perdia não acontece no formato da base: a propriedade fica na linha e não vira dimensão. A linha sai da gravação da projeção, e não do workflow, porque a linha de medida não se cala no replay.
- **Fonte:** `OB/MetricLines.java:120` `dimensions.addArray().add(SERVICE);`; `OB/MetricLines.java:49` `private static final Logger LOG = Logger.getLogger(CATEGORY);`; `GUIA/observabilidade-de-recurso-novo.md:92` `As propriedades ficam na linha e não viram dimensão.`; `RP/DynamoRuns.java:158` `metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),`.

#### D37. Como achar a linha do workflow pelo pedido que a causou

**Precisa da resposta do mantenedor. Vale a recomendada enquanto ele não responder.** A pergunta é a mesma nas outras partes da entrega.

- **Opções:**
  - A. As linhas novas do workflow levam `run={}` e `operação={}`, com o `correlationId` que já está na entrada dele. Ganha: a busca pelo `requestId` acha a linha, sem mexer no motor. Perde: as linhas antigas continuam sem ele.
  - B. Um propagador de contexto do SDK do Temporal, que põe as chaves em toda linha. Ganha: vale para as antigas. Perde: entra no cabeçalho do histórico e pede prova de replay; é da base, e não desta parte.
  - C. Só `run={}`, como hoje. Ganha: linhas iguais às vizinhas. Perde: quem parte do pedido precisa descobrir a execução antes.
- **Escolhida:** A (recomendada).
- **Por quê:** O valor já está na mão, e a linha mantém o formato das vizinhas.
- **Fonte:** `RW/adapters/in/engine/RunActivityCalls.java:89` `effects, cause, input.correlationId(),`; `RW/adapters/in/engine/InterpreterWorkflow.java:1366` `log.warn("Resposta de marco sem espera; o processo não muda run={}"`; `GUIA/observabilidade-de-recurso-novo.md:532` ``6. **Linhas do workflow e das atividades sem `operationId`.**``.

#### D38. A regra e o mapeamento que não se calculam na execução real

- **Opções:**
  - A. Uma linha `WARN` no worker para cada um dos dois efeitos que o interpretador já produz (a decisão deixada para a pessoa e o mapeamento não calculado). Ganha: o motivo deixa de se perder, sem comando novo no histórico. Perde: quem recebe a tarefa não vê o motivo na tela.
  - B. Um fato novo na linha do tempo, com o motivo. Ganha: aparece na tela. Perde: muda a projeção de toda decisão automática, inclusive das versões publicadas; pede efeito, corpo, texto e marcador, fora do tamanho da F2.
  - C. Deixar como está. Ganha: nada a fazer. Perde: a simulação mostra o motivo, e a execução real o descarta em silêncio.
- **Escolhida:** A (recomendada).
- **Por quê:** A F2 cria mais um dado que uma condição pode ler, e a condição que falha hoje vira tarefa sem explicação. O próprio interpretador promete o motivo na trilha.
- **Fonte:** `RW/adapters/in/engine/InterpreterWorkflow.java:1477` `default -> List.of();`; `PG/RunRules.java:47` `calculada, a ficha para e a escolha fica com uma pessoa, com o motivo na`; `PC/domain/model/Simulation.java:150` `if (effect instanceof RunEffect.DecisionLeftToPerson(String step, String name, String reason)) {`.

#### D39. O que a recusa do início registra, além do fato

- **Opções:**
  - A. O caso de uso devolve o que fez (iniciou, recusou com o motivo, já existia), e a rota da fila escreve uma linha `WARN` na recusa, com as chaves da mensagem. Ganha: a recusa aparece no log e no quadro de avisos, também para a versão ausente e a desativada, que hoje passam caladas. Perde: a linha acompanha um fato que já diz o motivo.
  - B. Só o fato `run.closed.v1`, com o motivo, que já vai para a linha do tempo. Ganha: nada a escrever. Perde: a execução que nasce recusada não deixa linha nem medida.
  - C. Contar a recusa também na `RunTransitions`. Ganha: entra na medida que existe. Perde: uma execução com uma revisão só distorce a contagem.
- **Escolhida:** A (recomendada).
- **Por quê:** A medida só sai na gravação seguinte à criação, e a recusa é gravada na criação. A linha distingue a recusa da mensagem repetida, que também encontra a execução encerrada.
- **Fonte:** `RC/domain/model/ProcessRun.java:274` `private static Optional<String> startRefusal(`; `RW/adapters/in/queue/StartRequestedRoute.java:41` `.replaceWithVoid();`; `RP/DynamoRuns.java:147` `.invoke(() -> measureTransitions(change, stored));`; `RW/adapters/in/queue/ExternalSignalRequestedRoute.java:49` `.invoke(verdict -> LogContext.during(message.logFields(),`.

#### D40. O registro de quem leu os processos públicos de fora

- **Opções:**
  - A. Uma linha `INFO` por leitura atendida, com o workspace, a integração e quantos processos saíram. Ganha: responde quem leu, porque a `request_completed` só traz o modelo da rota. Perde: uma linha a mais por leitura.
  - B. Só a `request_completed`. Ganha: nada a escrever. Perde: não diz qual integração leu.
  - C. Um registro durável por leitura, como a recepção de um evento. Ganha: sobrevive ao log. Perde: gravação em rota de leitura e tela para mostrá-la, sem pedido para isso.
- **Escolhida:** A (recomendada).
- **Por quê:** É a primeira rota em que o token de máquina lê dado do workspace; quem investiga precisa saber por qual credencial o dado saiu.
- **Fonte:** `RE/resources/META-INF/microprofile-config.properties:6` `quarkus.http.access-log.pattern=request_completed method=%m route=%{d,route} status=%s durationMs=%D`; `OB/LogContext.java:37` `static final List<String> KEYS = List.of(WORKSPACE_ID, CARD_ID, RUN_ID,`; D20.

#### D41. Que medidas a interação, a avulsa e o webhook suprimido ganham

- **Opções:**
  - A. Nenhuma medida nova. A `HumanWaitTime` ganha a propriedade `adHoc`, a linha do fan-out ganha quantas entregas foram suprimidas, e a interação tem o fato e a linha dela. Ganha: tudo se conta na busca, com o que já é escrito. Perde: não há série própria.
  - B. Uma medida para cada um. Ganha: série na AWS. Perde: três nomes novos sem quem os acompanhe, e o `integration-consumer` não tem o bloco que faz a linha de medida sair crua.
  - C. Nada além dos fatos. Ganha: menos código. Perde: a espera da avulsa se mistura à das etapas do desenho, e o webhook que não saiu some do log.
- **Escolhida:** A (recomendada).
- **Por quê:** O guia pede medida quando o fato fecha um intervalo ou uma contagem que alguém acompanha. O único intervalo aqui é o da avulsa, e a medida dele já existe.
- **Fonte:** `TP/DynamoTasks.java:171` `Map.of("stepKind", task.form().kind().name())));`; `IX/adapters/in/queue/InboxHandler.java:104` `LOG.infof("Inbox message fanned out messageId=%s eventId=%s type=%s"`; `GUIA/observabilidade-de-recurso-novo.md:221` `A medida, se o fato fecha um intervalo ou uma contagem que alguém acompanha`.

#### D42. A instância de escopo vira fato da linha do tempo?

- **Opções:**
  - A. Só a do subprocesso embutido, com `run.scope-opened.v1` e `run.scope-closed.v1`. O processo já tem `run.started.v1` e `run.closed.v1`, a atividade tem os fatos de abertura e de fim, e o corpo de multi-instância é da parte 10. Ganha: a história fica completa sem fato repetido. Perde: quem lê a linha do tempo junta fatos de tipos diferentes.
  - B. Um par de fatos para todo escopo. Ganha: uma regra só. Perde: dobra a linha do tempo de cada atividade.
  - C. Nenhum fato: só o estado na projeção. Ganha: nada a traduzir. Perde: a mudança sem fato não entra no registro de mudanças, e a tela aberta não se atualiza.
- **Escolhida:** A (recomendada).
- **Por quê:** Hoje a entrada e a saída do subprocesso embutido são descartadas pelo worker: é o único escopo sem registro nenhum.
- **Fonte:** `OB/OutboxItem.java:97` `ChangeLog.write(item, workspaceId, event, recordedAt, change);`; `RW/adapters/in/engine/InterpreterWorkflow.java:1477` `default -> List.of();`; `PG/RunRules.java:87` `flow.addEffect(new RunEffect.SubprocessEntered(place.ref(),`; `RC/domain/model/RunFact.java:510` `return "run.closed.v1";`.

#### D43. O peso da observabilidade na estimativa

Fecha junto com a D33, que é do mantenedor.

- **Opções:**
  - A. Mostrar na conta de cada fatia o que a observabilidade soma e ficar no degrau mais próximo da escala (1, 2, 3, 5, 8, 13, 21). Ganha: a escala continua a mesma, e o número está à vista. Perde: 8 dos 10 pontos medidos ficam dentro do arredondamento (118 na conta, 110 na escala).
  - B. Subir toda fatia que ganhou trabalho para o degrau seguinte. Ganha: folga. Perde: a parte iria a 154 pontos, muito acima do que a conta mede.
  - C. Uma fatia própria de observabilidade. Ganha: conta separada. Perde: a rule proíbe deixar a observabilidade para outra fatia.
- **Escolhida:** A (recomendada).
- **Por quê:** Só a F2 muda de degrau (de 3 para 5). Nas outras a soma não passa do meio do caminho: 8 mais 1 ou 2 é 9 ou 10; 13 mais 1 é 14.
- **Fonte:** as linhas "Estimativa" da seção 5; `.agents/rules/github-tracking.md:64` `escala Fibonacci estendida`; `.agents/rules/observability-delivery.md:12` `deixar a observabilidade para depois, para outra fatia ou para outra entrega`; D33.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta (resumo)                                                                            | Resposta                                                    |
| -------------------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| Um SubProcess pode ter LaneSet próprio, e ele muda quem executa?                             | D09: pode; não muda                                         |
| Um StartEvent de mensagem cria instância nova mesmo com instância ativa? (toca 04:04-180)    | parte 3                                                     |
| Num Collaboration com vários participantes executáveis, cada um é uma instância? (04:04-180) | parte 16                                                    |
| Duas fichas no mesmo SubProcess pedem instância independente? (11:11-132)                    | parte 11; a F13 guarda uma instância de escopo por passagem |
| Cada instância de subprocesso multi-instância tem escopo de dados próprio? (11:11-132 e 134) | parte 10                                                    |
| Recursos do nível do processo são herdados pelas atividades? (04:04-124)                     | parte 9: não (04:04-143)                                    |
| A raia atribui a tarefa? (achado da conferência)                                             | D10                                                         |

## 4. Desenho

Modelos seguidos, todos do próprio repositório: a coleção de raias no documento (`PG/Graph.java`, `FE/properties/lanes-editor.tsx`), o membro `declarations` que a parte 1 acrescenta ao documento, o interpretador puro (ADR 0039), o número de semântica (ADR 0043), outbox e fila de entrada (ADR 0032 e 0040) e a regra de consulta entre serviços (`apps/backend/AGENTS.md:32` `**Serviço pode consultar serviço; operação entre eles, só por mensagem**`).

### 4.1 Documento e grafo

Membros novos, opcionais, no documento do processo (versão 2, sem mudança de número): `laneSets` (por nível, inclusive no canvas do subprocesso) e `process` (só no nível de cima; é o membro que a parte 9 propõe para `process.resources`, D11).

```json
{
  "version": 2,
  "lanes": [],
  "laneSets": [
    {
      "id": "ls-areas",
      "name": "Áreas",
      "orientation": "vertical",
      "lanes": [
        {
          "id": "l-vendas",
          "name": "Vendas",
          "size": 256,
          "flowNodeRefs": [],
          "childLaneSet": {
            "id": "ls-vendas",
            "lanes": [
              {
                "id": "l-pre",
                "name": "Pré-vendas",
                "flowNodeRefs": ["n-1"],
                "partitionElementRef": "res-analista"
              }
            ]
          }
        }
      ]
    }
  ],
  "process": {
    "processType": "Private",
    "isExecutable": true,
    "isClosed": false,
    "supports": [],
    "documentation": "",
    "extensionValues": []
  },
  "graph": { "nodes": [], "edges": [] }
}
```

Os valores do exemplo são ilustrativos.

- `PG/LaneSet.java` (novo): `id`, `name` opcional, `BaseDetails` e `lanes`. `PG/Lane.java` ganha `BaseDetails`, `partitionElement`, `partitionElementRef`, `flowNodeRefs` e `childLaneSet`. `parentLane` e o processo dono são derivados da árvore e expostos como acesso de leitura (D12).
- `PG/Graph.java` passa a levar `laneSets` e `attributes` (sobre o `declarations` da parte 1). `Graph.of` do canvas interno passa a aceitar `laneSets` (`PG/Graph.java:34` `public static Graph of(List<Node> nodes, List<Edge> edges) {`).
- `PD/DocumentReader.java` lê os membros novos com recusa por caminho; `DocumentWriter.java` os escreve. Documento antigo (`lanes` mais `data.laneId`) vira um LaneSet implícito; enquanto o conjunto for simples (um, sem nome, sem filhos, sem partição), o escritor mantém a forma antiga (`PD/DocumentWriter.java:44` `document.set("lanes", lanes(graph, document.get("lanes")));`).
- O canvas interno do subprocesso é lido pelo mesmo caminho (`PD/DocumentValues.java:46` `case GRAPH -> DocumentReader.level(path.object(json), path);`).
- `PC/domain/model/CanonicalGraph.java` mantém `FORMAT` 1 (`PC/domain/model/CanonicalGraph.java:38` `public static final int FORMAT = 1;`), a forma antiga para o conjunto simples e os membros novos só quando houver conteúdo. Um teste fixa o hash de um documento de referência com raias de hoje.
- `orientation` e `size` são apresentação e ficam fora do modelo e do hash (D15).

### 4.2 Catálogo de nós

- F1 a F10 não criam tipo de nó nem campo de nó; a versão do catálogo não muda (`PG/NodeTypes.java:75` `public static final int VERSION = 5;`, que a parte 1 leva a 6).
- F11 acrescenta os campos `auditing` e `monitoring` a todos os tipos de nó e à ligação, com nova versão do catálogo e as duas cópias de `node-types.json`.
- A F6 e a F7 usam o catálogo para dizer quais tipos comunicam (D19): eventos, envio, recebimento (parte 1), gateways e anotação.

### 4.3 Validação e publicação

- `PC/domain/model/LaneRules.java`: nome obrigatório, único entre irmãs (D14); nó em no máximo uma raia por conjunto; `flowNodeRefs` só com nó do mesmo nível (`unknown-flow-node`); partição do mesmo tipo (`lane-partition-type`), um dos dois atributos (`lane-partition-both`) e pertença igual à calculada (`lane-partition-mismatch`).
- `PC/domain/model/ProcessAttributeRules.java` (novo): `public-process-executable`, `public-internal-activity`, `unknown-supported-process`, `process-supports-itself`. `CallRules` ganha `call-not-executable` (`PC/domain/model/CallRules.java:49` `static List<ValidationIssue> of(Graph graph, PublishedGraphs published) {`).
- `GraphValidator` escolhe o perfil pelos atributos (D17); o perfil do não executável baixa para aviso as regras de informação de execução. A publicação continua recusando só erros (`PC/application/service/PublishVersion.java:157` `if (issues.stream().anyMatch(i -> i.severity() == Severity.ERROR)) {`).
- Quem recusa iniciar o não executável, cada um lendo o documento da versão que já recebe: `board` no vínculo (`BA/out/rest/ProcessPublishedVersions.java:46` `DocumentMilestones.of(version.document())))`), `run` no início e na migração (`RW/adapters/out/rest/VersionDocument.java:13` `public record VersionDocument(int number, boolean active, String processName,`), `process` na chamada e na simulação.
- Atividade sem entrada deixa de ser `no-input` (F12); os outros nós seguem a parte 3.

### 4.4 Interpretador puro

- `PG/ProcessState.java` (F2): `None`, `Ready`, `Active`, `Withdrawn`, `Completing`, `Completed`, `Failing`, `Failed`, `Terminating`, `Terminated`, `Compensating`, `Compensated`. `ExpressionEngine` ganha a raiz `processo` (`PP/ExpressionEngine.java:25` `String STEPS_ROOT = "etapas";`), e `CelExpressionEngine` a declara e a fornece (`CEL/CelExpressionEngine.java:214` `return Map.of(STEPS_ROOT, scope.steps(), INPUT_ROOT, scope.input());`).
- `RunCompiler.roleOf` usa o primeiro LaneSet do nível, a raia mais interna (D13). Sem conjunto próprio, o canvas interno segue nas raias do principal, como hoje.
- F9 e F10: `RunEvent.AdHocActivityRequested`, ficha sem ligação presa ao escopo da etapa escolhida, efeito que abre e fecha a tarefa; a instância não conclui com avulsa aberta (D23). `PG/SupportCheck.java` (F8) é função pura sobre o caminho percorrido e o desenho do processo apoiado.
- F12: o compilador lista as atividades sem entrada de cada nível, e o interpretador abre uma ficha para cada uma junto com a do Início.
- F13: `PG/ScopeInstance.java` (processo, subprocesso, atividade, corpo de multi-instância), com os estados de `SPEC:13014` `Scope instances in turn have a lifecycle containing among others the states:`, guardado no `RunState` (`PG/RunState.java:24` `public record RunState(Status status, List<RunToken> tokens, int nextToken,`).
- Nada de relógio nem de identificador aleatório dentro da lib, como hoje.

### 4.5 Worker

- A F9 não muda o workflow: o `processClosed` vai na entrada da atividade que despacha a tarefa (`EffectViews`).
- A F10 entra com um update novo do workflow (tarefa avulsa) no mesmo caminho dos sinais; histórico antigo não o tem.
- A F13 emite efeitos novos, atrás de `Workflow.getVersion("bpmn-scopes", ...)`, com histórico de replay em `apps/backend/run/worker/src/test/resources/histories/`.
- A F12 muda o plano só de desenho que versão publicada não tem; um replay das histórias atuais confirma.
- O motor é a verdade da execução (`RC/domain/model/ProcessRun.java:67` `NOTE: o motor é a verdade.`): a avulsa passa por ele, e o `run` só projeta.

### 4.6 Serviços e dono de cada dado

| Dado ou operação                                             | Dono                       | Como os outros chegam a ele                              |
| ------------------------------------------------------------ | -------------------------- | -------------------------------------------------------- |
| `laneSets`, `process`, versão e hash                         | `process`                  | consulta da versão publicada (documento)                 |
| Recusa de vínculo do não executável                          | `board`                    | lê o documento da versão                                 |
| Recusa de início, de migração, estado e escopos da instância | `run`                      | evento `run.closed.v1` e leitura pela API                |
| Pedido e projeção da tarefa avulsa                           | `run` (API) e `run-worker` | comando na `run-inbox`                                   |
| Tarefa avulsa e `processClosed` da tarefa                    | `task`                     | `task.dispatched.v1` e `task.decided.v1`                 |
| Supressão de webhooks e leitura dos processos públicos       | `integration`              | consulta o `process` para a lista de públicos (ADR 0024) |
| Conferência de `supports`                                    | `run`                      | consulta a versão do processo apoiado no `process`       |

Rotas novas:

| Rota                                                                                     | Serviço       | Permissão                              | Fatia |
| ---------------------------------------------------------------------------------------- | ------------- | -------------------------------------- | ----- |
| `POST /v1/workspaces/{workspaceId}/runs/{runId}/ad-hoc-activities` e o cancelamento dela | `run`         | `executions:manage`, `Idempotency-Key` | F10   |
| `POST /v1/workspaces/{workspaceId}/runs/{runId}/interactions`                            | `run`         | `executions:manage`, `Idempotency-Key` | F9    |
| `GET /v1/workspaces/{workspaceId}/runs/{runId}/scopes`                                   | `run`         | `executions:read`                      | F13   |
| Leitura dos processos públicos pela integração de entrada                                | `integration` | permissão da integração (D20)          | F7    |

As permissões já existem (`RC/domain/model/RunPermission.java:8` `MANAGE("executions:manage"),`); não há permissão nova no `access`. A ponte `/panel-api` do BFF tem lista fechada de rotas, e o teste do contrato a confere com o OpenAPI do `run`: cada rota nova do painel (avulsa, interações e escopos) entra em `apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go:19` `"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/signals",`, na mesma fatia. A leitura dos públicos é de sistema para sistema e não passa pelo BFF. Os modelos das rotas seguem a de sinais (`apps/backend/run/openapi/openapi.yaml:1722` `/v1/workspaces/{workspaceId}/runs/{runId}/signals:`).

### 4.7 Contratos e infraestrutura

- Contratos, todos compatíveis (`CT/README.md:115` `Acrescentar campo opcional é compatível e fica na mesma versão.`): `processClosed` opcional em `task.dispatched.v1`, `task.decided.v1` e `run.closed.v1`; `adHoc` opcional em `task.dispatched.v1`; novo `run.ad-hoc-activity-requested.v1`.
- OpenAPI: `process` (problemas de validação, `executable` e `processType` no resumo da versão, `laneSetId` e `parentLaneId` na comparação, `apps/backend/process/openapi/openapi.yaml:545` `LaneEntry:`), `run` (rotas acima, `state` no detalhe), `integration` (leitura dos públicos, entrega "suprimida").
- Terraform (dono das filas de entrada): uma linha em `message_destinations` (`TF:246` `message_destinations = {`), no padrão de `TF:251` `"run.signal-requested.v1"`. Sem tabela, índice ou fila nova.
- `integration` passa a ler o endereço do `process` pelo SSM, como `run` e `board` já fazem.

### 4.8 Semântica e versões publicadas

- Nenhum número novo de semântica (D28): a semântica atual é a gravada na publicação (`PC/domain/model/ProcessVersion.java:42` `VersionState.ACTIVE, Semantics.CURRENT);`).
- Versão publicada continua igual porque o documento dela é imutável, não tem os membros novos, o hash canônico não muda e os padrões (executável, aberto, um LaneSet implícito) repetem o de hoje.
- A única mudança que alcança execução em andamento é de tela (forma da raia).

### 4.9 ADRs

- ADR novo, com o próximo número livre na hora (a parte 1 já usa o 0057): processo, raias e instâncias (LaneSet, atributos do processo, perfis de validação, atividades não modeladas, instâncias de escopo).
- Revisão no mesmo PR da fatia que muda o que dizem: 0016 (forma, orientação e matriz das raias), 0017 (diagrama da execução), 0030 (tarefa avulsa e escopos no `run`), 0039 (forma canônica), 0043 (partida recusada, `state`, avulsa), 0048 (webhooks de processo fechado e leitura dos públicos).

### 4.10 Telas

Nenhuma rota, item de menu ou permissão nova (D29); o menu Processos já tem as entradas (`apps/frontend/backoffice/src/layout/nav.ts:94` `href: '/processos',`). Toda tela entra na mesma fatia da API (`.agents/rules/frontend-delivery.md:9` `todo recurso que uma pessoa precisa operar`). Caixa de marcação usa o `CheckField` (`apps/frontend/backoffice/AGENTS.md:17` `Caixa de marcação: use o`) e erro esperado vira estado de tela (`apps/frontend/backoffice/AGENTS.md:55` `Erro esperado é **valor**`).

| Tela                                                                                                               | Rota                                      | Permissão                                                                                                              | Carregando           | Vazio                                                       | Erro                                            | Fatia           |
| ------------------------------------------------------------------------------------------------------------------ | ----------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- | -------------------- | ----------------------------------------------------------- | ----------------------------------------------- | --------------- |
| Conjuntos de raias (árvore, orientação, partition element), na coluna da esquerda do editor, também no subprocesso | `/processos`                              | `processes:read` para ver, `processes:update` para editar                                                              | junto com o processo | "Sem raias." com a ação de criar; sem permissão, só leitura | marca no item e na lista de problemas           | F3, F4, F5      |
| Propriedades do processo (tipo, executável, fechado, apoiados, documentação, auditing, monitoring)                 | `/processos`, botão na coluna da esquerda | `processes:update`; publicar, `processes:publish` (`FE/process-permissions.ts:4` `const UPDATE = 'processes:update';`) | junto com o processo | valores padrão preenchidos                                  | problema de validação no campo                  | F6, F7, F8, F11 |
| Aviso de não executável ou público em "Simular" e no vínculo do quadro                                             | `/processos` e `/quadro`                  | as de hoje                                                                                                             | as de hoje           | não se aplica                                               | texto da recusa                                 | F6              |
| Estado da instância, escopos, validade de supports                                                                 | `/processos/execucao`                     | `executions:read`                                                                                                      | o da tela            | sem escopo além do processo, a seção mostra só ele          | `ErrorState`                                    | F8, F13         |
| "Adicionar atividade avulsa" e "Registrar interação"                                                               | `/processos/execucao`, painel da etapa    | `executions:manage`                                                                                                    | indicador no botão   | sem avulsa, a lista não aparece                             | recusa com o texto do código (`process_closed`) | F9, F10         |
| Tarefa avulsa marcada como "Avulsa"                                                                                | `/processos/tarefas`                      | `tasks:read` e `tasks:complete`                                                                                        | o da tela            | o da tela                                                   | o da tela                                       | F10             |
| Entrega "Suprimida (processo fechado)" e permissão de ler públicos                                                 | `/administracao/integracoes`              | `workspace:manage`                                                                                                     | o da tela            | o da tela                                                   | o da tela                                       | F7, F9          |
| Forma da raia                                                                                                      | `/processos` e `/processos/execucao`      | as de hoje                                                                                                             | não se aplica        | não se aplica                                               | não se aplica                                   | F1              |

### 4.11 Observabilidade

Acrescentada em 24/12/2026, depois da cobrança do mantenedor. A régua é a rule `observability-delivery` (`.agents/rules/observability-delivery.md:9` `todo recurso novo ou alterado (rota, comando, fato, evento, mensagem, workflow, atividade, sinal, efeito do worker, tela, recurso de infraestrutura) é planejado e entregue`) e o [guia da observabilidade de recurso novo](../../../docs/guides/observabilidade-de-recurso-novo.md). Quatro regras da base valem para tudo aqui:

- o núcleo não loga: devolve o que decidiu como valor, e o adaptador escreve a linha (`GUIA/observabilidade-de-recurso-novo.md:198` `O resultado como valor (um veredito, uma contagem, um relatório), e a linha no adaptador que chama`);
- o fato gravado já é o registro durável: nenhuma linha repete que ele foi gravado (`GUIA/observabilidade-de-recurso-novo.md:224` `O fato já é o registro durável`);
- o workflow não abre span (`apps/backend/run/AGENTS.md:7` `nada novo nele pode abrir um`), e a linha dele sai pelo logger que se cala no replay (`RW/adapters/in/engine/InterpreterWorkflow.java:265` `private final Logger log = Workflow.getLogger(InterpreterWorkflow.class);`);
- só ids, chaves de etapa, códigos e contagens vão para o log. Nome de raia, nome de processo, texto de interação, documentação, extensão e valor de formulário ficam fora: aparecem no fato ou na tela, que pedem permissão.

#### Núcleo, libs puras e `process` (F2 a F8, F11 e F12)

**A base registra sozinha**, para gravar o rascunho, validar, comparar, publicar e simular, que são rotas que já existem (`BFF/process_routes.go:21` `"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/validations",`):

- a `request_completed` com a rota, o status e a duração, e o `requestId` (`RE/resources/META-INF/microprofile-config.properties:6` `quarkus.http.access-log.pattern=request_completed method=%m route=%{d,route} status=%s durationMs=%D`);
- o span com o modelo da rota e as medidas de volume, erro e latência;
- o erro inesperado, uma vez, em `ERROR` (`RE/java/dev/processplatform/rest/errors/CommonErrorMapper.java:45` `LOG.errorf(failure, "request_failed requestId=%s", requestId);`). É assim que aparece a quebra do hash do risco 2 (`PC/domain/model/ProcessDefinition.java:164` `private static void requireSameGraph(DraftRevision draft, Graph graph) {`): 500 na rota de publicar, no quadro "Erros do serviço" do dashboard **Logs**.

**A parte escreve:**

- nenhuma linha de log para problema de validação: o código, a mensagem e o elemento vão na resposta, para quem desenha. O serviço não loga erro esperado (`apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `` `domain`: erro esperado, sem log ``), e a falta do `code` no log é da base (D35);
- a leitura do documento antigo como um LaneSet implícito (D12) também não vira linha: é a mesma leitura toda vez, e não uma alternativa depois de falha;
- o `code` novo da recusa de simular (`process_not_executable`, F6), com status e texto no painel (`SH/api/process-errors.ts:23` `export const PROCESS_ERROR_MESSAGES: Readonly<`);
- a rota de leitura dos públicos (F7), com `{workspaceId}` no caminho.

#### Linhas de log novas

| Linha                                                            | Onde sai                   | Nível  | Campos                                                | Quando                                                         | Fatia |
| ---------------------------------------------------------------- | -------------------------- | ------ | ----------------------------------------------------- | -------------------------------------------------------------- | ----- |
| "Regra não decidiu; a decisão fica com uma pessoa"               | `run-worker`, workflow     | `WARN` | `run`, `operação`, `etapa`, `motivo`                  | a condição não se calcula, ou nenhuma saída serve (D38)        | F2    |
| "Mapeamento não calculado; a etapa segue sem o valor"            | `run-worker`, workflow     | `WARN` | `run`, `operação`, `etapa`, `código`                  | a entrada ou a saída de um subprocesso não se calcula (D38)    | F2    |
| "Execução recusada no início"                                    | `run-worker`, rota da fila | `WARN` | `execução`, `processo`, `versão`, `motivo`, `eventId` | a versão não existe, está desativada ou não é executável (D39) | F6    |
| "Public processes read"                                          | `integration`              | `INFO` | `workspaceId`, `integrationId`, `processes`           | a integração leu os públicos (D40)                             | F7    |
| "Process service did not list the public processes"              | `integration`              | `WARN` | `workspaceId` e a falha                               | o `process` não respondeu                                      | F7    |
| "Versão apoiada não foi lida; a conferência fica sem resultado"  | `run`, a API               | `WARN` | `processo`, `versão` e a falha                        | o `process` não respondeu na conferência de `supports`         | F8    |
| "Interação não modelada registrada"                              | `run-worker`, rota da fila | `INFO` | `execução`, `integração`, `eventId`                   | o processo aberto aceitou um sinal que o desenho não tem       | F9    |
| "Sinal externo recusado sem repetir" (já existe)                 | `run-worker`, rota da fila | `WARN` | ganha o motivo `process_closed`                       | o processo fechado recusou a interação                         | F9    |
| "Inbox message fanned out" (já existe)                           | `integration-consumer`     | `INFO` | ganha `suppressed`                                    | o evento de um processo fechado não foi entregue aos webhooks  | F9    |
| "Fluxo terminado com atividade avulsa aberta; a execução espera" | `run-worker`, workflow     | `INFO` | `run`, `operação`, `avulsas`                          | o caminho do desenho acabou e a avulsa segura a execução (D23) | F10   |

- Cada linha fica no idioma das vizinhas do serviço: português no `run`, inglês no `integration`.
- Na rota da fila, a linha reabre as chaves da mensagem, porque o caso de uso responde em outra thread (`RW/adapters/in/queue/ExternalSignalRequestedRoute.java:49` `.invoke(verdict -> LogContext.during(message.logFields(),`). O teste vizinho confere as chaves (`RWT/adapters/in/queue/ExternalSignalRequestedRouteTest.java:126` `log.assertCorrelated("Sinal externo recusado", "ws-1",`).
- O motivo da regra é o texto seguro que o interpretador já devolve (`PP/ExpressionEngine.java:19` `valor, nunca como exceção, com o motivo seguro para exibir. Não faz I/O e`). No mapeamento vai só o código, porque a mensagem junta o texto de vários campos (`PG/RunRules.java:19` `static final String INPUTS_NOT_EVALUATED = "inputs-not-evaluated";`).
- Nenhuma linha usa `code=` nem `state=` com valor que tenha maiúscula ou hífen: o Collector troca esse valor por `[redacted]` (`OST/config/collector.yaml:143` `((?i:\\b(?:code|state)\\s*=\\s*))[a-z_]*`). O estado do BPMN (`Completing`) cai nesse caso; se um dia for para o log, vai como `estado={}`.

#### Fatos da execução (`run-core` e `run-persistence`)

**A base registra sozinha**, para todo fato: a linha do tempo, a outbox com a correlação e o `traceparent`, e o registro de mudanças que atualiza a tela, na mesma transação (`RP/CommandRecords.java:119` `OutboxItem.of(workspace, facts.get(position),` e `RP/CommandRecords.java:126` `TimelineItem.of(workspace, written.run(), facts.get(position),`).

**A parte escreve** o tipo, o corpo em `RP/EventBodies.java` e o texto em `SH/process/timeline-text.ts`. Sem o texto, a tela mostra o nome do tipo (`SH/process/timeline-text.ts:279` `return text === undefined ? entry.type : text(entry);`).

| Fato (nomes propostos)                                                                  | Diz                                                                 | Sai do serviço                             | Fatia |
| --------------------------------------------------------------------------------------- | ------------------------------------------------------------------- | ------------------------------------------ | ----- |
| `run.interaction-recorded.v1`                                                           | o nome da interação e quem a registrou: a pessoa ou a integração    | não: sem esquema, fica na outbox           | F9    |
| `run.ad-hoc-activity-requested.v1`                                                      | a etapa ativa escolhida, o nome da tarefa e quem pediu              | sim, para a `run-inbox`, com esquema (4.7) | F10   |
| `run.ad-hoc-activity-cancel-requested.v1`                                               | a avulsa e quem pediu o cancelamento                                | sim, para a `run-inbox`, com esquema       | F10   |
| `run.ad-hoc-activity-rejected.v1`                                                       | o motivo: execução encerrada, etapa que já saiu ou processo fechado | não                                        | F10   |
| campo `adHoc` em `task.dispatched.v1` (4.7)                                             | a etapa aberta é avulsa                                             | sim, como hoje                             | F10   |
| valores de entrada e de saída nos fatos de abertura e de fim, só com `recordData` (D07) | o que a etapa recebeu e gravou                                      | não acrescenta destino                     | F11   |
| duração e esperado no fato de fim, só com `monitoring` (D08)                            | quanto durou e quanto se esperava                                   | não acrescenta destino                     | F11   |
| `run.scope-opened.v1` e `run.scope-closed.v1`                                           | o subprocesso embutido, a passagem e o estado final (D42)           | não                                        | F13   |

- Só sai do serviço o tipo com esquema ou da lista de comandos (`OB/Messages.java:32` `return commands.contains(type) || ContractSchemas.exists(type);`).
- O cancelamento da avulsa é rota na 4.6 e também chega ao motor por mensagem; a 4.7 só lista o tipo do pedido. O segundo tipo leva esquema, exemplos e destino, como o primeiro: sem o esquema, o trace o mostra como `unknown` (`OB/MessageSpan.java:75` `return ContractSchemas.exists(type) ? type : UNKNOWN_TYPE;`).
- Os corpos usam os nomes `runId` e `activationId`, que são os que viram chave de log (`OB/LogContext.java:77` `fields.put(ACTIVATION_ID, textOf(body, ACTIVATION_ID));`).
- O passo sem efeito não chama a atividade da projeção (`RW/adapters/in/engine/RunActivityCalls.java:85` `if (effects.isEmpty()) {`). Um fato de escopo num passo desses é comando novo no histórico: por isso ele só sai atrás do marcador `bpmn-scopes` da 4.5.

#### Medidas

**A base registra sozinha**: a `MessageAge` de cada mensagem no `run-worker` e no `task-consumer`, com o tipo (`RW/adapters/in/queue/InboxPoller.java:232` `measureAge(parsed, message);`), a `HumanWaitTime` da decisão, a `OutboxPending` da varredura e a `RunTransitions` do encerramento.

**A parte escreve:**

- `MonitoredElementDuration`, em ms, na F11 (D36): a constante em `OB/MetricLines.java` e a escrita em `RP/DynamoRuns.java`, ao lado da `RunTransitions`. As propriedades são `processId`, `element`, `kind` (`process` ou `step`), `expectedMs` e `exceeded`. O `run-worker` já tem o bloco que faz a linha sair crua (`apps/backend/run/worker/src/main/resources/application.properties:22` `quarkus.log.handler.console."emf".format=%s%n`).
- A propriedade `adHoc` na `HumanWaitTime`, na F10 (D41).

Duas atenções:

- a medida precisa do instante em que a etapa abriu, e a ativação não o guarda (`RC/domain/model/Activation.java:30` `public record Activation(ActivationId id, String step, String stepName,`). A marca de "acima do esperado" da tela precisa do mesmo dado, então o campo entra uma vez só. A ativação gravada antes dele fica sem medida;
- a `RunTransitions` conta as revisões gravadas (`RP/DynamoRuns.java:158` `metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),`). Com os escopos da F13, a execução com subprocesso pode gravar mais revisões, e o número sobe sem que nada tenha piorado. A tabela de medidas diz isso.

A tabela de medidas do guia de desempenho (`docs/guides/desempenho-e-recursos.md:161` `Da abertura à decisão da tarefa, em ms`) e a do guia da observabilidade ganham a medida nova e a propriedade.

#### Consumidores: `run-inbox`, `task` e `integration`

- **`run-inbox`**, **sozinho**: por mensagem, as chaves, a idade, o span com link e a falha (`RW/adapters/in/queue/InboxPoller.java:258` `try (MessageSpan span = MessageSpan.process(parsed.type(), origin)) {`). A mensagem entregue não tem linha própria. **A parte escreve** o resultado, nas rotas da tabela de linhas, e o fato da recusa da avulsa, porque uma pessoa espera a resposta na tela.
- **`task`**, **sozinho**: o span, as chaves, a idade e o `WARN` da falha de cada mensagem (`TX/adapters/in/queue/CommandsHandler.java:137` `"Inbox message failed; it returns to the queue messageId=%s"`). **A parte escreve** o `code` da decisão sem justificativa (`reason_required`, F11), com texto no painel. Os valores de `recordData` não entram em linha nenhuma.
- **`integration-consumer`**, **sozinho**: o span, as chaves e a linha por evento, com quantas inscrições o receberam (`IX/adapters/in/queue/InboxHandler.java:104` `LOG.infof("Inbox message fanned out messageId=%s eventId=%s type=%s"`). **A parte escreve** a contagem das suprimidas: o caso de uso hoje devolve um número só (`IC/application/service/FanOutEvent.java:60` `/** Quantas inscrições receberam o evento. */`) e passa a devolver os dois. A entrega suprimida fica na lista de entregas, com estado e texto próprios (`INT/webhook-delivery-view.ts:6` `const STATE_LABELS: Readonly<Record<DeliveryState, string>> = {`).
- **DLQ**: nenhuma fila nova. A regra do runbook sobre o sinal que ninguém espera (`docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md:23` `execução que não existe ou que não espera o evento) é reconhecida e não vai para a DLQ`) muda na F9: no processo aberto ele passa a ser registrado, e a repetição não o registra duas vezes.

#### `board`

- **Sozinho**: o vínculo recusado sai com o status na `request_completed`, e a falha ao ler a versão no `process` tem linha (`BA/out/rest/ProcessPublishedVersions.java:63` `"Process service did not describe the version processId=%s"`).
- **A parte escreve** só o texto da recusa por campo (`BC/domain/model/BindingActivation.java:104` `private void refuseProcess(BindingTerms terms, List<FieldRefusal> refusals) {`). É erro esperado: sem linha.

#### Traces

**A base registra sozinha:**

- o span de cada rota nova, no trace do BFF, e o da consulta ao `process`. O cliente novo do `integration` leva o `@RegisterClientHeaders`, como o do `run` (`RA/out/rest/ProcessClient.java:25` `@RegisterClientHeaders`);
- `publish <tipo>` e `process <tipo>`, com link, para as duas mensagens da avulsa, porque têm esquema;
- `UpdateWorkflow:<nome>`, dentro do consumo da mensagem, para o update da avulsa (`RWT/adapters/in/engine/WorkflowTracingReplayTest.java:208` `assertTrue(names.stream().anyMatch(n -> n.startsWith("UpdateWorkflow:")),`), e `RunActivity:` para cada projeção.

**A parte escreve:**

- nenhum span e nenhum atributo: a lista do Collector é fechada (`OST/config/collector.yaml:58` `allow_all_keys: false`);
- os contratos: `run.ad-hoc-activity-requested.v1` e o do cancelamento, com o campo `traceparent` (`CT/schemas/run.external-signal-requested.v1.json:70` `"traceparent": {`) e um exemplo `with-traceparent.json`. Os três esquemas que ganham campo opcional já o têm (`CT/schemas/task.dispatched.v1.json:80` `"traceparent": {`);
- a rota de leitura dos públicos (F7) na lista que não aceita o trace de quem chama de fora: ela sai do `tenant-paths` (`apps/backend/integration/src/main/resources/application.properties:25` `processplatform.tracing.untrusted-paths=${quarkus.oidc.ingest.tenant-paths}`), e o caminho novo entra nele;
- as histórias novas (F10 e F13) nas **duas** listas de replay (`RWT/adapters/in/engine/RecordedHistoriesReplayTest.java:63` `private static final List<String> HISTORIES = List.of("person-steps",` e `RWT/adapters/in/engine/WorkflowTracingReplayTest.java:65` `private static final List<String> HISTORIES = List.of("person-steps",`): a segunda prova que nenhum span se repete, e esquecê-la não quebra teste nenhum.

#### BFF e painel

- **BFF**, **sozinho**: uma `request_completed` por pedido, com `workspaceId`, `cardId` e `runId` do caminho (`BFF/router.go:87` `var correlationPathValues = []string{"workspaceId", "cardId", "runId"}`), o span e a falha do repasse (`BFF/run_routes.go:50` `logEvent: "run_relay_failed",`). **A parte escreve** só as rotas na lista (F9, F10 e F13), com esses nomes de parâmetro.
- **Painel**: do navegador não sai sinal nenhum (`GUIA/observabilidade-de-recurso-novo.md:342` `Do navegador não sai sinal nenhum.`). **A parte escreve** o texto de cada fato e de cada `code` novo (`process_closed` em `SH/api/run-errors.ts`, `process_not_executable` em `SH/api/process-errors.ts`, `reason_required` em `SH/api/task-errors.ts` e `target_not_executable` em `SH/api/migration-block-texts.ts`) e os estados de falha da tabela da 4.10.

#### Painel do Grafana e alerta

O dashboard local de execuções (D34) nasce na F2, ou na primeira fatia de outra parte que precisar dele: `OST/config/grafana-dashboard-runs.json` (novo) e, em `OST/main.tf`, a variável e o `printf` que gravam o arquivo, como os quatro de hoje (`OST/main.tf:222` `STACK_DASHBOARD                       = file("${path.module}/config/grafana-dashboard-stack.json")`). Quadros desta parte:

| Quadro                      | Mostra                                                                                                         | Consulta ao Loki  | Fatia                            |
| --------------------------- | -------------------------------------------------------------------------------------------------------------- | ----------------- | -------------------------------- |
| Avisos das execuções        | regra que não decidiu, mapeamento não calculado, início recusado, interação recusada e versão apoiada não lida | a primeira abaixo | F2; F6, F8 e F9 só aparecem nele |
| Leituras de fora            | quem leu os processos públicos                                                                                 | a segunda         | F7                               |
| Interações não modeladas    | as aceitas, com a execução                                                                                     | a terceira        | F9                               |
| Webhooks suprimidos         | os eventos de processo fechado que não saíram                                                                  | a quarta          | F9                               |
| Espera das avulsas          | o tempo até a decisão, em ms                                                                                   | a quinta          | F10                              |
| Elementos acima do esperado | quantos passaram do esperado, por processo                                                                     | a sexta           | F11                              |

```logql
{service_name=~"run|run-worker", level="WARN"}
{service_name="integration"} |= `Public processes read`
{service_name="run-worker"} |= `Interação não modelada registrada`
{service_name="integration-consumer"} |= `Inbox message fanned out` != `suppressed=0`
max_over_time({service_name=~"task.*"} |= `CloudWatchMetrics` |= `HumanWaitTime` | json adHoc="adHoc", wait="HumanWaitTime" | adHoc="true" | unwrap wait [$__range])
sum by (processId) (count_over_time({service_name="run-worker"} |= `CloudWatchMetrics` |= `MonitoredElementDuration` | json processId="processId", exceeded="exceeded" | exceeded="true" [$__range]))
```

Nenhum alarme: espera o gatilho do ADR 0011. As consultas não foram executadas.

#### Como quem opera vê cada elemento

| Elemento                                                      | Funcionou                                                                                        | Foi recusado, ficou de fora ou parou                                                                                                            |
| ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| Forma, conjuntos, orientação e matriz das raias (F1, F3 e F4) | tela do editor e da execução; mudança na comparação de revisões                                  | problema de validação na tela; hash quebrado: `request_failed` do `process`                                                                     |
| Elemento de partição (F5)                                     | a pertença calculada na tela                                                                     | `lane-partition-*` na lista de problemas; `422` na rota de publicar                                                                             |
| `processo.estado` (F2)                                        | o ramo seguido, no fato da decisão automática                                                    | linha "Regra não decidiu" ou "Mapeamento não calculado"                                                                                         |
| `processType` e `isExecutable` (F6)                           | o tipo na versão; vínculo e início como hoje                                                     | texto no campo do vínculo e na simulação; execução que nasce encerrada, com o motivo na linha do tempo, e a linha "Execução recusada no início" |
| Processo público (F7)                                         | linha "Public processes read"                                                                    | `public-process-executable` e `public-internal-activity` na tela; `403` na rota de leitura; `WARN` quando o `process` não responde              |
| `supports` (F8)                                               | o resultado da conferência na tela da execução                                                   | o passo que não casou, na tela; "não conferido" na tela e a linha `WARN`                                                                        |
| `isClosed` (F9)                                               | fato da interação na linha do tempo e linha `INFO`                                               | recusa com `process_closed` na tela e na linha; entrega "Suprimida" na lista e `suppressed` na linha do fan-out                                 |
| Tarefa avulsa (F10)                                           | fato do pedido, tarefa marcada "Avulsa", decisão na linha do tempo e `HumanWaitTime` com `adHoc` | fato da recusa com o motivo; "Fluxo terminado com atividade avulsa aberta" quando ela segura a execução                                         |
| Auditing (F11)                                                | valores e justificativa na linha do tempo                                                        | `reason_required` na tela da tarefa                                                                                                             |
| Monitoring (F11)                                              | duração e esperado no fato de fim; `MonitoredElementDuration`                                    | marca na tela enquanto a etapa está aberta; `exceeded` na medida quando ela termina                                                             |
| Atividade sem entrada (F12)                                   | o fato de abertura dela junto com o início                                                       | problema de validação nos outros tipos de nó                                                                                                    |
| Estado e escopos (F13)                                        | estado e lista de escopos na tela; fatos do subprocesso                                          | o estado final `Failed` ou `Terminated` do escopo, na tela e no fato                                                                            |

## 5. Fatias

Cada fatia é sub-issue da #170, cabe num PR e entrega o que lista de ponta a ponta. A ordem começa pelo que não toca os arquivos do primeiro pacote da jarvis. Os casos de execução entram na suíte de conformidade (`plans/backend/13-catalogo-de-nos-bpmn.md:88` `cada requisito de execução ganha um caso`).

### Dependência do plano: parte 9 (#164)

O plano diz que a parte 15 depende da 9. O que desta parte precisa dela:

- **Precisa**: a F5, porque o elemento de partição de referência é um `Resource` (`SPEC:14179` `a single LaneSet MUST define partition element of the same type`, cujo exemplo na L14179 é o Resource), e a `main` não tem `Resource` (`PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`).
- **Não precisa**: as outras 12 fatias. Os recursos do Process (04:04-142 e 143) são da própria parte 9; a fatia 9.7 cria o membro `process` e a seção de recursos do processo, que a F6 estende.
- **Cadeia**: no plano, a 9 depende da 8, mas o desenho da parte 9 mostra que só 07:07-139 precisa dela; a F5 precisa das fatias 9.3 e 9.4, que dependem da F1 da parte 1, e não da parte 8.
- **Começa antes**: F1 e F2 já; F3, F4 e F6 depois do merge da F1 da jarvis (#179), sem esperar a parte 9.

### F1. Raia na forma do BPMN (retângulo fechado e rótulo)

- **Objetivo:** A raia do canvas e do diagrama da execução é um retângulo fechado de cantos retos, em linha simples contínua, com o nome dentro dela e sem linha entre o nome e o conteúdo.
- **Depende de:** nenhuma.
- **Estimativa:** 2. Conta: desenho da raia com comprimento calculado pelos blocos (1), testes e e2e (1).
- **Toca arquivos da jarvis:** Não.
- **Projetos:** backoffice, backoffice-e2e.
- **Arquivos:** FE/lanes-layer.tsx, FE/lanes-layer.spec.tsx, SCSS/_custom.scss, apps/frontend/backoffice-e2e/src/process-editor.spec.ts.
- **Observabilidade:** sem sinal novo.
  - **O que já se registra:** a raia é desenho no navegador. Ela não faz pedido, não grava fato e não trata erro, e do navegador não sai sinal nenhum (`GUIA/observabilidade-de-recurso-novo.md:342` `Do navegador não sai sinal nenhum.`). O BFF registra o que a tela já pedia, uma `request_completed` por pedido, com a rota, o status, a duração e o `workspaceId` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`): ler e gravar o rascunho no editor (`BFF/process_routes.go:19` `"PUT /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft",`) e ler a execução (`BFF/run_routes.go:13` `"GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}",`), que leva também o `runId`.
  - **Por que nada mais:** a fatia já foi feita (PR #227), e o commit `b611714ef` toca só `FE/lanes-layer.tsx`, o teste dele e `SCSS/_custom.scss`. Nenhum pedido, corpo ou erro mudou.
  - **Prova:** o teste do BFF que já confere os ids do caminho na linha (`BFF/router_test.go:173` `func TestRouterLevaOsIdentificadoresDaRotaNaLinhaDoPedido(t *testing.T) {`). No fechamento: abrir o editor e uma execução pela tela e achar as duas linhas no dashboard **Logs**, pelo `X-Request-Id`.
- **Requisitos (3) e prova de cada um:**

| Requisito | Prova                                                                                 |
| --------- | ------------------------------------------------------------------------------------- |
| 04:04-157 | teste de unidade do LanesLayer e e2e: o nome aparece dentro da forma, no topo         |
| 04:04-158 | teste de unidade e e2e: quatro bordas, linha simples contínua e cantos retos          |
| 04:04-159 | teste de unidade e e2e: nenhuma linha separa o nome do conteúdo na raia sem sub-raias |

### F2. Atributos da instância nas expressões (processo.estado)

- **Objetivo:** A pessoa escreve processo.estado numa condição ou num mapeamento; a publicação aceita, a simulação e a execução avaliam.
- **Depende de:** nenhuma (os valores além de Active chegam com as partes que criam os estados, ver F13); mexe nos mesmos arquivos de expressão da fatia 9.5 (raiz atividades): uma depois da outra.
- **Estimativa:** 5. Conta: porta de expressão, CEL e validação (2), painel, casos e e2e (1); observabilidade: linhas do worker com teste (1) e dashboard local de execuções (1). Eram 3 antes da observabilidade.
- **Toca arquivos da jarvis:** Sim, só em `properties/available-data.tsx` (acrescentar o dado à lista de dados disponíveis). Nenhum dos arquivos Java da lista.
- **Projetos:** process-graph, process-cel, process-core, run-worker, infra/terraform, backoffice, backoffice-e2e.
- **Arquivos:** PP/ExpressionEngine.java, PG/RunExpressions.java, PG/ProcessState.java (novo), CEL/CelExpressionEngine.java, PC/domain/model/ExpressionFinding.java, CF/ProcessCases.java, FE/model/expression-roots.ts, FE/properties/available-data.tsx, apps/frontend/backoffice-e2e/src/process-data-flow.spec.ts.
- **Observabilidade:** o motivo da expressão que falha deixa de se perder na execução real (D38).
  - **Já vem da base:** publicar e simular são rotas que existem, e a simulação já mostra o motivo (`PC/domain/model/Simulation.java:151` `issues.add(nodeIssue(RunRules.UNDECIDED, step, name, reason));`). Na execução, os dois efeitos são descartados (`RW/adapters/in/engine/InterpreterWorkflow.java:1477` `default -> List.of();`).
  - **Log:** duas linhas `WARN` no workflow, "Regra não decidiu; a decisão fica com uma pessoa" e "Mapeamento não calculado; a etapa segue sem o valor", com `run={}` e `operação={}` (D37). Valem para toda expressão, e não só para `processo.estado`. Se a 9.5 entrar antes com elas, a F2 só confere.
  - **Medida e trace:** nenhum novo. A projeção do passo já tem o span `RunActivity:`, e a linha de log não é comando do workflow, então o histórico não muda.
  - **Painel:** cria o dashboard local de execuções (D34), com o quadro "Avisos das execuções", ou só acrescenta o quadro, se outra parte já o criou.
  - **Arquivos a mais:** RW/adapters/in/engine/InterpreterWorkflow.java, RWT/adapters/in/engine/InterpreterWorkflowTest.java, OST/config/grafana-dashboard-runs.json (novo), OST/main.tf, ADR/0051-pilha-local-de-observabilidade.md, docs/guides/observabilidade-local.md.
  - **Prova:** teste do workflow com uma condição que não se calcula e outro com um mapeamento, cada um conferindo a linha com o `CapturedLog` (`RWT/CapturedLog.java:39` `public ExtLogRecord lineStartingWith(String start) {`); nenhum teste confere hoje uma linha do workflow, e este é o primeiro. As duas listas de replay passam sem história nova. No fechamento: publicar um processo com uma condição que junta `processo.estado` ao dado de uma etapa que ficou sem preencher, iniciar pelo quadro de cartões e ver a linha nos avisos.
- **Requisitos (1) e prova de cada um:**

| Requisito | Prova                                                                                                                                                          |
| --------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-147 | caso novo na suíte com processo.estado numa condição; teste do ExpressionFinding (raiz processo aceita, outro caminho recusado); e2e de publicação e simulação |

### F3. Conjuntos de raias, sub-raias e raias em subprocesso

- **Objetivo:** O processo e cada subprocesso têm vários LaneSets, com nome, raias aninhadas, flowNodeRefs, documentation e extensões; a tela cria, ordena, aninha e remove.
- **Depende de:** F1 da parte 1 (#179) na main; F1 desta parte.
- **Estimativa:** 13. Conta: modelo e documento com compatibilidade (3), validação, forma canônica e comparação de revisões (2), papel no compilador (1), painel com árvore, canvas aninhado, subprocesso e remoção (5), contratos, e2e e casos (2).
- **Toca arquivos da jarvis:** Sim: `Graph.java`, `DocumentReader.java`, `DocumentWriter.java`, `RunCompiler.java`, `openapi.yaml` do process, `document.ts` e `properties/`.
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e.
- **Arquivos:** PG/LaneSet.java (novo), PG/BaseDetails.java (novo), PG/Lane.java, PG/Graph.java, PG/RunCompiler.java, PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/LaneRules.java, PC/domain/model/CanonicalGraph.java, PC/domain/model/RevisionDiff.java, PC/domain/model/LaneChange.java, PA/in/rest/ComparisonResponse.java, apps/backend/process/openapi/openapi.yaml, FE/model/document.ts, FE/model/draft.ts, FE/document-payload.ts, FE/properties/lanes-editor.tsx, FE/lanes-layer.tsx, FE/process-editor.tsx, FE/viewer/run-canvas.tsx, apps/frontend/backoffice-e2e/src/process-editor-operations.spec.ts, apps/frontend/backoffice-e2e/src/support/process-service/revision-diff.ts, apps/frontend/backoffice-e2e/src/process-lanes.spec.ts (novo).
- **Observabilidade:** sem sinal novo no log, na medida ou no trace.
  - **Já vem da base:** gravar, validar, comparar e publicar são rotas que existem no `process` e no BFF, com a `request_completed`, o span e as medidas por rota. A quebra do hash (risco 2) sai como 500 e uma linha `ERROR` com o `requestId` (`RE/java/dev/processplatform/rest/errors/CommonErrorMapper.java:45` `LOG.errorf(failure, "request_failed requestId=%s", requestId);`).
  - **O que se escreve:** o código de cada recusa (`unknown-flow-node` e os outros da 4.3) na resposta da validação, com a raia e o conjunto; a mudança de conjunto e de sub-raia na comparação de revisões, que é onde se vê uma raia perdida no salvamento (risco 3).
  - **Por que nada mais:** o `process` não loga erro esperado (`apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `` `domain`: erro esperado, sem log ``), a raia não muda a execução (D10), e a leitura do documento antigo não é alternativa depois de falha. A linha do `process` sem `workspaceId` é da issue da base (D35), que entra antes desta fatia.
  - **Prova:** o teste da comparação de revisões com raia removida e com conjunto novo; o teste do hash de referência da 4.1. No fechamento: publicar com uma raia inválida e achar o `422` na rota de versões, no dashboard **Serviço** do `process`.
- **Requisitos (22) e prova de cada um:**

| Requisito | Prova                                                                                                                |
| --------- | -------------------------------------------------------------------------------------------------------------------- |
| 01:01-027 | e2e cria raia num LaneSet e publica                                                                                  |
| 01:01-050 | teste de ida e volta do documento (laneSet com id, lane com name, childLaneSet, flowNodeRefs) e e2e                  |
| 01:01-051 | teste de ida e volta do id do LaneSet                                                                                |
| 01:01-052 | teste de ida e volta do nome da raia e e2e de renomear                                                               |
| 01:01-053 | teste do documento com childLaneSet e e2e de sub-raia                                                                |
| 01:01-054 | teste: flowNodeRefs no modelo e no documento                                                                         |
| 03:03-030 | teste de vários LaneSets por nível, no processo e no subprocesso                                                     |
| 04:04-160 | casos que já existem (a raia não muda o caminho; o nome vira papel) e caso com sub-raia                              |
| 04:04-161 | e2e de aninhar raia; teste de que o papel é o da raia mais interna                                                   |
| 04:04-163 | teste do leitor: raia sempre dentro de um LaneSet                                                                    |
| 04:04-164 | teste do modelo e da tela do LaneSet                                                                                 |
| 04:04-165 | e2e com dois LaneSets no mesmo processo; teste de validação por conjunto                                             |
| 04:04-166 | teste de ida e volta de documentation e extensionValues do LaneSet                                                   |
| 04:04-167 | teste do name opcional do LaneSet e e2e de editar                                                                    |
| 04:04-168 | e2e: o nome do LaneSet aparece no painel lateral e não no canvas                                                     |
| 04:04-169 | teste: o LaneSet expõe o processo ou o subprocesso dono                                                              |
| 04:04-170 | e2e de criar, ordenar e remover raias                                                                                |
| 04:04-171 | teste: parentLane do LaneSet filho aponta a raia pai                                                                 |
| 04:04-174 | teste de ida e volta de documentation e extensionValues da Lane e e2e                                                |
| 04:04-175 | teste do nome e e2e de renomear                                                                                      |
| 04:04-178 | teste de childLaneSet no modelo, no documento e no hash                                                              |
| 04:04-179 | teste de unknown-flow-node e de nó em duas raias do mesmo conjunto; teste do evento preso, que segue a raia da etapa |

### F4. Raias horizontais e em matriz

- **Objetivo:** Cada LaneSet é desenhado na vertical ou na horizontal, e a tela mostra duas partições em matriz.
- **Depende de:** F3 desta parte; parte 16 para o que depende de Pool.
- **Estimativa:** 8. Conta: geometria horizontal (2), matriz e seletor de partição (3), arraste, posição e arranjo (2), e2e (1).
- **Toca arquivos da jarvis:** Sim: `document.ts` e `properties/`.
- **Projetos:** backoffice, backoffice-e2e.
- **Arquivos:** FE/model/document.ts, FE/model/auto-layout.ts, FE/model/arrange.ts, FE/lanes-layer.tsx, FE/properties/lanes-editor.tsx, FE/viewer/run-arrangement.ts, SCSS/_custom.scss, apps/frontend/backoffice-e2e/src/process-lanes.spec.ts (novo na F3).
- **Observabilidade:** sem sinal novo.
  - **O que já se registra:** só o painel muda. A orientação vai no documento, pelo mesmo pedido de gravar o rascunho, e o BFF e o `process` registram esse pedido (`BFF/process_routes.go:19` `"PUT /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft",`). A escolha da matriz fica no navegador e não chega ao servidor.
  - **Por que nada mais:** a orientação é apresentação, fora do modelo e do hash (D15): não há decisão de serviço nem de execução para registrar.
  - **Prova:** nenhum teste de sinal; os e2e da fatia. No fechamento: mudar a orientação, salvar e achar a gravação do rascunho no dashboard **Logs**.
- **Requisitos (6) e prova de cada um:**

| Requisito | Prova                                                                 |
| --------- | --------------------------------------------------------------------- |
| 01:01-553 | e2e com raias nas duas direções (o Pool é da parte 16)                |
| 01:01-569 | e2e de raia horizontal                                                |
| 01:01-685 | e2e de raia horizontal e de matriz                                    |
| 04:04-089 | e2e de raia horizontal e dentro de subprocesso                        |
| 04:04-156 | e2e de raia horizontal e dentro de subprocesso                        |
| 04:04-162 | e2e de matriz; teste de que o nó pertence a uma raia de cada partição |

### F5. Elemento de partição da raia

- **Objetivo:** A raia declara partitionElement ou partitionElementRef, e a ferramenta determina por ele os nós da raia.
- **Depende de:** F3 desta parte; fatias 9.3 (Resource declarado) e 9.4 (ResourceRole nos nós) da parte 9 (#164); outros tipos entram com as partes 1 (F7), 16 e 19.
- **Estimativa:** 8. Conta: modelo e documento (2), regras de publicação (2), painel com escolha e pertença calculada (3), e2e e casos (1).
- **Toca arquivos da jarvis:** Sim: `DocumentReader.java`, `DocumentWriter.java`, `document.ts` e `properties/`.
- **Projetos:** process-graph, process-document, process-core, backoffice, backoffice-e2e.
- **Arquivos:** PG/Lane.java, PG/PartitionElement.java (novo), PG/LanePartitions.java (novo), PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/LaneRules.java, PC/domain/model/CanonicalGraph.java, FE/properties/lanes-editor.tsx, FE/model/document.ts, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-lanes.spec.ts (novo na F3).
- **Observabilidade:** sem sinal novo no log, na medida ou no trace.
  - **Já vem da base:** a recusa de publicar sai como `422` na rota de versões (`PA/in/rest/ErrorMapper.java:64` `case INVALID_GRAPH, INVALID_DESTINATION -> UNPROCESSABLE;`).
  - **O que se escreve:** os códigos `lane-partition-type`, `lane-partition-both` e `lane-partition-mismatch` na resposta, com a raia; na divergência, também os nós que sobram e os que faltam, para a pessoa ver por que a ferramenta discorda dela (D16).
  - **Por que nada mais:** a pertença é calculada no editor e conferida na publicação; a execução não a lê.
  - **Prova:** o teste de cada código confere a raia e, na divergência, a lista de nós. No fechamento: publicar com uma divergência e ver a mensagem na lista de problemas e o `422` no dashboard **Serviço** do `process`.
- **Requisitos (4) e prova de cada um:**

| Requisito | Prova                                                                                       |
| --------- | ------------------------------------------------------------------------------------------- |
| 04:04-172 | caso na suíte: os nós que referenciam o elemento são os da raia; e2e de escolher o elemento |
| 04:04-173 | teste de publicação com o código lane-partition-type                                        |
| 04:04-176 | teste do documento e da validação do elemento contido na raia                               |
| 04:04-177 | teste da referência por id e do código lane-partition-both                                  |

### F6. Tipos de processo: processType e isExecutable

- **Objetivo:** A pessoa diz se o processo é privado, público ou indefinido e se é executável, na mesma seção em que ficam os recursos do processo (fatia 9.7); o não executável publica como documentação e nenhum caminho o inicia. As recusas de errorCode e escalationCode que as partes 1, 4 e 5 criarem passam a valer só para o executável.
- **Depende de:** F1 da parte 1 (#179) na main; usa o membro process da fatia 9.7 (ou o cria, se vier antes).
- **Estimativa:** 13. Conta: atributos no documento e na forma canônica (2), perfil de validação (3), recusa de partida no process, no board, no run e na migração (3), tela de propriedades (3), contratos, e2e e casos (2); observabilidade (1). São 14 na conta e 13 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `Graph.java`, `DocumentReader.java`, `DocumentWriter.java`, `openapi.yaml` do process e do run, `document.ts`.
- **Projetos:** process-graph, process-document, process-core, process, board-core, board, run-core, run-worker, run, backoffice, backoffice-e2e.
- **Arquivos:** PG/ProcessAttributes.java (novo), PG/Graph.java, PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/CanonicalGraph.java, PC/domain/model/GraphValidator.java, PC/domain/model/ProcessAttributeRules.java (novo), PC/domain/model/CallRules.java, PC/domain/model/EventRules.java (novo na parte 1), PC/application/service/SimulateProcess.java, PA/in/rest/VersionSummaryResponse.java, apps/backend/process/openapi/openapi.yaml, BC/domain/model/PublishedVersion.java, BC/domain/model/BindingActivation.java, BA/out/rest/ProcessPublishedVersions.java, RC/domain/model/PublishedVersion.java, RC/domain/model/ProcessRun.java, RW/adapters/out/rest/ProcessApi.java, RW/adapters/out/migration/ProcessMigrationTargets.java, apps/backend/run/openapi/openapi.yaml, FE/process-properties-dialog.tsx (novo), FE/process-editor.tsx, FE/model/document.ts, FE/model/draft.ts, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/support/process-service/, apps/frontend/backoffice-e2e/src/process-attributes.spec.ts (novo).
- **Observabilidade:** a execução recusada no início passa a deixar linha (D39).
  - **Já vem da base:** o fato `run.closed.v1`, com o motivo, e o texto "Falha ao executar" na linha do tempo (`SH/process/timeline-text.ts:65` `return withReason('Falha ao executar', reason);`); a idade e o span da mensagem de início; o status do vínculo e da simulação recusados. A `RunTransitions` não conta essa execução, porque a medida só sai na gravação seguinte à criação (`RP/DynamoRuns.java:147` `.invoke(() -> measureTransitions(change, stored));`).
  - **Log:** `WARN` "Execução recusada no início", na rota da fila, com o motivo. Vale também para a versão ausente e a desativada, que hoje passam caladas: a rota descarta o resultado (`RW/adapters/in/queue/StartRequestedRoute.java:41` `.replaceWithVoid();`).
  - **Recusas na tela:** `process_not_executable` na simulação, o texto no campo da versão no vínculo, `call-not-executable` na publicação e `target_not_executable` na migração, ao lado do motivo que já existe (`RC/domain/model/MigrationBlock.java:40` `TARGET_INACTIVE("target_inactive",`).
  - **Medida e trace:** nenhum novo.
  - **Painel:** a linha entra no quadro "Avisos das execuções".
  - **Arquivos a mais:** RC/application/service/RecordRunStart.java, RW/adapters/in/queue/StartRequestedRoute.java, RWT/adapters/in/queue/StartRequestedRouteTest.java (novo), RC/domain/model/MigrationBlock.java, SH/api/process-errors.ts, SH/api/migration-block-texts.ts.
  - **Prova:** teste da rota no molde de `RWT/adapters/in/queue/ExternalSignalRequestedRouteTest.java:119` `void keepsTheKeysOfTheMessageInTheRefusal() {`: a recusa escreve a linha com as chaves, e a mensagem repetida de uma execução já encerrada não escreve. No fechamento: a tela não deixa vincular o não executável, então a recusa é provocada desativando a versão de um vínculo e movendo o cartão; conferir a linha no quadro e o motivo na linha do tempo.
- **Requisitos (14) e prova de cada um:**

| Requisito | Prova                                                                                                        |
| --------- | ------------------------------------------------------------------------------------------------------------ |
| 03:03-026 | teste de ida e volta de documentation e extensões do contêiner (processo e subprocesso)                      |
| 03:03-114 | teste puro: processo não executável toma isImmediate ausente como falso (o atributo da ligação é da parte 6) |
| 04:04-117 | casos que já existem e e2e de publicação                                                                     |
| 04:04-118 | e2e de publicar processo de um passo humano e processo chamado                                               |
| 04:04-124 | teste de documento com laneSets e documentation (o resto fecha com as partes 1, 12 e 14)                     |
| 04:04-125 | teste de ida e volta de processType e e2e                                                                    |
| 04:04-127 | caso: processo Private publica e executa                                                                     |
| 04:04-128 | teste do padrão: ausente é verdadeiro em None e Private e falso em Public                                    |
| 04:04-129 | caso: executável publica, vincula e inicia                                                                   |
| 04:04-130 | teste do perfil de validação; recusa de vínculo, de início, de chamada e de simulação; e2e                   |
| 04:04-149 | e2e dos tipos privado não executável e executável (o público fecha na F7)                                    |
| 04:04-150 | teste de autorização que já existe: processo interno ao workspace                                            |
| 04:04-151 | caso e e2e                                                                                                   |
| 04:04-152 | e2e publica não executável sem expressão formal                                                              |

### F7. Processo público

- **Objetivo:** O processo público contém só o que comunica, nunca inicia instância e é visível a quem de fora tem permissão.
- **Depende de:** F6 desta parte; parte 16 para usar o público num Pool; parte 4 para o temporizador por definição de evento; D20.
- **Estimativa:** 8. Conta: perfil público de validação (2), leitura externa pelo integration (3), tela (1), e2e e casos (2); observabilidade (1). São 9 na conta e 8 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `openapi.yaml` do process (rota de leitura dos públicos).
- **Projetos:** process-core, process, integration-core, integration, infra/terraform, backoffice, backoffice-e2e.
- **Arquivos:** PC/domain/model/ProcessAttributeRules.java (novo na F6), PA/in/rest/VersionsResource.java, apps/backend/process/openapi/openapi.yaml, apps/backend/integration/openapi/openapi.yaml, apps/backend/integration/serverless.yml, IC/application/service/ListPublicProcesses.java (novo), FE/process-properties-dialog.tsx (novo na F6), apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/inbound-form-dialog.tsx, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/inbound-integrations.spec.ts.
- **Observabilidade:** a leitura de fora diz quem leu (D40).
  - **Já vem da base:** a `request_completed`, o span e as medidas da rota nova no `integration`, e a consulta ao `process` como span de cliente no mesmo trace.
  - **Log:** `INFO` "Public processes read", com `workspaceId`, `integrationId` e quantos processos saíram; `WARN` "Process service did not list the public processes" quando o `process` não responde, no molde do `board` (`BA/out/rest/ProcessPublishedVersions.java:62` `LOG.warnf(failure,`). A recusa por permissão é erro esperado: fica no `403` da rota.
  - **Trace:** o caminho novo entra no `tenant-paths` do token de ingestão, de onde sai a lista de quem não escolhe o trace da plataforma (`apps/backend/integration/src/main/resources/application.properties:25` `processplatform.tracing.untrusted-paths=${quarkus.oidc.ingest.tenant-paths}`). O cliente do `process` leva o `@RegisterClientHeaders`, para o `requestId` seguir.
  - **Medida:** nenhuma; o volume e o erro da rota já saem do trace.
  - **Painel:** quadro "Leituras de fora".
  - **Arquivos a mais:** apps/backend/integration/src/main/resources/application.properties, IA/in/rest/PublicProcessesResource.java (novo), IA/out/rest/ProcessClient.java (novo), IA/out/rest/PublishedPublicProcesses.java (novo), OST/config/grafana-dashboard-runs.json (novo na F2).
  - **Prova:** teste do recurso com a linha e os ids; teste do adaptador com o `process` fora do ar; caso do trace no molde de `apps/backend/integration/src/test/java/dev/processplatform/integration/adapters/in/rest/TracingTest.java:110` `void startsANewTraceForTheRouteCalledFromOutside() {`. No fechamento: ler os públicos com o token de uma integração e ver a linha no quadro e o trace novo, com o `process` dentro.
- **Requisitos (6) e prova de cada um:**

| Requisito | Prova                                                           |
| --------- | --------------------------------------------------------------- |
| 04:04-126 | e2e publica o público e a integração o lê; teste de permissão   |
| 04:04-131 | caso: público sem isExecutable não inicia                       |
| 04:04-132 | teste de publicação com o código public-process-executable      |
| 04:04-154 | teste de publicação com o código public-internal-activity e e2e |
| 04:04-199 | caso: Exclusive Gateway sem condição publica no público         |
| 04:04-200 | caso: temporizador sem duração publica no público               |

### F8. supports: um processo apoia outro

- **Objetivo:** A pessoa declara quais processos este apoia, e cada execução mostra se os passos dela valem para o processo apoiado.
- **Depende de:** F6 e F7 desta parte; F4 da parte 1 (#182) para Receive Task e mensagens; parte 4 para o lançamento de mensagem; D21.
- **Estimativa:** 8. Conta: atributo e validação (1), conferência de instância como função pura (3), leitura no run e tela (3), e2e e casos (1); observabilidade (1). São 9 na conta e 8 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `DocumentReader.java`, `DocumentWriter.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, process-document, process-core, run-core, run, backoffice, backoffice-e2e.
- **Arquivos:** PG/ProcessAttributes.java (novo na F6), PG/SupportCheck.java (novo), PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/ProcessAttributeRules.java (novo na F6), RC/application/service/ViewRun.java, apps/backend/run/openapi/openapi.yaml, FE/process-properties-dialog.tsx (novo na F6), FE/viewer/process-run-viewer.tsx, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-attributes.spec.ts (novo na F6).
- **Observabilidade:** a conferência que não pôde ser feita aparece como tal.
  - **Já vem da base:** o span da consulta à versão apoiada, dentro do trace do pedido; a demora dela entra na latência da rota da execução.
  - **O que se escreve:** a resposta distingue três resultados: vale, não vale (com o passo que não casou) e não conferido (com o motivo: sem permissão, versão que não existe ou `process` fora do ar). Sem isso, uma falha do `process` derruba a leitura da execução inteira: o adaptador de hoje só trata `404` e `403` (`RA/out/rest/ProcessGraphsAdapter.java:47` `.onFailure(ProcessGraphsAdapter::isForbidden)`).
  - **Log:** `WARN` "Versão apoiada não foi lida; a conferência fica sem resultado", com o processo e a versão, só para a dependência fora do ar. "Não vale" é resultado, e não erro: sem linha.
  - **Medida:** nenhuma; a conferência roda na leitura e não fecha intervalo.
  - **Painel:** a linha entra no quadro "Avisos das execuções", que lê também o `run`.
  - **Arquivos a mais:** RA/out/rest/ProcessGraphsAdapter.java, apps/backend/run/src/test/java/dev/processplatform/run/adapters/out/rest/ProcessGraphsAdapterTest.java.
  - **Prova:** teste do adaptador com o `process` fora do ar (a linha e o resultado "não conferido") e e2e da tela com esse resultado. No fechamento: abrir uma execução com `supports` e ver, no trace do pedido, a consulta ao `process`.
- **Requisitos (7) e prova de cada um:**

| Requisito | Prova                                                                         |
| --------- | ----------------------------------------------------------------------------- |
| 04:04-139 | e2e de escolher processos apoiados; teste de ida e volta                      |
| 04:04-193 | caso: instância com atividade a mais vale para o original                     |
| 04:04-194 | teste: a declaração publica mesmo sem a conferência passar                    |
| 04:04-195 | caso: instância do privado vale para o público                                |
| 04:04-196 | caso: processo diferente apoia o outro                                        |
| 04:04-197 | caso: eventos no lugar de Send e Receive Task, com a mesma ordem de mensagens |
| 04:04-198 | caso: o que o público não especifica é aceito                                 |

### F9. isClosed: interações não modeladas

- **Objetivo:** O processo aberto aceita e registra interação que o desenho não tem; o fechado recusa e não avisa sistemas de fora.
- **Depende de:** F6 desta parte; F3 e F4 da parte 1 (#181, #182) para sinais e mensagens; D24.
- **Estimativa:** 8. Conta: atributo (1), entrada e registro no run (3), supressão de webhooks por contrato (2), telas e e2e (2); observabilidade (1). São 9 na conta e 8 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `DocumentReader.java`, `DocumentWriter.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, process-document, run-core, run-worker, run, run-persistence, contracts, task-core, task-consumer, task-persistence, integration-core, integration, integration-consumer, infra/terraform, backoffice-bff, backoffice, backoffice-e2e.
- **Arquivos:** PG/ProcessAttributes.java (novo na F6), PD/DocumentReader.java, PD/DocumentWriter.java, RC/application/service/DeliverExternalSignal.java, RC/application/service/RecordInteraction.java (novo), RA/in/rest/RunInteractionsResource.java (novo), apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java, RW/adapters/in/engine/EffectViews.java, apps/backend/run/openapi/openapi.yaml, CT/schemas/task.dispatched.v1.json, CT/schemas/task.decided.v1.json, CT/schemas/run.closed.v1.json, TK/domain/model/HumanTask.java, IC/application/service/FanOutEvent.java, IC/domain/model/WebhookDelivery.java, apps/backend/integration/openapi/openapi.yaml, RC/domain/model/ProcessRun.java, RC/domain/model/PublishedVersion.java, RC/domain/model/RunFact.java, packages/run-persistence, apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go, FE/viewer/run-step-panel.tsx, apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/webhook-deliveries-dialog.tsx, apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/webhook-delivery-view.ts, apps/frontend/backoffice-e2e/src/support/run-service/, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/inbound-integrations.spec.ts.
- **Observabilidade:** a interação aceita, a recusada e o webhook que não saiu ficam visíveis.
  - **Já vem da base:** a idade, as chaves e o span da mensagem do sinal externo; a linha da recusa, com o motivo (`RW/adapters/in/queue/ExternalSignalRequestedRoute.java:57` `LOG.warnf("Sinal externo recusado sem repetir: motivo=%s execução=%s"`); a `request_completed` da rota de interações.
  - **Fato:** `run.interaction-recorded.v1`, com o nome da interação e quem a registrou, e o texto dele na linha do tempo. É o mesmo fato para o sinal de fora e para a pessoa na tela.
  - **Log:** `INFO` "Interação não modelada registrada" para o sinal de fora; o motivo `process_closed` na linha da recusa, para o fechado não se confundir com a etapa que não espera (`RC/domain/model/ExternalSignalVerdict.java:29` `ACTIVATION_NOT_WAITING("activation_not_waiting"),`); `suppressed=%d` na linha do fan-out.
  - **Tela:** a entrega suprimida com estado próprio na lista de entregas, e o texto de `process_closed`.
  - **Medida:** nenhuma (D41). **Trace:** nenhum novo; os três contratos já têm o `traceparent`.
  - **Painel:** quadros "Interações não modeladas" e "Webhooks suprimidos".
  - **Arquivos a mais:** RC/domain/model/ExternalSignalVerdict.java, RW/adapters/in/queue/ExternalSignalRequestedRoute.java, RWT/adapters/in/queue/ExternalSignalRequestedRouteTest.java, IX/adapters/in/queue/InboxHandler.java, RP/EventBodies.java, SH/process/timeline-text.ts, SH/api/run-errors.ts, OST/config/grafana-dashboard-runs.json (novo na F2), docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md.
  - **Prova:** teste da rota da fila com o processo aberto (a linha `INFO` com as chaves) e fechado (o motivo na linha); teste do `InboxHandler` com a contagem das suprimidas, ao lado do que já confere as chaves (`apps/backend/integration/consumer/src/test/java/dev/processplatform/integration/consumer/adapters/in/queue/InboxHandlerTest.java:93` `void keepsTheKeysOfTheEventInTheLogOnlyWhileItIsHandled() throws Exception {`); teste do corpo e do texto do fato. No fechamento: mandar o mesmo sinal a um processo aberto e a um fechado e ver as duas linhas, o fato e a entrega suprimida na tela.
- **Requisitos (5) e prova de cada um:**

| Requisito | Prova                                                                               |
| --------- | ----------------------------------------------------------------------------------- |
| 04:04-136 | teste de ida e volta de isClosed (padrão falso) e e2e                               |
| 04:04-137 | caso e teste: fechado recusa a interação e suprime os webhooks                      |
| 04:04-138 | caso: aberto aceita a interação                                                     |
| 04:04-184 | caso: sinal que o desenho não tem é registrado na linha do tempo do processo aberto |
| 04:04-192 | caso: filha aberta de mãe fechada aceita                                            |

### F10. Atividade não modelada (tarefa avulsa)

- **Objetivo:** Na execução de um processo aberto, a pessoa cria uma tarefa que não está no desenho, durante uma etapa ativa, sem mudar o processo.
- **Depende de:** F9 desta parte; F1 da parte 1 (#179); D22.
- **Estimativa:** 8. Conta: interpretador e worker (3), API do run e task (2), telas (2), e2e e casos (1); observabilidade (2). São 10 na conta e 8 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `Interpreter.java`, `RunEvent.java`, `RunEffect.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, run-core, run-worker, run, run-persistence, contracts, task-core, task-consumer, task-persistence, infra/terraform, backoffice-bff, backoffice, backoffice-e2e.
- **Arquivos:** PG/RunEvent.java, PG/RunEffect.java, PG/Interpreter.java, PG/RunState.java, RC/application/service/RequestAdHocActivity.java (novo), RA/in/rest/RunAdHocActivitiesResource.java (novo), RW/adapters/in/queue/AdHocActivityRequestedRoute.java (novo), RW/adapters/in/engine/InterpreterWorkflow.java, apps/backend/run/openapi/openapi.yaml, TK/domain/model/HumanTask.java, apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java, packages/task-persistence, CT/schemas/task.dispatched.v1.json, CT/schemas/run.ad-hoc-activity-requested.v1.json (novo), TF, apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go, apps/frontend/backoffice-e2e/src/support/run-service/, FE/viewer/run-step-panel.tsx, FE/tarefas/task-table.tsx, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-ad-hoc-activity.spec.ts (novo).
- **Observabilidade:** o pedido, a recusa, a abertura e o fim da avulsa contam a história dela.
  - **Já vem da base:** a publicação, o consumo e o span com nome das duas mensagens, porque têm esquema; o update no trace; a mensagem `task.dispatched.v1` como a de qualquer tarefa.
  - **Fatos:** `run.ad-hoc-activity-requested.v1`, `run.ad-hoc-activity-cancel-requested.v1` e `run.ad-hoc-activity-rejected.v1`, com corpo e texto na linha do tempo. A recusa é fato, e não linha de log, porque a pessoa espera a resposta na tela, como na recusa do sinal (`RW/adapters/in/engine/RunActivityCalls.java:114` `void rejectSignal(SignalInput signal, String reason) {`).
  - **Log:** `INFO` "Fluxo terminado com atividade avulsa aberta; a execução espera", com quantas são. É o que explica a execução que não conclui (risco 6).
  - **Medida:** a `HumanWaitTime` ganha a propriedade `adHoc` (`TP/DynamoTasks.java:171` `Map.of("stepKind", task.form().kind().name())));`).
  - **Trace:** nenhum span escrito; a história gravada da avulsa entra nas duas listas de replay.
  - **Contratos:** os dois tipos novos com `traceparent`, exemplos válidos e inválidos e uma linha cada em `message_destinations`. Tipo sem destino é publicado e não chega a ninguém, sem erro (`GUIA/observabilidade-de-recurso-novo.md:467` `Tipo sem destino é publicado e não chega a ninguém, sem erro.`).
  - **Painel:** quadro "Espera das avulsas".
  - **Arquivos a mais:** RC/domain/model/RunFact.java, RP/EventBodies.java, TP/DynamoTasks.java, packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTasksMetricTest.java, CT/schemas/run.ad-hoc-activity-cancel-requested.v1.json (novo), CT/examples dos dois tipos (novo), SH/process/timeline-text.ts, SH/api/run-errors.ts, apps/backend/run/worker/src/test/resources/histories/ad-hoc-activity.json (novo), RWT/adapters/in/engine/RecordedHistoriesReplayTest.java, RWT/adapters/in/engine/WorkflowTracingReplayTest.java, OST/config/grafana-dashboard-runs.json (novo na F2).
  - **Prova:** teste do workflow com a linha da espera; teste da medida com `adHoc`, no molde de `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTasksMetricTest.java:43` `void measuresTheHumanWaitFromTheOpeningToTheDecision() throws Exception {`; teste do corpo e do texto dos três fatos; o replay com os traces. No fechamento: criar, concluir e cancelar uma avulsa pela tela, terminar o fluxo com outra aberta e ver a linha, os fatos e a mensagem com nome no trace.
- **Requisitos (1) e prova de cada um:**

| Requisito | Prova                                                                                                                     |
| --------- | ------------------------------------------------------------------------------------------------------------------------- |
| 04:04-182 | caso: a avulsa não muda o caminho e a instância só conclui depois dela; e2e pela tela da execução e pela caixa de tarefas |

### F11. Auditing, Monitoring e atributos de FlowElement

- **Objetivo:** O processo, os nós e as ligações declaram auditing e monitoring, e a execução os aplica.
- **Depende de:** F6 desta parte; D02, D07 e D08; parte 19 para categoryValueRef e documentation dos elementos; parte 20 para a forma XML.
- **Estimativa:** 13. Conta: catálogo, documento e ligação (3), efeito na execução (4), painel (4), contratos, e2e e casos (2); observabilidade (1). São 14 na conta e 13 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `NodeField.java`, `NodeType.java`, `NodeTypes.java`, `DocumentReader.java`, `DocumentWriter.java`, `openapi.yaml` do run, `node-types.json` e a cópia do e2e, `properties/`.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run-worker, run, run-persistence, outbox, infra/terraform, task-core, task, backoffice, backoffice-e2e.
- **Arquivos:** PG/Auditing.java (novo), PG/Monitoring.java (novo), PG/NodeField.java, PG/NodeType.java, PG/NodeTypes.java, PG/Edge.java, PG/ProcessAttributes.java (novo na F6), PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/CanonicalGraph.java, RC/application/service/ProjectRunEffects.java, apps/backend/run/openapi/openapi.yaml, CT/schemas/task.dispatched.v1.json, apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java, TK/domain/model/HumanTask.java, apps/backend/process/src/test/resources/node-types.json, apps/frontend/backoffice-e2e/src/support/process-service/node-types.json, FE/properties/block-fields.tsx, FE/properties/edge-properties.tsx, FE/process-properties-dialog.tsx (novo na F6), FE/viewer/run-step-panel.tsx, apps/frontend/backoffice-e2e/src/process-audit.spec.ts (novo).
- **Observabilidade:** o `monitoring` do desenho chega à medida, e o `auditing` fica na linha do tempo e fora do log.
  - **Já vem da base:** os fatos de abertura e de fim de cada etapa; o status da decisão recusada.
  - **Fato:** os valores de `recordData` e a justificativa no corpo; a duração e o esperado no fato de fim.
  - **Medida:** `MonitoredElementDuration` (D36), escrita na gravação da projeção. O instante de abertura entra na ativação, que não o tem (`RC/domain/model/Activation.java:30` `public record Activation(ActivationId id, String step, String stepName,`), e serve também à marca da tela.
  - **Log:** nenhuma linha nova. O valor gravado por `recordData` não entra em log nenhum (risco 10): ele só existe no fato, que pede `executions:read`.
  - **Tela:** o texto de `reason_required`; a marca de "acima do esperado" enquanto a etapa está aberta, porque a medida só sai no fim.
  - **Trace:** nenhum novo.
  - **Painel:** quadro "Elementos acima do esperado".
  - **Arquivos a mais:** OB/MetricLines.java, RP/DynamoRuns.java, RP/EventBodies.java, RC/domain/model/Activation.java, packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoRunsMetricTest.java, SH/api/task-errors.ts, SH/process/timeline-text.ts, OST/config/grafana-dashboard-runs.json (novo na F2), docs/guides/desempenho-e-recursos.md, docs/guides/observabilidade-de-recurso-novo.md.
  - **Prova:** teste da medida no molde de `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoRunsMetricTest.java:36` `void countsTheRevisionsOfTheRunWhenItCloses() throws Exception {`, com três casos: dentro do esperado, acima dele e elemento sem `monitoring`, que não escreve nada; teste de que o corpo do fato leva o valor e a linha de medida não. No fechamento: uma etapa com esperado de um minuto, concluída depois disso, e a linha com `exceeded` no quadro.
- **Requisitos (14) e prova de cada um:**

| Requisito | Prova                                                                                        |
| --------- | -------------------------------------------------------------------------------------------- |
| 03:03-001 | teste de documento: evento com auditing e monitoring (categoryValueRef fecha com a parte 19) |
| 03:03-019 | teste em nós e ligações (documentation e categoryValueRef fecham com a parte 19)             |
| 03:03-022 | e2e: auditing no processo (e no elemento, D02)                                               |
| 03:03-023 | e2e: monitoring no processo (e no elemento, D02)                                             |
| 03:03-125 | teste de ida e volta de auditing e monitoring (XML fecha com a parte 20)                     |
| 10:10-028 | teste em eventos (categoryValueRef com a 19 e properties com a 14)                           |
| 04:04-133 | e2e: justificativa exigida e valores na linha do tempo                                       |
| 04:04-134 | e2e: etapa acima do tempo esperado aparece marcada                                           |
| 04:04-201 | teste do elemento Auditing no documento e na execução                                        |
| 04:04-202 | teste em nó, ligação e processo                                                              |
| 04:04-203 | teste dos atributos definidos (D07) e de extensão                                            |
| 04:04-204 | teste do elemento Monitoring no documento e na execução                                      |
| 04:04-205 | teste em nó, ligação e processo                                                              |
| 04:04-206 | teste dos atributos definidos (D08) e de extensão                                            |

### F12. Atividade sem Sequence Flow de entrada

- **Objetivo:** A atividade sem entrada começa com a instância do processo ou do subprocesso, mesmo quando há Início.
- **Depende de:** F1 da parte 3 (Início implícito, jarvis); F1 da parte 1 (#179); exceções fecham com as partes 11 e 13.
- **Estimativa:** 3. Conta: validação (1), compilador e interpretador (1), painel, e2e e casos (1).
- **Toca arquivos da jarvis:** Sim: `RunCompiler.java` e `Interpreter.java`.
- **Projetos:** process-graph, process-core, backoffice-e2e.
- **Arquivos:** PC/domain/model/NodeRules.java, PG/RunCompiler.java, PG/Interpreter.java, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-editor-operations.spec.ts.
- **Observabilidade:** sem sinal novo.
  - **O que já se registra:** a atividade sem entrada abre pelo mesmo efeito das outras, e cada ficha vira o fato de abertura dela na linha do tempo, na mesma projeção do início (`RW/adapters/in/engine/InterpreterWorkflow.java:1470` `List.of(dispatch(open.get(opened.token())));`). A tarefa, a mensagem, a medida e o span são os de qualquer etapa.
  - **Por que nada mais:** não há decisão nova na execução: o plano já diz quais atividades começam junto. A execução que não consegue começar fecha com o motivo no fato; a linha de log que falta nesse caminho é da base (D35).
  - **Prova:** o caso da suíte confere as duas aberturas; as duas listas de replay passam sem história nova. No fechamento: iniciar um processo com uma atividade sem entrada e ver as duas etapas abertas na linha do tempo e duas mensagens `task.dispatched.v1` no trace.
- **Requisitos (2) e prova de cada um:**

| Requisito | Prova                                                                          |
| --------- | ------------------------------------------------------------------------------ |
| 07:07-030 | caso: a atividade sem entrada começa com a instância, com Início presente; e2e |
| 07:07-201 | caso no subprocesso                                                            |

### F13. Estado da instância e instâncias de escopo

- **Objetivo:** A execução mostra o state da instância e as instâncias de escopo dela, com o ciclo de vida de cada uma.
- **Depende de:** F2 desta parte; partes 1, 2, 5, 10, 11 e 13 para os estados; partes 14, 16, 17 e 18 para o conteúdo do escopo.
- **Estimativa:** 13. Conta: entidade de escopo no interpretador e no worker (5), projeção e API no run (3), tela (3), casos e e2e (2); observabilidade (1). São 14 na conta e 13 no degrau mais próximo (D43).
- **Toca arquivos da jarvis:** Sim: `Interpreter.java`, `RunEffect.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, run-core, run-worker, run-persistence, run, backoffice-bff, backoffice, backoffice-e2e.
- **Arquivos:** PG/ScopeInstance.java (novo), PG/RunState.java, PG/RunEffect.java, PG/Interpreter.java, RW/adapters/in/engine/InterpreterWorkflow.java, RC/application/service/ViewRun.java, RA/in/rest/RunScopesResource.java (novo), packages/run-persistence, apps/backend/run/openapi/openapi.yaml, FE/viewer/process-run-viewer.tsx, FE/viewer/run-step-panel.tsx, apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go, apps/frontend/backoffice-e2e/src/support/run-service/, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-run-scopes.spec.ts (novo).
- **Observabilidade:** o estado e os escopos aparecem na tela e, no subprocesso embutido, também na linha do tempo (D42).
  - **Já vem da base:** os fatos de início e de fim da execução e de cada atividade; o span da projeção; a `request_completed` da rota de escopos.
  - **Fatos:** `run.scope-opened.v1` e `run.scope-closed.v1`, com o subprocesso, a passagem e o estado final, corpo e texto. Cada elo é escrito: `EffectView`, a tradução, `InterpreterEffect`, `ProcessRun`, `RunFact` e `EventBodies` (`RW/adapters/in/engine/EffectTranslation.java:135` `case EffectView.ChildStarted(` é o exemplo).
  - **Log:** nenhuma linha nova. O estado do BPMN tem maiúscula e sairia cortado se fosse escrito como `state=`.
  - **Medida:** nenhuma nova. A `RunTransitions` pode subir na execução com subprocesso, porque o fato do escopo pode pedir mais uma gravação, e a tabela de medidas passa a dizer isso.
  - **Trace:** a história gravada dos escopos entra nas duas listas de replay. A F13 acrescenta uma projeção ao passo em que o escopo é o único efeito, e a segunda lista prova que o span dela não se repete.
  - **Arquivos a mais:** RW/adapters/in/engine/EffectView.java, RW/adapters/in/engine/EffectTranslation.java, RC/domain/model/InterpreterEffect.java, RC/domain/model/ProcessRun.java, RC/domain/model/RunFact.java, RP/EventBodies.java, SH/process/timeline-text.ts, apps/backend/run/worker/src/test/resources/histories/bpmn-scopes.json (novo), RWT/adapters/in/engine/RecordedHistoriesReplayTest.java, RWT/adapters/in/engine/WorkflowTracingReplayTest.java, docs/guides/desempenho-e-recursos.md.
  - **Prova:** teste do corpo e do texto dos dois fatos; o replay com os traces (`RWT/adapters/in/engine/WorkflowTracingReplayTest.java:65` `private static final List<String> HISTORIES = List.of("person-steps",`). No fechamento: rodar um processo com subprocesso e conferir a lista de escopos, os dois fatos na linha do tempo e a tela aberta se atualizando sozinha.
- **Requisitos (8) e prova de cada um:**

| Requisito | Prova                                                                                          |
| --------- | ---------------------------------------------------------------------------------------------- |
| 04:04-148 | teste do mapeamento de estados e e2e do campo Estado na execução                               |
| 04:04-180 | casos que já existem e uma instância de escopo por passagem                                    |
| 04:04-181 | caso que já existe                                                                             |
| 11:11-130 | casos e e2e: o escopo lista dados, eventos e conversas disponíveis conforme cada parte entrega |
| 11:11-132 | caso: várias instâncias de escopo aninhadas, com várias fichas                                 |
| 11:11-133 | um caso por estado do ciclo de vida, conforme a parte que o cria                               |
| 11:11-134 | teste por elemento com característica de escopo                                                |
| 11:11-138 | caso: dado implícito (saída de etapa) e explícito (parte 14) no escopo                         |

## 6. Riscos

1. **Conflito entre sessões**: F2 a F13 mexem em arquivos do primeiro pacote da jarvis. Começar antes do merge da F1 dela gera conflito em `Graph.java`, `DocumentReader.java`, `DocumentWriter.java`, `document.ts` e `properties/`.
2. **Hash**: se a forma canônica das raias de hoje mudar, publicar um rascunho antigo falha com 500 (`requireSameGraph`). A F3 precisa do teste de hash antes de qualquer mudança.
3. **Perda silenciosa**: painel antigo que salvar um rascunho com `laneSets` o perde. Painel e serviços sobem juntos, e a fatia leva as duas pontas.
4. **Determinismo**: F13 muda os comandos do workflow; sem marcador e histórico, quebra execução em andamento.
5. **Integrações**: com `isClosed`, quem assina `run.closed` deixa de receber. A entrega "suprimida" precisa aparecer na tela, e não sumir.
6. **Avulsa esquecida** segura a instância (D23); o cancelamento precisa existir na mesma fatia.
7. **Alcance novo para token de máquina** na leitura dos públicos (D20): conferir o isolamento por workspace (ADR 0033).
8. **Casamento por nome** na conferência de supports pode acusar diferença que é só de texto.
9. **Tamanho**: a F3 é a maior em arquivos do painel; se passar de 100 commits, divide-se em modelo e tela.
10. **Dado pessoal**: `recordData` (D07 B) guarda valores de formulário na linha do tempo; pede retenção e nada em log.

## 7. O que não foi conferido

- Nenhum teste, build, simulação, execução no Floci ou tela no navegador rodou neste passo.
- As worktrees da outra sessão não foram lidas: as linhas citadas são da `main`, e o primeiro pacote da jarvis pode mudar documento, grafo e contratos antes de a F3 começar.
- Do desenho da parte 9 ([09-recursos-e-interacao-humana.md](./09-recursos-e-interacao-humana.md)), feito em paralelo, li as decisões D05, D15, D22, D23, D26, D27 e D29, a tabela de telas e as fatias 9.3, 9.5 e 9.7; o resto não. A F5 e a F6 supõem que o `Resource` fica em `declarations.resources` e os atributos do Process no membro `process`, como ele propõe, e o mantenedor ainda não respondeu a D05 de lá.
- Os rascunhos das partes 2 a 5 foram consultados por busca dos termos desta parte e pelas decisões citadas, e não lidos inteiros; a parte 1 foi lida inteira, exceto o anexo.
- As partes 6 a 14 e 16 a 20 não têm desenho: o que cada requisito "fecha com" elas vem das listas de requisitos.
- A especificação 2.0.2 (formal/2013-12-09) não foi obtida; tudo aqui é da 2.0 (formal/2011-01-03).
- As figuras 10.126 a 10.129 e 13.2 são imagens no documento; os estados do ciclo de vida vêm do texto de 13.2.2 (L19961 a L20014), e não da figura.
- Do BFF, li a lista de rotas do `run`; não li o teste de contrato dele por inteiro nem o repasse dos corpos com campos novos.
- Não conferi se o `integration` já tem cliente e permissão de SSM para chamar o `process`: o `serverless.yml` dele não tem o parâmetro `processUrl`.
- Não medi o efeito das raias em matriz no desempenho do canvas.
- Os nomes de arquivo marcados com "(novo)" são propostos.
- Da observabilidade: nenhum sinal foi visto rodando, porque a pilha local está desligada. As consultas da 4.11 não foram executadas, nem as que tiram campo de uma linha de medida.
- O `CapturedLog` numa linha do workflow: nenhum teste de hoje o usa com o logger do SDK do Temporal.
- O `traceparent` no item que uma atividade do workflow grava, que é o caso dos fatos da F10 e da F13: não há teste dele (`GUIA/observabilidade-de-recurso-novo.md`, seção "O que não foi conferido").
- Os nomes de fato, de `code`, de medida e de linha da 4.11 são propostos.

## Anexo: os 93 requisitos, com estado, citação e fatia

Citação: arquivo, linha e trecho da `main` (`8adf06af9`), da conferência da parte. Nos ausentes, é o ponto do código mais próximo do requisito; a ausência vem da busca e da leitura, e não da citação.

| Requisito | Estado   | Elemento                                                                     | Citação                                                                                                            | O que falta                                                                                                                                                                                                                                                                                                                       | Fatia | Fecha com                                                                |
| --------- | -------- | ---------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----- | ------------------------------------------------------------------------ |
| 01:01-051 | ausente  | laneSet [sub-classe Descriptive]                                             | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | O conjunto de raias não tem identificador próprio: o grafo guarda a lista de raias direto.                                                                                                                                                                                                                                        | F3    | -                                                                        |
| 01:01-053 | ausente  | laneSet [sub-classe Descriptive]                                             | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Lane guarda só id e nome; não há raias aninhadas.                                                                                                                                                                                                                                                                                 | F3    | -                                                                        |
| 03:03-022 | ausente  | FlowElement.auditing                                                         | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Criar o gancho Auditing no processo (tela, gravação na versão e efeito na execução) e recusá-lo fora dele.                                                                                                                                                                                                                        | F11   | -                                                                        |
| 03:03-023 | ausente  | FlowElement.monitoring                                                       | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Criar o gancho Monitoring no processo (tela, gravação na versão e efeito na execução) e recusá-lo fora dele.                                                                                                                                                                                                                      | F11   | -                                                                        |
| 03:03-114 | ausente  | SequenceFlow.isImmediate ausente em Process não executável e em Choreography | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                | Criar o processo não executável (e público) e a coreografia, com a ausência de isImmediate valendo false.                                                                                                                                                                                                                         | F6    | parte 6 (isImmediate) e 18 (Choreography)                                |
| 04:04-125 | ausente  | Process.processType                                                          | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Atributo processType (None, Private, Public; padrão None) no processo, editável na tela, validado e exposto no contrato.                                                                                                                                                                                                          | F6    | -                                                                        |
| 04:04-126 | ausente  | Process.processType=Public                                                   | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Processo público: tipo declarado, visível a consumidores externos, com só os elementos relevantes, usável em Collaboration.                                                                                                                                                                                                       | F7    | parte 16 (Collaboration)                                                 |
| 04:04-128 | ausente  | Process.isExecutable                                                         | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Atributo isExecutable opcional no processo, editável na tela, validado e respeitado pela publicação e pela partida.                                                                                                                                                                                                               | F6    | -                                                                        |
| 04:04-130 | ausente  | Process.isExecutable=false (privado não executável)                          | `PC/domain/model/ProcessDefinition.java:134` `public Published publish(DraftRevision draft, Graph graph,`          | Processo não executável: marcação própria, publicável como documentação sem as exigências de execução (por exemplo, sem expressões formais) e sem partida.                                                                                                                                                                        | F6    | -                                                                        |
| 04:04-131 | ausente  | Process público: isExecutable ausente                                        | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Em processo público, tratar a ausência de isExecutable como false (não iniciar instância).                                                                                                                                                                                                                                        | F7    | -                                                                        |
| 04:04-132 | ausente  | Process público não pode ser executável                                      | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Validação que recusa isExecutable=true em processo público.                                                                                                                                                                                                                                                                       | F7    | -                                                                        |
| 04:04-133 | ausente  | Process.auditing                                                             | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Gancho auditing [0..1] no processo, com propriedades de auditoria declaradas na tela e aplicadas na execução; hoje há só a linha do tempo automática da execução, sem configuração no modelo.                                                                                                                                     | F11   | -                                                                        |
| 04:04-134 | ausente  | Process.monitoring                                                           | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Gancho monitoring [0..1] no processo, com propriedades de monitoramento declaradas na tela e coletadas na execução.                                                                                                                                                                                                               | F11   | -                                                                        |
| 04:04-136 | ausente  | Process.isClosed                                                             | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Atributo isClosed (padrão false) no processo, editável na tela e aplicado pelo motor e pelas integrações.                                                                                                                                                                                                                         | F9    | -                                                                        |
| 04:04-137 | ausente  | Process.isClosed=true                                                        | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Com isClosed=true, impedir qualquer envio ou recebimento de mensagem e evento não modelado, inclusive os webhooks de saída do serviço de integrações disparados pelo que acontece na execução.                                                                                                                                    | F9    | parte 1 F3 e F4                                                          |
| 04:04-139 | ausente  | Process.supports                                                             | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Atributo supports [0.._] no processo, escolhido na tela entre os processos do workspace, gravado e exposto no contrato.                                                                                                                                                                                                           | F8    | -                                                                        |
| 04:04-147 | ausente  | Process (instância): atributos referenciáveis por Expressions                | `PP/ExpressionEngine.java:25` `String STEPS_ROOT = "etapas";`                                                      | Atributos da instância do processo (como state) legíveis por Expressions durante a execução.                                                                                                                                                                                                                                      | F2    | -                                                                        |
| 04:04-152 | ausente  | Process privado não executável                                               | `PC/domain/model/ProcessDefinition.java:134` `public Published publish(DraftRevision draft, Graph graph,`          | Processo não executável: marcação própria, publicável como documentação sem as exigências de execução (por exemplo, sem expressões formais) e sem partida.                                                                                                                                                                        | F6    | -                                                                        |
| 04:04-154 | ausente  | Process público                                                              | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Processo público (só as atividades de comunicação e a ordem delas), modelado em separado ou dentro de uma Collaboration.                                                                                                                                                                                                          | F7    | parte 16 (Collaboration)                                                 |
| 04:04-161 | ausente  | Lanes aninhadas (nested)                                                     | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Raias aninhadas (childLaneSet), na tela, no documento, na validação e na leitura do papel de cada nó.                                                                                                                                                                                                                             | F3    | -                                                                        |
| 04:04-162 | ausente  | Lanes em matriz                                                              | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | Raias em matriz (duas partições do mesmo processo, linhas e colunas).                                                                                                                                                                                                                                                             | F4    | -                                                                        |
| 04:04-165 | ausente  | Process com vários LaneSets                                                  | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | Vários LaneSets por processo, cada um particionando os Flow Nodes de um modo, com a troca de partição na tela.                                                                                                                                                                                                                    | F3    | -                                                                        |
| 04:04-166 | ausente  | LaneSet: herança de BaseElement                                              | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | LaneSet como elemento com id, documentation, extensionDefinitions e extensionValues (BaseElement) e os atributos da Tabela 10.134.                                                                                                                                                                                                | F3    | -                                                                        |
| 04:04-167 | ausente  | LaneSet.name                                                                 | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | LaneSet.name [0..1], gravado e editável (sem aparecer no diagrama).                                                                                                                                                                                                                                                               | F3    | -                                                                        |
| 04:04-171 | ausente  | LaneSet.parentLane                                                           | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | LaneSet.parentLane [0..1] para o LaneSet de sub-raias.                                                                                                                                                                                                                                                                            | F3    | -                                                                        |
| 04:04-173 | ausente  | Lanes de um LaneSet: partition element do mesmo tipo                         | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Validação que exige partition element do mesmo tipo em todas as raias de um LaneSet.                                                                                                                                                                                                                                              | F5    | parte 9 (Resource)                                                       |
| 04:04-176 | ausente  | Lane.partitionElement                                                        | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Lane.partitionElement [0..1] (valor e tipo da partição), escolhido na tela e usado para determinar os nós da raia.                                                                                                                                                                                                                | F5    | parte 9 (Resource)                                                       |
| 04:04-177 | ausente  | Lane.partitionElementRef                                                     | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Lane.partitionElementRef [0..1] apontando para um elemento (por exemplo, um Resource), usado para determinar os nós da raia.                                                                                                                                                                                                      | F5    | parte 9 (Resource)                                                       |
| 04:04-178 | ausente  | Lane.childLaneSet                                                            | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Lane.childLaneSet [0..1] com as sub-raias.                                                                                                                                                                                                                                                                                        | F3    | -                                                                        |
| 04:04-182 | ausente  | Atividades não modeladas (unmodeled Activities)                              | `PG/RunCompiler.java:62` `for (Node node : level.graph().nodes()) {`                                               | Permitir Activities e Events além dos modelados numa instância, sem alterar o processo (por exemplo, tarefa avulsa na execução), quando isClosed e isImmediate deixarem.                                                                                                                                                          | F10   | -                                                                        |
| 04:04-192 | ausente  | Alcance das restrições isClosed e isImmediate                                | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Aplicar as restrições de isClosed e isImmediate só às instâncias do processo que as declara (inclusive entre processo chamador e chamado).                                                                                                                                                                                        | F9    | -                                                                        |
| 04:04-193 | ausente  | Instâncias de outros Processes válidas para o original                       | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Reconhecer instâncias de outro processo (com atividades a mais) como válidas para o original, o que depende de atividades não modeladas e de supports.                                                                                                                                                                            | F8    | -                                                                        |
| 04:04-194 | ausente  | Association supports: intenção do modelador                                  | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Associação supports para o modelador declarar a intenção de que as instâncias de um processo sejam válidas para outro.                                                                                                                                                                                                            | F8    | -                                                                        |
| 04:04-195 | ausente  | Process privado que suporta um público                                       | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Processo privado que suporta um público, com as atividades internas fora do público.                                                                                                                                                                                                                                              | F8    | parte 16 (partes externas)                                               |
| 04:04-196 | ausente  | Process que suporta outro não precisa ser igual                              | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Aceitar que o processo que suporta outro não seja igual a ele, exigindo só que as instâncias pareçam instâncias do outro.                                                                                                                                                                                                         | F8    | -                                                                        |
| 04:04-197 | ausente  | Suporte público/privado: exemplo com Tasks e Events                          | `PG/NodeKind.java:15` `SEND_MESSAGE("send-message", "Enviar mensagem"),`                                           | Suporte público/privado em que Send e Receive Task do público são cumpridas por eventos no privado, com as mensagens na ordem exigida; não há Receive Task, processo público nem supports.                                                                                                                                        | F8    | parte 1 F4 (Receive Task) e parte 4                                      |
| 04:04-198 | ausente  | Process público como privado subespecificado                                 | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Processo público tratado como privado subespecificado: o que ele não define é determinado pelo privado que o suporta.                                                                                                                                                                                                             | F8    | -                                                                        |
| 04:04-199 | ausente  | Process público: Exclusive Gateway sem conditionExpressions                  | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | No processo público, permitir Exclusive Gateway sem conditionExpression, com o destino determinado pelo privado; a escolha por pessoa de hoje é de processo executável.                                                                                                                                                           | F7    | parte 7 (gateways), se ela mudar a condição                              |
| 04:04-200 | ausente  | Process público: Timer Event sem EventDefinition                             | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | No processo público, permitir Timer Event sem EventDefinition, com o momento do disparo determinado pelo privado.                                                                                                                                                                                                                 | F7    | parte 4 (TimerEventDefinition)                                           |
| 04:04-201 | ausente  | Auditing                                                                     | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Elemento Auditing com atributos declarados pelo mecanismo de extensão, na tela, no documento e na execução.                                                                                                                                                                                                                       | F11   | -                                                                        |
| 04:04-202 | ausente  | Auditing: usado por FlowElements e Process                                   | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Auditing disponível em todos os FlowElements (nós e ligações) e no processo.                                                                                                                                                                                                                                                      | F11   | -                                                                        |
| 04:04-203 | ausente  | Auditing: atributos fora do escopo da especificação                          | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Definir o conjunto de atributos de auditoria da plataforma e a semântica deles; hoje há só a linha do tempo automática, sem atributo no modelo.                                                                                                                                                                                   | F11   | -                                                                        |
| 04:04-204 | ausente  | Monitoring                                                                   | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Elemento Monitoring com atributos declarados pelo mecanismo de extensão, na tela, no documento e na execução.                                                                                                                                                                                                                     | F11   | -                                                                        |
| 04:04-205 | ausente  | Monitoring: usado por FlowElements e Process                                 | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Monitoring disponível em todos os FlowElements (nós e ligações) e no processo.                                                                                                                                                                                                                                                    | F11   | -                                                                        |
| 04:04-206 | ausente  | Monitoring: atributos fora do escopo da especificação                        | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Definir o conjunto de atributos de monitoramento da plataforma e a semântica deles.                                                                                                                                                                                                                                               | F11   | -                                                                        |
| 07:07-030 | ausente  | Activity sem SequenceFlow de entrada                                         | `PC/domain/model/NodeRules.java:73` `if (node.type().input() != InputLimit.NONE && incoming.isEmpty()) {`          | Atividade sem entrada é erro de publicação; não há instanciação automática na criação da instância.                                                                                                                                                                                                                               | F12   | parte 3 F1; 11 e 13 (exceções)                                           |
| 07:07-201 | ausente  | Activity sem SequenceFlow de entrada (13.2.1)                                | `PC/domain/model/NodeRules.java:73` `if (node.type().input() != InputLimit.NONE && incoming.isEmpty()) {`          | Atividade sem entrada é erro de publicação, no processo e no subprocesso.                                                                                                                                                                                                                                                         | F12   | parte 3 F1; 11 e 13 (exceções)                                           |
| 01:01-050 | parcial  | laneSet [sub-classe Descriptive]                                             | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | As raias são uma lista no documento, só no processo principal; não há o elemento laneSet com id e nome, nem vários conjuntos, nem raias dentro de subprocesso.                                                                                                                                                                    | F3    | -                                                                        |
| 01:01-553 | parcial  | Swimlanes (Pool e Lane)                                                      | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Há raia; não há pool.                                                                                                                                                                                                                                                                                                             | F4    | parte 16 (Pool)                                                          |
| 01:01-569 | parcial  | Lane                                                                         | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | As raias existem só na vertical; não há orientação horizontal nem pool.                                                                                                                                                                                                                                                           | F4    | parte 16 (Pool)                                                          |
| 01:01-685 | parcial  | Lanes (tabela estendida)                                                     | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | As raias existem só na vertical e fora de um pool, que não existe.                                                                                                                                                                                                                                                                | F4    | parte 16 (Pool)                                                          |
| 03:03-001 | parcial  | Event                                                                        | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Os eventos do desenho (start, wait-event, timer, exception, end) são nós com título. Faltam os demais atributos herdados de FlowElement: auditing, monitoring e categoryValueRef.                                                                                                                                                 | F11   | parte 19 (categoryValueRef)                                              |
| 03:03-019 | parcial  | FlowElement (herança)                                                        | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Nós têm id e, em parte dos tipos, descrição; ligações têm id e rótulo. Faltam documentation e extensões de BaseElement e auditing, monitoring e categoryValueRef.                                                                                                                                                                 | F11   | parte 19 (categoryValueRef e documentation)                              |
| 03:03-026 | parcial  | FlowElementsContainer (herança)                                              | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | O contêiner não herda BaseElement: a identidade fica na definição do processo ou no nó do subprocesso, sem documentation nem extensões no próprio contêiner.                                                                                                                                                                      | F6    | -                                                                        |
| 03:03-030 | parcial  | FlowElementsContainer.laneSets                                               | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | O contêiner tem uma única lista de raias, só no processo principal. Faltam vários LaneSets com nome e raias em subprocessos.                                                                                                                                                                                                      | F3    | -                                                                        |
| 03:03-125 | parcial  | FlowElement (XSD tFlowElement)                                               | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | Só o atributo name (título ou rótulo) existe. Faltam os elementos auditing, monitoring e categoryValueRef e a forma XML.                                                                                                                                                                                                          | F11   | partes 19 e 20 (XML)                                                     |
| 04:04-089 | parcial  | Lane (no capítulo de Collaboration)                                          | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | A raia existe como coluna vertical e só no processo principal; faltam a orientação horizontal, as raias em subprocesso e o Pool que as contém.                                                                                                                                                                                    | F4    | parte 16 (Pool)                                                          |
| 04:04-124 | parcial  | Process: herança de CallableElement e FlowElementContainer                   | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Há nome, elementos de fluxo (nós e ligações) e lista de raias; faltam supportedInterfaceRefs, ioSpecification e ioBinding (CallableElement), e laneSets, documentation e extensões (FlowElementsContainer e BaseElement).                                                                                                         | F6    | partes 1 (supportedInterfaceRefs), 12 e 14 (ioSpecification e ioBinding) |
| 04:04-127 | parcial  | Process.processType=Private                                                  | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Todo processo é interno ao workspace, mas não há processType para declará-lo Private nem para distingui-lo de Public e None.                                                                                                                                                                                                      | F6    | -                                                                        |
| 04:04-129 | parcial  | Process.isExecutable=true (privado executável)                               | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | O rascunho incompleto pode ser gravado e a versão publicada é executada pelo motor; faltam o atributo isExecutable e a semântica de execução completa (vários elementos e comportamentos não existem).                                                                                                                            | F6    | -                                                                        |
| 04:04-138 | parcial  | Process.isClosed=false (padrão)                                              | `IC/domain/model/WebhookEvent.java:13` `TASK_DECIDED("task.decided", 1),`                                          | Na prática há interações fora do desenho (webhooks de saída como task.decided e run.closed), mas não há o atributo isClosed para o modelador permitir ou proibir, e um sinal de entrada só é aceito numa espera modelada.                                                                                                         | F9    | parte 1 F3 e F4                                                          |
| 04:04-148 | parcial  | Process (instância).state                                                    | `RC/domain/model/ProcessRun.java:82` `Lifecycle lifecycle,`                                                        | A execução tem ciclo próprio (active, paused, cancelling, closed, com causa no encerramento); falta o atributo state com os estados do ciclo de vida de Activity (Ready, Active, Withdrawn, Completing, Completed, Failing, Failed, Terminating, Terminated, Compensating, Compensated) e o padrão None, legível por Expressions. | F13   | partes 1, 2, 5, 7 e 13 (estados)                                         |
| 04:04-149 | parcial  | Três tipos básicos de Process                                                | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | Só existe o processo privado executável; faltam o privado não executável e o público.                                                                                                                                                                                                                                             | F6    | -                                                                        |
| 04:04-151 | parcial  | Process privado executável                                                   | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | O rascunho incompleto pode ser gravado e a versão publicada é executada pelo motor; faltam o atributo isExecutable e a semântica de execução completa (vários elementos e comportamentos não existem).                                                                                                                            | F6    | -                                                                        |
| 04:04-156 | parcial  | Lane                                                                         | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | A raia existe como coluna vertical e só no processo principal; faltam a orientação horizontal, as raias em subprocesso e o Pool que as contém.                                                                                                                                                                                    | F4    | parte 16 (Pool)                                                          |
| 04:04-158 | parcial  | Lane: forma                                                                  | `SCSS/_custom.scss:557` `border-right: 1px solid var(--cui-border-color);`                                         | A raia são duas linhas verticais contínuas de 8000 px, sem as linhas de cima e de baixo: desenhar o retângulo fechado de cantos retos.                                                                                                                                                                                            | F1    | -                                                                        |
| 04:04-159 | parcial  | Lane: rótulo                                                                 | `SCSS/_custom.scss:565` `border-bottom: 1px solid var(--cui-border-color);`                                        | O nome fica numa faixa com borda inferior e fundo próprio, que o separam do conteúdo da raia; a regra proíbe essa linha quando não há sub-raias.                                                                                                                                                                                  | F1    | -                                                                        |
| 04:04-163 | parcial  | Lane e LaneSet: contenção                                                    | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | As raias ficam numa lista direta do documento do processo, sem o LaneSet que as contém.                                                                                                                                                                                                                                           | F3    | -                                                                        |
| 04:04-164 | parcial  | LaneSet                                                                      | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | A lista de raias faz o papel de um único LaneSet implícito, sem identidade; criar o LaneSet como elemento.                                                                                                                                                                                                                        | F3    | -                                                                        |
| 04:04-169 | parcial  | LaneSet.process                                                              | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | As raias pertencem implicitamente ao processo principal; falta o LaneSet com a referência ao processo dono (e o mesmo em subprocesso).                                                                                                                                                                                            | F3    | -                                                                        |
| 04:04-170 | parcial  | LaneSet.lanes                                                                | `FE/model/document.ts:21` `readonly lanes: readonly Lane[];`                                                       | As raias são criadas, renomeadas e ordenadas na tela, mas não como lanes de um LaneSet, e só no processo principal.                                                                                                                                                                                                               | F3    | -                                                                        |
| 04:04-172 | parcial  | Lane: partição e partition element                                           | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | A raia já particiona os nós; falta o partition element (valor e tipo da partição) que uma ferramenta usa para determinar os Flow Nodes dela.                                                                                                                                                                                      | F5    | parte 9 (Resource)                                                       |
| 04:04-174 | parcial  | Lane: herança de BaseElement                                                 | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | Dos atributos de BaseElement a raia só tem id; faltam documentation, extensionDefinitions e extensionValues, além dos atributos da Tabela 10.135.                                                                                                                                                                                 | F3    | -                                                                        |
| 04:04-179 | parcial  | Lane.flowNodeRefs                                                            | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | A pertença é gravada ao contrário (laneId no nó) e só no processo principal: os nós internos de subprocesso não têm raia e o evento preso a uma tarefa não muda de raia pelo arraste; não há partitionElement que a determine nem a lista flowNodeRefs no modelo e no contrato.                                                   | F3    | -                                                                        |
| 04:04-184 | parcial  | Process.isClosed=false ou sem valor                                          | `IC/domain/model/WebhookEvent.java:13` `TASK_DECIDED("task.decided", 1),`                                          | Há envios fora do desenho (webhooks de saída), sem elemento no processo; o recebimento não modelado é recusado, e não há o atributo isClosed.                                                                                                                                                                                     | F9    | parte 1 F3 e F4                                                          |
| 10:10-028 | parcial  | Event: herança de FlowElement                                                | `PG/NodeKind.java:16` `WAIT_EVENT("wait-event", "Aguardar evento"),`                                               | O nó tem id e nome; faltam categoryValueRef, auditing, monitoring e as associações de Event (properties).                                                                                                                                                                                                                         | F11   | partes 14 (properties) e 19                                              |
| 11:11-130 | parcial  | Scope                                                                        | `PG/RunExpressions.java:61` `RunStepData owner = scope == null ? null : data.get(scope);`                          | O escopo tem dados (saídas das etapas, entradas e saídas do subprocesso), mas não tem eventos capturáveis e lançáveis nem conversações.                                                                                                                                                                                           | F13   | partes 1, 14 e 17                                                        |
| 11:11-132 | parcial  | Scope instances                                                              | `PG/RunRefs.java:22` `return scope == null ? id : scope + SEPARATOR + id;`                                         | Há escopos aninhados com várias fichas ativas, mas não há instância de escopo como entidade (identidade, ciclo de vida e consulta por instância) para todos os casos de multiplicidade.                                                                                                                                           | F13   | partes 10 e 11                                                           |
| 11:11-133 | parcial  | Ciclo de vida de scope instance                                              | `PG/RunToken.java:18` `/** Marca o subprocesso em andamento; só recebe exceção. */`                                | A execução tem estados próprios (ativa, pausada, cancelando, encerrada) e a ficha tem pendente, esperando e escopo; faltam os estados por instância de escopo (Activated, In Compensation, Compensation, In Error, In Cancellation, Cancelled).                                                                                   | F13   | partes 1, 2, 5 e 13                                                      |
| 11:11-134 | parcial  | Elementos com características de scope                                       | `PG/NodeKind.java:27` `SUBPROCESS("subprocess", "Subprocesso"),`                                                   | Só o processo, o subprocesso embutido e as iterações têm comportamento de escopo; faltam coreografia, pool e o corpo de multi-instância de subprocesso como escopo próprio.                                                                                                                                                       | F13   | partes 10, 16 e 18                                                       |
| 11:11-138 | parcial  | Scope: dados, eventos e correlation keys explícitos ou implícitos            | `PG/RunExpressions.java:61` `RunStepData owner = scope == null ? null : data.get(scope);`                          | Os dados podem ser explícitos (entradas e saídas) ou implícitos (saídas de etapas); eventos e correlation keys de escopo não existem, nem explícitos nem implícitos.                                                                                                                                                              | F13   | partes 1 e 14                                                            |
| 01:01-027 | atendido | Lane                                                                         | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | nada                                                                                                                                                                                                                                                                                                                              | F3    | -                                                                        |
| 01:01-052 | atendido | laneSet [sub-classe Descriptive]                                             | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | nada                                                                                                                                                                                                                                                                                                                              | F3    | -                                                                        |
| 01:01-054 | atendido | laneSet [sub-classe Descriptive]                                             | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                      | nada                                                                                                                                                                                                                                                                                                                              | F3    | -                                                                        |
| 04:04-117 | atendido | Process                                                                      | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`                   | nada                                                                                                                                                                                                                                                                                                                              | F6    | -                                                                        |
| 04:04-118 | atendido | Process: níveis de definição                                                 | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | nada                                                                                                                                                                                                                                                                                                                              | F6    | -                                                                        |
| 04:04-150 | atendido | Process privado (interno)                                                    | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,` | nada                                                                                                                                                                                                                                                                                                                              | F6    | -                                                                        |
| 04:04-157 | atendido | Lane: texto e posição do nome                                                | `FE/lanes-layer.tsx:122` `<span className="process-lane__name">{lane.name}</span>`                                 | nada                                                                                                                                                                                                                                                                                                                              | F1    | -                                                                        |
| 04:04-160 | atendido | Lane: sem semântica de uso definida                                          | `CF/ProcessCases.java:46` `"A raia não muda o caminho da execução",`                                               | nada                                                                                                                                                                                                                                                                                                                              | F3    | -                                                                        |
| 04:04-168 | atendido | LaneSet não é exibido no diagrama                                            | `FE/lanes-layer.tsx:122` `<span className="process-lane__name">{lane.name}</span>`                                 | nada                                                                                                                                                                                                                                                                                                                              | F3    | -                                                                        |
| 04:04-175 | atendido | Lane.name                                                                    | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                    | nada                                                                                                                                                                                                                                                                                                                              | F3    | -                                                                        |
| 04:04-180 | atendido | Instâncias de Process                                                        | `CF/ProcessCases.java:52` `"O mesmo plano serve a várias instâncias, todas pelos passos dele",`                    | nada                                                                                                                                                                                                                                                                                                                              | F13   | -                                                                        |
| 04:04-181 | atendido | Instâncias de Process: validade em relação ao modelo                         | `CF/ProcessCases.java:55` `"A instância não conclui uma etapa fora da ordem do modelo",`                           | nada                                                                                                                                                                                                                                                                                                                              | F13   | -                                                                        |
