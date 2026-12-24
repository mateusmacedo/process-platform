# Conferência da parte 14, lote 1 de 3: Dados (#169)

Entrega 13. Código conferido: `main` em `8adf06af9`, 24/12/2026. Lista de base: `13-requisitos/dados.md` (levantamento em `b1bde5205`). Detalhe por requisito, com o que falta por camada, as citações e as buscas: `conferencia-14-lote-1/conferencia.json`.

Este lote são os 104 primeiros dos 314 requisitos da lista, de `01:01-029` a `09:09-076`, todos da seção de ausentes. Os lotes 2 e 3 são de outros agentes.

## Contagem

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 0            | 0           |
| parcial  | 0            | 3           |
| ausente  | 104          | 101         |
| total    | 104          | 104         |

Os ids do JSON são exatamente os 104 do lote (conferido por script). 331 citações de código conferidas com o `check_citations.py`, nenhuma divergente. As 221 citações que o levantamento deu a estes requisitos continuam batendo na `main`.

A lista tem 350 linhas que começam com `- **`: 314 requisitos e os 36 pontos que pedem decisão, que repetem ids. A divisão em lotes usou os 314.

## O que mudou desde o levantamento

Nenhum código novo mudou estes requisitos. Depois do levantamento entraram a suíte de conformidade (só testes), a trava de escopo e os achados do Escoteiro no painel. As três mudanças de estado abaixo são correção de leitura: o levantamento deu estados diferentes ao mesmo fato.

