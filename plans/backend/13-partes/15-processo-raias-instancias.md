# Entrega 13, parte 15 (#170): processo, raias e instâncias

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo do repositório foi alterado.

## 1. Resumo

- Requisitos da parte: 93. Ausentes: 47. Parciais: 34. Atendidos: 12. Nenhum estado mudou em relação à lista de 24/12.
- A plataforma não tem, no código, `LaneSet`, sub-raias, matriz, `partitionElement`, `processType`, `isExecutable`, `isClosed` de processo (o `ProcessRun.isClosed` que existe diz que a execução foi encerrada), `supports`, `Auditing`, `Monitoring` nem instância de escopo como entidade. A raia é `id` e `name` (`PG/Lane.java:9` `public record Lane(String id, String name) {`) e o desenho é uma lista plana (`PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`).
- Divisão: 13 fatias, soma de 108 pontos, contra os 13 registrados para a parte (D33).
- Dependência do plano (parte 9, #164): só a F5 (04:04-172, 173, 176 e 177) precisa dela, pelo `Resource`. Os outros 89 requisitos não dependem. A F1 pode começar já; a F2 também, com um arquivo dentro de `properties/`. As demais esperam o merge da F1 da jarvis (#179), porque mexem em `Graph.java`, `DocumentReader.java`, `DocumentWriter.java`, `document.ts` e `properties/`.
- A premissa da divisão entre as sessões não se confirma por inteiro: as raias e os atributos do processo moram em arquivos que o primeiro pacote da jarvis altera. Nenhuma fatia da parte 15, além da F1, fica fora deles.
- Há dez decisões que só o mantenedor fecha: D02, D07, D08, D10, D20, D21, D22, D24, D32 e D33. Cada uma tem a recomendada, que vale enquanto ele não responder.

| Fatia | Título                                                  | Requisitos | Pontos | Depende de                                                                                                                                                                        | Toca arquivos da jarvis |
| ----- | ------------------------------------------------------- | ---------: | -----: | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------- |
| F1    | Raia na forma do BPMN (retângulo fechado e rótulo)      |          3 |      2 | nenhuma                                                                                                                                                                           | não                     |
| F2    | Atributos da instância nas expressões (processo.estado) |          1 |      3 | nenhuma (os valores além de Active chegam com as partes que criam os estados, ver F13); mexe nos mesmos arquivos de expressão da fatia 9.5 (raiz atividades): uma depois da outra | sim                     |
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
| Total |                                                         |         93 |    108 |                                                                                                                                                                                   |                         |

Abreviações de caminho usadas neste documento:

| Sigla | Caminho                                                                                  |
| ----- | ---------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`    |
| PP    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out` |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`           |
| CEL   | `packages/process-cel/src/main/java/dev/processplatform/process/cel`                     |
| CF    | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`     |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`               |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`                |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                       |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                        |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                   |
| BC    | `apps/backend/board/core/src/main/java/dev/processplatform/board/core`                   |
| BA    | `apps/backend/board/src/main/java/dev/processplatform/board/adapters`                    |
| IC    | `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`       |
| TK    | `apps/backend/task/core/src/main/java/dev/processplatform/task/core`                     |
| CT    | `packages/contracts`                                                                     |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                    |
| SCSS  | `apps/frontend/backoffice/src/scss`                                                      |
| TF    | `infra/terraform/envs/local/data/main.tf`                                                |
| SPEC  | `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`                                   |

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
  - A. Registrar 108 pontos, por fatia, no lugar dos 13. Ganha: tamanho medido. Perde: o total da entrega sobe.
  - B. Comprimir as fatias para somar 13. Ganha: total igual. Perde: número sem base.
- **Escolhida:** A (recomendada).
- **Por quê:** São 81 requisitos a implementar, em até oito camadas, contra 13 pontos registrados.
- **Fonte:** `plans/backend/13-catalogo-de-nos-bpmn.md:65` `[Processo, raias e instâncias]`; relatório da entrega, 24/12 12:50 (parte 1: 34 para 128).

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
- **Requisitos (3) e prova de cada um:**

| Requisito | Prova                                                                                 |
| --------- | ------------------------------------------------------------------------------------- |
| 04:04-157 | teste de unidade do LanesLayer e e2e: o nome aparece dentro da forma, no topo         |
| 04:04-158 | teste de unidade e e2e: quatro bordas, linha simples contínua e cantos retos          |
| 04:04-159 | teste de unidade e e2e: nenhuma linha separa o nome do conteúdo na raia sem sub-raias |

### F2. Atributos da instância nas expressões (processo.estado)

- **Objetivo:** A pessoa escreve processo.estado numa condição ou num mapeamento; a publicação aceita, a simulação e a execução avaliam.
- **Depende de:** nenhuma (os valores além de Active chegam com as partes que criam os estados, ver F13); mexe nos mesmos arquivos de expressão da fatia 9.5 (raiz atividades): uma depois da outra.
- **Estimativa:** 3. Conta: porta de expressão, CEL e validação (2), painel, casos e e2e (1).
- **Toca arquivos da jarvis:** Sim, só em `properties/available-data.tsx` (acrescentar o dado à lista de dados disponíveis). Nenhum dos arquivos Java da lista.
- **Projetos:** process-graph, process-cel, process-core, backoffice, backoffice-e2e.
- **Arquivos:** PP/ExpressionEngine.java, PG/RunExpressions.java, PG/ProcessState.java (novo), CEL/CelExpressionEngine.java, PC/domain/model/ExpressionFinding.java, CF/ProcessCases.java, FE/model/expression-roots.ts, FE/properties/available-data.tsx, apps/frontend/backoffice-e2e/src/process-data-flow.spec.ts.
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
- **Estimativa:** 13. Conta: atributos no documento e na forma canônica (2), perfil de validação (3), recusa de partida no process, no board, no run e na migração (3), tela de propriedades (3), contratos, e2e e casos (2).
- **Toca arquivos da jarvis:** Sim: `Graph.java`, `DocumentReader.java`, `DocumentWriter.java`, `openapi.yaml` do process e do run, `document.ts`.
- **Projetos:** process-graph, process-document, process-core, process, board-core, board, run-core, run-worker, run, backoffice, backoffice-e2e.
- **Arquivos:** PG/ProcessAttributes.java (novo), PG/Graph.java, PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/CanonicalGraph.java, PC/domain/model/GraphValidator.java, PC/domain/model/ProcessAttributeRules.java (novo), PC/domain/model/CallRules.java, PC/domain/model/EventRules.java (novo na parte 1), PC/application/service/SimulateProcess.java, PA/in/rest/VersionSummaryResponse.java, apps/backend/process/openapi/openapi.yaml, BC/domain/model/PublishedVersion.java, BC/domain/model/BindingActivation.java, BA/out/rest/ProcessPublishedVersions.java, RC/domain/model/PublishedVersion.java, RC/domain/model/ProcessRun.java, RW/adapters/out/rest/ProcessApi.java, RW/adapters/out/migration/ProcessMigrationTargets.java, apps/backend/run/openapi/openapi.yaml, FE/process-properties-dialog.tsx (novo), FE/process-editor.tsx, FE/model/document.ts, FE/model/draft.ts, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/support/process-service/, apps/frontend/backoffice-e2e/src/process-attributes.spec.ts (novo).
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
- **Estimativa:** 8. Conta: perfil público de validação (2), leitura externa pelo integration (3), tela (1), e2e e casos (2).
- **Toca arquivos da jarvis:** Sim: `openapi.yaml` do process (rota de leitura dos públicos).
- **Projetos:** process-core, process, integration-core, integration, backoffice, backoffice-e2e.
- **Arquivos:** PC/domain/model/ProcessAttributeRules.java (novo na F6), PA/in/rest/VersionsResource.java, apps/backend/process/openapi/openapi.yaml, apps/backend/integration/openapi/openapi.yaml, apps/backend/integration/serverless.yml, IC/application/service/ListPublicProcesses.java (novo), FE/process-properties-dialog.tsx (novo na F6), apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/inbound-form-dialog.tsx, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/inbound-integrations.spec.ts.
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
- **Estimativa:** 8. Conta: atributo e validação (1), conferência de instância como função pura (3), leitura no run e tela (3), e2e e casos (1).
- **Toca arquivos da jarvis:** Sim: `DocumentReader.java`, `DocumentWriter.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, process-document, process-core, run-core, run, backoffice, backoffice-e2e.
- **Arquivos:** PG/ProcessAttributes.java (novo na F6), PG/SupportCheck.java (novo), PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/ProcessAttributeRules.java (novo na F6), RC/application/service/ViewRun.java, apps/backend/run/openapi/openapi.yaml, FE/process-properties-dialog.tsx (novo na F6), FE/viewer/process-run-viewer.tsx, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-attributes.spec.ts (novo na F6).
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
- **Estimativa:** 8. Conta: atributo (1), entrada e registro no run (3), supressão de webhooks por contrato (2), telas e e2e (2).
- **Toca arquivos da jarvis:** Sim: `DocumentReader.java`, `DocumentWriter.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, process-document, run-core, run-worker, run, run-persistence, contracts, task-core, task-consumer, task-persistence, integration-core, integration, backoffice-bff, backoffice, backoffice-e2e.
- **Arquivos:** PG/ProcessAttributes.java (novo na F6), PD/DocumentReader.java, PD/DocumentWriter.java, RC/application/service/DeliverExternalSignal.java, RC/application/service/RecordInteraction.java (novo), RA/in/rest/RunInteractionsResource.java (novo), apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java, RW/adapters/in/engine/EffectViews.java, apps/backend/run/openapi/openapi.yaml, CT/schemas/task.dispatched.v1.json, CT/schemas/task.decided.v1.json, CT/schemas/run.closed.v1.json, TK/domain/model/HumanTask.java, IC/application/service/FanOutEvent.java, IC/domain/model/WebhookDelivery.java, apps/backend/integration/openapi/openapi.yaml, RC/domain/model/ProcessRun.java, RC/domain/model/PublishedVersion.java, RC/domain/model/RunFact.java, packages/run-persistence, apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go, FE/viewer/run-step-panel.tsx, apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/webhook-deliveries-dialog.tsx, apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/webhook-delivery-view.ts, apps/frontend/backoffice-e2e/src/support/run-service/, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/inbound-integrations.spec.ts.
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
- **Estimativa:** 8. Conta: interpretador e worker (3), API do run e task (2), telas (2), e2e e casos (1).
- **Toca arquivos da jarvis:** Sim: `Interpreter.java`, `RunEvent.java`, `RunEffect.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, run-core, run-worker, run, contracts, task-core, task-consumer, task-persistence, infra/terraform, backoffice-bff, backoffice, backoffice-e2e.
- **Arquivos:** PG/RunEvent.java, PG/RunEffect.java, PG/Interpreter.java, PG/RunState.java, RC/application/service/RequestAdHocActivity.java (novo), RA/in/rest/RunAdHocActivitiesResource.java (novo), RW/adapters/in/queue/AdHocActivityRequestedRoute.java (novo), RW/adapters/in/engine/InterpreterWorkflow.java, apps/backend/run/openapi/openapi.yaml, TK/domain/model/HumanTask.java, apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java, packages/task-persistence, CT/schemas/task.dispatched.v1.json, CT/schemas/run.ad-hoc-activity-requested.v1.json (novo), TF, apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go, apps/frontend/backoffice-e2e/src/support/run-service/, FE/viewer/run-step-panel.tsx, FE/tarefas/task-table.tsx, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-ad-hoc-activity.spec.ts (novo).
- **Requisitos (1) e prova de cada um:**

| Requisito | Prova                                                                                                                     |
| --------- | ------------------------------------------------------------------------------------------------------------------------- |
| 04:04-182 | caso: a avulsa não muda o caminho e a instância só conclui depois dela; e2e pela tela da execução e pela caixa de tarefas |

### F11. Auditing, Monitoring e atributos de FlowElement

- **Objetivo:** O processo, os nós e as ligações declaram auditing e monitoring, e a execução os aplica.
- **Depende de:** F6 desta parte; D02, D07 e D08; parte 19 para categoryValueRef e documentation dos elementos; parte 20 para a forma XML.
- **Estimativa:** 13. Conta: catálogo, documento e ligação (3), efeito na execução (4), painel (4), contratos, e2e e casos (2).
- **Toca arquivos da jarvis:** Sim: `NodeField.java`, `NodeType.java`, `NodeTypes.java`, `DocumentReader.java`, `DocumentWriter.java`, `openapi.yaml` do run, `node-types.json` e a cópia do e2e, `properties/`.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run-worker, run, task-core, task, backoffice, backoffice-e2e.
- **Arquivos:** PG/Auditing.java (novo), PG/Monitoring.java (novo), PG/NodeField.java, PG/NodeType.java, PG/NodeTypes.java, PG/Edge.java, PG/ProcessAttributes.java (novo na F6), PD/DocumentReader.java, PD/DocumentWriter.java, PC/domain/model/CanonicalGraph.java, RC/application/service/ProjectRunEffects.java, apps/backend/run/openapi/openapi.yaml, CT/schemas/task.dispatched.v1.json, apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java, TK/domain/model/HumanTask.java, apps/backend/process/src/test/resources/node-types.json, apps/frontend/backoffice-e2e/src/support/process-service/node-types.json, FE/properties/block-fields.tsx, FE/properties/edge-properties.tsx, FE/process-properties-dialog.tsx (novo na F6), FE/viewer/run-step-panel.tsx, apps/frontend/backoffice-e2e/src/process-audit.spec.ts (novo).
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
- **Requisitos (2) e prova de cada um:**

| Requisito | Prova                                                                          |
| --------- | ------------------------------------------------------------------------------ |
| 07:07-030 | caso: a atividade sem entrada começa com a instância, com Início presente; e2e |
| 07:07-201 | caso no subprocesso                                                            |

### F13. Estado da instância e instâncias de escopo

- **Objetivo:** A execução mostra o state da instância e as instâncias de escopo dela, com o ciclo de vida de cada uma.
- **Depende de:** F2 desta parte; partes 1, 2, 5, 10, 11 e 13 para os estados; partes 14, 16, 17 e 18 para o conteúdo do escopo.
- **Estimativa:** 13. Conta: entidade de escopo no interpretador e no worker (5), projeção e API no run (3), tela (3), casos e e2e (2).
- **Toca arquivos da jarvis:** Sim: `Interpreter.java`, `RunEffect.java` e `openapi.yaml` do run.
- **Projetos:** process-graph, run-core, run-worker, run-persistence, run, backoffice-bff, backoffice, backoffice-e2e.
- **Arquivos:** PG/ScopeInstance.java (novo), PG/RunState.java, PG/RunEffect.java, PG/Interpreter.java, RW/adapters/in/engine/InterpreterWorkflow.java, RC/application/service/ViewRun.java, RA/in/rest/RunScopesResource.java (novo), packages/run-persistence, apps/backend/run/openapi/openapi.yaml, FE/viewer/process-run-viewer.tsx, FE/viewer/run-step-panel.tsx, apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go, apps/frontend/backoffice-e2e/src/support/run-service/, CF/ProcessCases.java, apps/frontend/backoffice-e2e/src/process-run-scopes.spec.ts (novo).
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