| Requisito                                                               | Antes   | Depois  | Motivo                                                                                                                                                                              | Citação                                                                                                                                                                           |
| ----------------------------------------------------------------------- | ------- | ------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-371 `dataAssociation [sub-classe Common Executable]`              | ausente | parcial | O levantamento não considerou o id que o par DataMapping já tem; 09:09-152, do mesmo id, está como parcial pela mesma citação.                                                      | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/DataMapping.java:9`: `public record DataMapping(String id, String key, String expression) {` |
| 01:01-463 `Assignment [sub-classe Common Executable, classes de apoio]` | ausente | parcial | O levantamento não considerou o id que o par DataMapping já tem; 09:09-159, do mesmo id, está como parcial pela mesma citação.                                                      | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/DataMapping.java:9`: `public record DataMapping(String id, String key, String expression) {` |
| 07:07-213 `Activity: InputSet disponível`                               | ausente | parcial | O levantamento não considerou que o bloco de atividade já separa campo obrigatório de opcional: a publicação cobra a expressão do obrigatório, e o worker recusa a entrada sem ele. | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityRules.java:148`: `if (field.required() && !written.contains(field.name())) {`        |

O que falta nos três continua grande: não há elemento de associação, de Assignment nem de InputSet. Se o mantenedor preferir manter os três como ausentes, o trabalho a fazer é o mesmo.

Citação nova, sem mudar estado: 07:07-114 passa a ter um caso da suíte de conformidade que descreve o comportamento de hoje (não rodei a suíte): `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:46`: `"A mensagem recebida não leva conteúdo para o processo",`

Casos de fronteira que ficaram como ausentes:

- **03:03-052** (estrutura separada do uso): o esquema da atividade fica fora do bloco, que só a cita. Mas ele é parte da atividade, e nenhum outro dado pode referenciá-lo.
- **07:07-211** (Ready para Active): a atividade automática só é agendada depois de calcular a entrada. Mas não há os dois estados, e a falta de dado vira incidente.

## Pontos que a lista marca como `pede decisão` (8 dos 36 da parte)

- **09:09-017** `DataObject (estados)` (linha 9765): O texto diz que Data Objects não podem especificar estados, mas 09-024 diz que podem referenciar um DataState, e 09-015 e 09-018 dão estado à referência: decidir se o estado é declarado no Data Object, na referência ou nos dois. Fato conferido: O metamodelo dá `dataState` aos dois (herdado de `ItemAwareElement`).
- **09:09-024** `DataState (em DataObject)` (linha 9803): Conflita com 09-017, que diz que Data Objects não podem especificar estados: decidir qual vale. Fato conferido: O metamodelo dá `dataState` ao Data Object (herdado de `ItemAwareElement`).
- **09:09-025** `DataState` (linha 9804): A definição dos estados está fora do escopo da especificação: a plataforma precisa decidir quais valores e que efeito um DataState tem, já que nada pode ficar só conceitual. Fato conferido: A especificação não ajuda aqui: a resposta é do mantenedor.
- **09:09-037** `DataStore` (linha 9892): O texto não descreve a forma, só a figura: conferir o desenho na Figura 10.54. Fato conferido: O PDF com a figura não está no material; o texto extraído só traz o rótulo (linhas 9897 a 9900).
- **09:09-045** `Property (quem pode conter)` (linha 9940): Permite Properties em Processes, mas 09-046 exige que estejam contidas num FlowElement (e Process não é um): decidir se o processo tem Properties. Fato conferido: A tabela de Process (linha 7386) e o metamodelo dão `properties` ao Process, à Activity e ao Event.
- **09:09-046** `Property` (linha 9943): Exige que Property esteja num FlowElement, mas 09-045 a permite também em Processes: decidir qual vale. Fato conferido: Mesma decisão de 09:09-045; só a frase da linha 9944 restringe ao FlowElement.
- **09:09-067** `DataInput de Process de nível superior` (linha 10048): Proíbe o Data Input do processo como destino de associações, mas 09-180 o usa como destino das DataOutputAssociations do Start Event: decidir qual vale. Fato conferido: A proibição está na linha 10048; o uso como destino, nas linhas 10506 e 10507.
- **09:09-071** `DataInput.optional=true` (linha 10064): O texto diz que com optional=true a Activity não começa até o valor chegar, e optionalInputRefs (09-118) descreve entradas que podem estar unavailable no início: decidir qual semântica vale. Fato conferido: O metamodelo não tem `optional` no DataInput; tem `InputSet.optionalInputRefs` e `DataInput.inputSetWithOptional`.

## Conflitos que a lista não marca

Vistos na conferência; também pedem decisão antes do desenho.

- **01:01-286, 01:01-288 e 01:01-475 contra 09:09-004.** A sub-classe Common Executable diz que a linguagem de tipos MUST ser XML Schema e a de acesso a dados MUST ser XPath (linhas 1457 e 1459). A seção 10.3 deixa o fornecedor trocar as duas (linhas 9707 e 9708). A lista põe 09:09-004 como atendido e os outros três como ausentes. Sai da mesma decisão de 09:09-187 (XPath) e vale também para 03:03-050, 03:03-051 e 09:09-003.
- **09:09-041, padrão de `isUnlimited`.** O texto diz `false` (linha 9919); o metamodelo diz `true` (`tmp/bpmn-13/bpmn-metamodel/bpmn.json:1257`).
- **09:09-038, herança do DataStore.** O texto diz que ele herda de FlowElement por meio de RootElement (linhas 9908 e 9909); no metamodelo ele herda de RootElement e ItemAwareElement, sem FlowElement (`tmp/bpmn-13/bpmn-metamodel/bpmn.json:1239`).
- **01:01-372, `name` da dataAssociation.** A Tabela 2.3 pede o atributo (linha 1500), mas o metamodelo não o dá à classe DataAssociation.
- **07:07-228, IORule.** A seção 13.2.2 usa o IORule (linha 20003), e a Tabela 10.61 diz que `outputSetRefs` com `inputSetRefs` o substitui (linhas 10261 e 10262). É a mesma regra com dois nomes; o trabalho deve ser um só, com 09:09-122.
- **09:09-040, depósito cheio.** O texto define a capacidade e não diz o que acontece com a gravação que passa dela.

## Perguntas em aberto que tocam o lote

A ligação entre pergunta e requisito é desta conferência; o arquivo de perguntas não a traz.

Diretas:

- `perguntas-em-aberto.md:7`: Os DataOutput de um Process precisam estar completos em todo EndEvent? (dados-participantes-artefatos#9) [sem resposta no texto]. Toca: 09:09-060.
- `perguntas-em-aberto.md:30`: O SubProcess embutido enxerga os dados do processo pai diretamente, ou só pelas DataAssociations? (subprocessos-chamadas-transacoes#4) [sem resposta no texto]. Toca: 04:04-141, 09:09-013, 09:09-051, 09:09-052.
- `perguntas-em-aberto.md:43`: Que estruturas uma coleção de dados precisa suportar? (tarefas-lacos-recursos#57) [sem resposta no texto]. Toca: 03:03-054, 09:09-021, 09:09-028.
- `perguntas-em-aberto.md:94`: Qual é a linguagem padrão de expressão quando language não é declarado, e a plataforma pode declarar CEL por URI? (03-175) [resposta parcial]. Toca: 01:01-288, 03:03-011, 03:03-013, 03:03-127, 09:09-003.
- `perguntas-em-aberto.md:103`: O mapeamento de entrada da CallActivity é feito contra o InputOutputSpecification do processo chamado, e o que acontece quando falta uma entrada obrigatória? (08-286) [resposta parcial]. Toca: 07:07-213, 07:07-214, 09:09-064, 09:09-071.
- `perguntas-em-aberto.md:130`: ioSpecification é obrigatória para quais tarefas, e como associações com transformação e atribuição são avaliadas? (07-272) [resposta parcial]. Toca: 01:01-136, 01:01-433, 09:09-058, 09:09-059, 09:09-060.
- `perguntas-em-aberto.md:131`: A saída precisa poder ser associada a um DataObject do processo? (07-273) [resposta parcial]. Toca: 01:01-135, 01:01-544, 09:09-013.

Tangenciais (decididas em outra parte, mas tocam requisito deste lote):

- `perguntas-em-aberto.md:65`: O sinal endereçado a uma ativação (execução e activationId), sem messageRef nem correlação, atende ao que a especificação pede de um catch de mensagem? (10-407) [resposta parcial]. Toca: 07:07-114.
- `perguntas-em-aberto.md:91`: A especificação admite condição não formal avaliada por pessoa? (03-170) [resposta parcial]. Toca: 03:03-005, 03:03-124.
- `perguntas-em-aberto.md:96`: Quando duas fichas chegam ao mesmo SubProcess, a especificação exige uma instância independente por ficha, com dados próprios? (08-270) [resposta parcial]. Toca: 09:09-049, 09:09-050.
- `perguntas-em-aberto.md:109`: O que uma GlobalBusinessRuleTask devolve à CallActivity? (08-304) [resposta parcial]. Toca: 07:07-128.
- `perguntas-em-aberto.md:113`: O que distingue a ReceiveTask de um evento intermediário de captura de mensagem? (07-254) [resposta parcial]. Toca: 07:07-112, 07:07-114.
- `perguntas-em-aberto.md:124`: Cada instância de subprocesso multi-instância tem escopo de dados próprio? (08-330) [resposta parcial]. Toca: 09:09-049, 09:09-051.

## O que a plataforma tem hoje para o lote

### Catálogo e modelo (`packages/process-graph`)

- O catálogo tem 20 tipos de nó, nenhum de dado.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeKind.java:6`: `* Os 20 tipos de nó do editor de processos, com o nome que o documento grava`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:75`: `public static final int VERSION = 5;`
- O desenho guarda nós, ligações e raias. O processo não tem atributo próprio nem definições.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java:18`: `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`
- Os campos de um nó são uma lista fechada; ninguém cria uma propriedade.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:15`: `public enum NodeField {`
- O dado de pessoa é o campo a preencher, com o tipo escrito nele.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/StepField.java:29`: `public record StepField(String id, String label, String type,`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/StepField.java:40`: `public static final Set<String> TYPES = Set.of(TEXT, "long-text",`
- O dado de atividade automática vem do esquema dela, com a marca de obrigatório.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityType.java:22`: `List<ActivityField> input, List<ActivityField> output) {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityField.java:16`: `boolean required, List<String> options) {`
- O mapeamento é um par com id, chave e expressão. Existe na entrada da atividade e nas entradas e saídas do subprocesso.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/DataMapping.java:9`: `public record DataMapping(String id, String key, String expression) {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:48`: `INPUT_MAPPINGS("inputMappings", FieldType.DATA_MAPPINGS,`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:85`: `DATA_INPUTS("dataInputs", FieldType.DATA_MAPPINGS, "Dados de entrada",`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:87`: `DATA_OUTPUTS("dataOutputs", FieldType.DATA_MAPPINGS, "Dados de saída",`
- A espera por evento não tem campo de dado.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:189`: `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, EXPECTED,`

### Documento (`packages/process-document`)

- Versão 2, com `version`, `lanes` e `graph`. O leitor não lê o que o modelo não usa.
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:32`: `static final int VERSION = 2;`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:52`: `static Graph level(JsonNode json, DocumentPath path) {`
- O id do par é obrigatório na leitura.
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentValues.java:180`: `mappings.add(new DataMapping(at.member("id").text(mapping.get("id")),`

### Validação (`apps/backend/process/core` e `ActivityRules`)

- Chaves, expressões e referências são conferidas por nível.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DataRules.java:65`: `List<ValidationIssue> of(Graph graph, Node owner) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java:100`: `issues.addAll(dataRules.of(level, owner));`
- A expressão só pode ler `etapas` e `entrada`, e `entrada` só existe dentro de subprocesso.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ExpressionFinding.java:62`: `return error("\"" + root + "\" não é um dado conhecido; use "`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ExpressionFinding.java:69`: `return error("\"" + INPUT + "\" só existe dentro de um subprocesso");`
- O campo obrigatório da atividade precisa de expressão.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityRules.java:148`: `if (field.required() && !written.contains(field.name())) {`
- A única regra de coleção é a fonte do `para cada`.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DataRules.java:103`: `return List.of(sourceIssue("for-each-source-not-list", node,`

### Interpretador (`packages/process-graph` e `process-cel`)

- O dado fica no endereço da etapa que o produziu, até o fim da execução.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunFlow.java:83`: `data.put(ref, stepData);`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunState.java:25`: `List<String> takenExits, Map<String, RunStepData> data,`
- O escopo de uma expressão são as etapas do nível e as entradas do subprocesso dono dele.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunExpressions.java:52`: `static Scope scopeOf(RunLevel level, String scope,`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunExpressions.java:62`: `Map<String, Object> input = owner == null ? Map.of() : owner.inputs();`
- A entrada de um mapeamento é calculada uma vez, na ativação; a expressão em branco fica de fora.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityBlocks.java:81`: `for (DataMapping mapping : place.step().node().data().inputMappings()) {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityBlocks.java:82`: `if (mapping.expression().isBlank()) {`
- O dado de dentro do subprocesso só é apagado quando ele começa de novo.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRules.java:84`: `flow.forgetWithin(place.ref());`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunFlow.java:91`: `data.keySet().removeIf(ref -> RunRefs.isWithin(ref, scope));`
- Um mapeamento só aceita texto, número ou verdadeiro e falso.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunExpressions.java:22`: `static final String NOT_A_VALUE = "A expressão precisa resultar em texto, "`
- Há uma só linguagem, CEL, atrás de uma porta que não recebe a linguagem.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out/ExpressionEngine.java:48`: `Evaluation evaluate(String expression, Scope scope);`
  - `packages/process-cel/src/main/java/dev/processplatform/process/cel/CelExpressionEngine.java:42`: `public class CelExpressionEngine implements ExpressionEngine {`
- A mensagem recebida não leva conteúdo.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEvent.java:85`: `record MessageReceived(String step, String token) implements RunEvent {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunSignals.java:58`: `return RunActions.choose(target, List.of(Ports.RECEIVED), Map.of(), null,`

### Worker e execução (`apps/backend/run` e `activity-worker`)

- A execução nova começa sem dado de entrada: nem o pedido de início nem a entrada do workflow o levam. Só a retomada de uma migração traz os dados da execução anterior.
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/StartRequest.java:15`: `public record StartRequest(WorkspaceId workspace, RunId run, CardId card,`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunInput.java:26`: `public record RunInput(String workspaceId, String runId, String processId,`
- A entrada que não se calcula para a etapa num incidente; não há espera por dado.
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1585`: `ActivityInput values = interpreter.activityInput(plan, state,`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1589`: `return activityRefused(step, refusal.get());`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java:147`: `return Optional.of(ActivityFailures.invalidInput(values.problems()));`
- O worker Go valida a entrada contra o esquema da atividade.
  - `apps/backend/activity-worker/internal/core/runner.go:128`: `if fields := activity.Input.Validate(request.Input); len(fields) > 0 {`
- O sinal leva só ids, ativação e nome do evento.
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/SignalInput.java:10`: `public record SignalInput(String signalId, String deliveryId,`

### Serviços

- O hash da versão e a comparação de revisões só conhecem nós, ligações e raias; o id do par entra no hash.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java:51`: `private static Map<String, String> levelMembers(Graph graph) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java:231`: `members.put("id", string(mapping.id()));`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java:28`: `public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,`
- Fora do desenho, há o cadastro de campos por tipo de cartão, no `board`; as expressões do processo não leem esses campos.
  - `apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/model/CardType.java:23`: `public record CardType(CardTypeId id, BoardId board, String name, Color color,`

### Contratos

- O documento é um objeto aberto na API do `process`.
  - `apps/backend/process/openapi/openapi.yaml:263`: `DocumentRequest:`
  - `apps/backend/process/openapi/openapi.yaml:542`: `JsonObject:`
- A API do `run` devolve os dados por etapa.
  - `apps/backend/run/openapi/openapi.yaml:626`: `RunStepData:`
- O sinal interno e o comando externo não têm campo de conteúdo.
  - `apps/backend/run/openapi/openapi.yaml:684`: `SignalBody:`
  - `apps/backend/run/openapi/openapi.yaml:688`: `- eventName`
  - `packages/contracts/schemas/run.external-signal-requested.v1.json:4`: `"title": "run.external-signal-requested.v1",`
- As atividades usam JSON Schema 2020-12.
  - `packages/contracts/activities/http.request.v1.json:19`: `"$schema": "https://json-schema.org/draft/2020-12/schema",`

### Painel (`apps/frontend/backoffice`)

- A biblioteca tem quatro grupos, sem grupo de dados.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-specs.ts:172`: `export const BLOCK_CATEGORIES: readonly CategorySpec[] = [`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-specs.ts:180`: `export const BLOCK_SPECS: readonly BlockSpec[] = [`
- Não há forma nem marcador de dado na notação.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:6`: `export type NotationShape =`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:18`: `export type NotationMarker =`
- O canvas tem um só tipo de ligação.
  - `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:58`: `export const edgeTypes = { process: ProcessEdgeView };`
  - `apps/frontend/backoffice/src/app/(painel)/processos/process-graph.ts:148`: `type: 'process',`
- Os mapeamentos são editados em lista, no painel de propriedades.
  - `apps/frontend/backoffice/src/app/(painel)/processos/properties/data-mappings-editor.tsx:34`: `placeholder: 'etapas.<bloco>.<dado>',`
  - `apps/frontend/backoffice/src/app/(painel)/processos/properties/data-mappings-editor.tsx:73`: `itemId: mapping.id,`

### E2E e suíte de conformidade

- O e2e de dados cobre condição, valor inicial e referência a dado que não existe. Nenhum cenário edita entrada ou saída de subprocesso no editor; só o duplo da execução filha traz uma saída declarada.
  - `apps/frontend/backoffice-e2e/src/process-data-flow.spec.ts:36`: `const RULE = 'etapas.pedido.valor > 1000';`
  - `apps/frontend/backoffice-e2e/src/support/process-child.ts:59`: `dataOutputs: [{ id: 'receipt', key: OUTPUT_KEY, expression: 'saida' }],`
- A suíte tem um caso que cobra que a mensagem recebida não deixe dado (caso de 10:10-025), o contrário do que 07:07-114 pede.
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:46`: `"A mensagem recebida não leva conteúdo para o processo",`

### Camada que a lista esquece

Todo elemento novo do documento muda o hash da versão e a comparação de revisões, no `process`. A lista não cita `servicos` em boa parte dos requisitos de elemento e de atributo (por exemplo 01:01-092, 03:03-056, 09:09-013 e 09:09-045). O desenho das fatias precisa incluir `CanonicalGraph` e `RevisionDiff` em todas elas.

## O que não foi conferido

- Nada foi executado: nenhum teste, build, simulação, Floci ou tela no navegador. Todo estado vem da leitura do código da `main` no commit `8adf06af9`.
- Os símbolos das figuras 8.11, 10.52, 10.53, 10.54 e 10.58 (associação direcionada, Data Object, coleção, Data Store e Data Input): o material só tem o texto extraído, sem as imagens.
- As diferenças entre a especificação 2.0 (formal/2011-01-03) e a 2.0.2 (formal/2013-12-09), que não foi obtida (P13-06). O metamodelo em JSON não diz de qual versão veio; por isso as divergências dele com o texto estão só apontadas.
- O trabalho em andamento em `.claude/worktrees/` não foi lido. As partes 1 a 5, 8, 9 e 15 podem mudar o catálogo, o documento e os contratos antes de a parte 14 começar.
- `backoffice-bff`: não conferi quais rotas novas o Data Store e o conteúdo da mensagem pedem. Nenhuma linha do lote cita o BFF como camada, e a tela do Data Store vai precisar dele.
- A ausência foi provada por busca textual nos arquivos versionados de `apps`, `packages`, `infra` e `tools` (sem Markdown e sem o índice da suíte) e pela leitura dos pontos citados. Uma implementação com nome sem relação com o termo da especificação escaparia da busca.
- Os lotes 2 e 3. As comparações com 09:09-004, 09:09-070, 09:09-118, 09:09-122, 09:09-152 e 09:09-159 usam o estado e a citação que o levantamento deu a eles.
