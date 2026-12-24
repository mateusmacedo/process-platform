# Conferência da parte 14, lote 3 de 3: Dados (#169)

Entrega 13. Código conferido: `main` em `8adf06af9`, 24/12/2026. Lista de base: `plans/backend/13-requisitos/dados.md` (levantamento em `b1bde5205`). Detalhe por requisito, com o que falta por camada e as citações: `(scratchpad da sessão)/conferencia-14-lote-3/conferencia.json`.

**Faixa.** O arquivo tem 350 linhas que começam com "- **": 314 são requisitos (nas seções Ausentes, Parciais e Atendidos) e 36 são a lista de pontos que pedem decisão, que repete ids já listados. A divisão foi feita sobre os 314: 104, 104 e 106. O lote 3 vai do requisito 209 (`01:01-647`) ao 314 (`10:10-025`). Os três `lote-ids.txt` somam 314 ids, sem repetição e sem buraco.

## Contagem

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 4            | 4           |
| parcial  | 102          | 102         |
| ausente  | 0            | 0           |
| total    | 106          | 106         |

Por tipo: 34 atributos, 31 de semântica, 24 elementos e 17 regras. Os ids do JSON são exatamente os 106 do lote, conferidos por script. 392 citações de código conferidas com o `check_citations.py`, nenhuma divergente. As 289 citações do levantamento para estes requisitos também continuam batendo.

## O que mudou desde o levantamento

**Nenhum requisito mudou de estado.** Entre `b1bde5205` e `8adf06af9`, o código que não é teste só mudou no arranjo automático e na normalização de texto do painel e nos scripts de issue. Nada de dados mudou em `packages/process-graph`, `packages/process-cel`, `packages/process-document` nem em `apps/backend`.

Três atendidos ganharam caso na suíte de conformidade, e a citação nova entrou no JSON:

| Requisito | Antes    | Depois   | Motivo               | Citação                                                                                                                                                                      |
| --------- | -------- | -------- | -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 03:03-008 | atendido | atendido | Ganhou caso na suíte | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:40`: `"A condição em texto livre não roda: a decisão espera uma pessoa",` |
| 07:07-097 | atendido | atendido | Ganhou caso na suíte | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:43`: `"A mensagem é montada com os dados das etapas anteriores",`         |
| 10:10-025 | atendido | atendido | Ganhou caso na suíte | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:46`: `"A mensagem recebida não leva conteúdo para o processo",`           |

Dos parciais, 28 são de execução e estão no índice da suíte (`requirements.tsv`) sem caso.

Achados que o levantamento não trazia. Nenhum muda o estado; todos entraram no que falta:

| Requisitos                                 | Achado                                                                                                                                                                                                                   | Citação                                                                                                                                                                                          |
| ------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 09:09-053, 09:09-055, 09:09-139, 09:09-168 | O processo chamado não recebe as entradas. A mãe calcula os dados de entrada e os guarda na própria etapa, e o início da filha não os leva.                                                                              | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1534`: `RunInput childInput = new RunInput(input.workspaceId(), childRunId,`   |
| 09:09-118                                  | Campo opcional da atividade com expressão que não se calcula também para a etapa: todo problema de cálculo barra a saída.                                                                                                | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java:147`: `return Optional.of(ActivityFailures.invalidInput(values.problems()));`     |
| 09:09-078, 09:09-147                       | Entrada ou saída de subprocesso que não se calcula (uma lista, por exemplo) é omitida, e a execução segue. O aviso só aparece na simulação: o workflow não projeta esse efeito, e na execução real a falta é silenciosa. | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1462`: `* aberta, o marco sem coluna e os demais efeitos do interpretador não` |
| 09:09-009, 09:09-152, 09:09-159            | O servidor preserva um membro a mais do mapeamento ao gravar, e o painel o descarta ao ler o rascunho.                                                                                                                   | `apps/frontend/backoffice/src/app/(painel)/processos/model/draft-structures.ts:42`: `return { id: value.id, key: value.key, expression: value.expression };`                                     |

Também não há e2e do editor de entradas e saídas do subprocesso. A busca por "Dados de entrada", "Dados de saída", "Adicionar entrada" e "Adicionar saída" em `apps/frontend` só acha o teste de unidade `properties/data-flow-mappings.spec.tsx`.

## Pontos que a lista marca como "pede decisão"

Do lote (3):

- **09:09-004** `Definitions: linguagens padrão de estrutura de dados e de Expression`: A liberdade de substituir XML Schema e XPath convive com a seção 10.3.3, que define funções XPath (09-187 a 09-207), e com a importação de XML BPMN que traga XPath e XSD: decidir se a plataforma fica só com CEL e tipos próprios ou se também aceita XPath e XSD. Estado: atendido.
- **09:09-123** `OutputSet`: 09-123 e 09-128 dizem que um Event também produz um OutputSet, e 09-178 diz que Events não têm OutputSets: decidir se o evento tem OutputSet. Estado: parcial.
- **09:09-188** `XPath: acessibilidade`: Depende da decisão de 09-187: implementar XPath como segunda linguagem ou oferecer a mesma função em CEL. Estado: parcial.

De requisitos dos outros lotes, mas de que requisitos deste dependem (10):

- **09:09-045** `Property (quem pode conter)`: Permite Properties em Processes, mas 09-046 exige que estejam contidas num FlowElement (e Process não é um): decidir se o processo tem Properties. Toca: 09:09-008.
- **09:09-046** `Property`: Exige que Property esteja num FlowElement, mas 09-045 a permite também em Processes: decidir qual vale. Toca: 09:09-008.
- **09:09-067** `DataInput de Process de nível superior`: Proíbe o Data Input do processo como destino de associações, mas 09-180 o usa como destino das DataOutputAssociations do Start Event: decidir qual vale. Toca: 09:09-066, 09:09-068.
- **09:09-071** `DataInput.optional=true`: O texto diz que com optional=true a Activity não começa até o valor chegar, e optionalInputRefs (09-118) descreve entradas que podem estar unavailable no início: decidir qual semântica vale. Toca: 09:09-070, 09:09-118.
- **09:09-083** `DataOutput de Process de nível superior`: Proíbe o Data Output do processo como origem de associações, mas 09-181 o usa como origem das DataInputAssociations do End Event: decidir qual vale. Toca: 09:09-082.
- **09:09-084** `DataOutput de Activity ou Event`: O texto chama o Data Output de destino (target) de Data Associations, o contrário de 09-082 (as associações saem dele): decidir se a regra é sobre a origem (source). Toca: 09:09-082.
- **09:09-128** `OutputSet: quem escolhe o produzido`: Dá ao Event a escolha do OutputSet, mas 09-178 diz que Events não têm OutputSets: decidir se o evento tem OutputSet. Toca: 09:09-123.
- **09:09-174** `InputSet: momento da reavaliação`: O momento e a frequência da reavaliação estão fora do escopo da especificação: a plataforma precisa definir o gatilho. Toca: 07:07-212, 09:09-147, 09:09-173.
- **09:09-177** `ThrowEvent: sem espera`: Diz que o evento de lançamento nunca espera, mas 09-147 manda o Event esperar quando uma origem está unavailable: decidir qual vale. Toca: 09:09-147.
- **09:09-187** `XPath como linguagem de Expression`: 09-004 permite substituir o XPath por linguagem própria (a plataforma usa CEL, ADR 0019), mas esta seção define o XPath em detalhe: decidir se o XPath é implementado ou se as funções de 09-192 a 09-207 viram funções CEL equivalentes. Toca: 03:03-007, 03:03-010, 09:09-002, 09:09-157, 09:09-188.

## Perguntas em aberto que tocam o lote

Diretas:

- `perguntas-em-aberto.md:7`: Os DataOutput de um Process precisam estar completos em todo EndEvent? (dados-participantes-artefatos#9) [sem resposta no texto]. Toca: 09:09-053, 09:09-055, 09:09-062. A seção 10.3 não responde: as linhas 10510 a 10512 só dizem que o End Event usa os Data Outputs do processo como origem.
- `perguntas-em-aberto.md:30`: O SubProcess embutido enxerga os dados do processo pai diretamente, ou só pelas DataAssociations? (subprocessos-chamadas-transacoes#4) [sem resposta no texto]. Toca: 09:09-032, 09:09-033, 09:09-188, 11:11-135. O texto responde: as linhas 9850 a 9853 dão acesso aos Flow Elements irmãos e aos filhos deles, e no exemplo (linhas 9873 e 9874) a Task B, dentro do Sub-Process A, acessa o Data object 1 do processo.
- `perguntas-em-aberto.md:36`: A Message de uma SendTask precisa ser correlacionada com a de uma ReceiveTask ou evento de captura, e por qual chave? (tarefas-lacos-recursos#10) [sem resposta no texto]. Toca: 07:07-095, 07:07-096, 07:07-097, 07:07-098. Decisão da parte 1 (F5, #183, correlação por chave).
- `perguntas-em-aberto.md:43`: Que estruturas uma coleção de dados precisa suportar? (tarefas-lacos-recursos#57) [sem resposta no texto]. Toca: 03:03-060, 09:09-020, 09:09-078, 09:09-092. O texto não fixa estrutura (linhas 5107 e 5108); isCollection exige um tipo que seja coleção (linhas 5129 e 5130).
- `perguntas-em-aberto.md:94`: Qual é a linguagem padrão de expressão quando language não é declarado, e a plataforma pode declarar CEL por URI? (03-175) [resposta parcial]. Toca: 03:03-007, 03:03-010, 09:09-002, 09:09-004, 09:09-157. O padrão é o expressionLanguage de Definitions (linhas 4939 a 4941 e 10406 a 10407); sem ele, XPath (linha 9707), que o fornecedor pode trocar (linha 9708).
- `perguntas-em-aberto.md:130`: ioSpecification é obrigatória para quais tarefas, e como associações com transformação e atribuição são avaliadas? (07-272) [resposta parcial]. Toca: 07:07-014, 09:09-055, 09:09-153, 09:09-154, 09:09-184, 09:09-185. ioSpecification é [0..1] (linhas 7568 a 7570), só Tasks e CallableElements podem defini-la (linhas 9999 a 10002) e a ordem de transformation e assignment está nas linhas 10526 a 10539.
- `perguntas-em-aberto.md:131`: A saída precisa poder ser associada a um DataObject do processo? (07-273) [resposta parcial]. Toca: 07:07-018, 09:09-139, 09:09-164, 09:09-183. O texto responde que sim: o destino de uma DataOutputAssociation pode ser qualquer ItemAwareElement acessível, por exemplo um Data Object (linhas 10433 a 10436).

Tangenciais (outra parte decide):

- `perguntas-em-aberto.md:13`: As expressões de tempo podem depender dos dados da instância, e quando são avaliadas? (eventos-intermediarios-borda#3) [sem resposta no texto] (parte 4, tempo). Toca: 03:03-006. Depende de o temporizador aceitar expressão.
- `perguntas-em-aberto.md:22`: O que a especificação manda quando a avaliação de uma condição falha? (gateways-fluxos#39) [sem resposta no texto] (parte 7, gateways). Toca: 03:03-006. Hoje a decisão para numa pessoa (ADR 0019).
- `perguntas-em-aberto.md:29`: A especificação limita a profundidade de aninhamento de SubProcess? (subprocessos-chamadas-transacoes#3) [sem resposta no texto] (parte 11, subprocessos). Toca: 03:03-027. Limite atual de 5 níveis (ADR 0043).
- `perguntas-em-aberto.md:96`: Quando duas fichas chegam ao mesmo SubProcess, a especificação exige uma instância independente por ficha, com dados próprios? (08-270) [resposta parcial] (parte 11, subprocessos). Toca: 09:09-030, 11:11-135. Define quantas instâncias de Data Object existem por entrada no subprocesso.
- `perguntas-em-aberto.md:103`: O mapeamento de entrada da CallActivity é feito contra o InputOutputSpecification do processo chamado, e o que acontece quando falta uma entrada obrigatória? (08-286) [resposta parcial] (parte 12, chamada). Toca: 09:09-053, 09:09-055, 09:09-137. As linhas 10200 e 10201 mapeiam os dois lados sem DataAssociation explícita.
- `perguntas-em-aberto.md:121`: Que tipos de coleção loopDataInputRef precisa aceitar (itens estruturados, dados de saída de serviço)? (08-321) [resposta parcial] (parte 10, multi-instância). Toca: 03:03-060, 09:09-078. Usa a coleção que esta parte define.
- `perguntas-em-aberto.md:122`: A coleção de saída precisa ser uma só coleção de itens estruturados? Quando ela fica visível? (08-322) [resposta parcial] (parte 10, multi-instância). Toca: 09:09-092. Usa a coleção que esta parte define.
- `perguntas-em-aberto.md:123`: outputDataItem precisa ser um único dado nomeado? Pode ser estruturado? (08-324) [resposta parcial] (parte 10, multi-instância). Toca: 09:09-092. Usa o item que esta parte define.
- `perguntas-em-aberto.md:124`: Cada instância de subprocesso multi-instância tem escopo de dados próprio? (08-330) [resposta parcial] (parte 10, multi-instância). Toca: 09:09-030, 11:11-135. Usa o escopo que esta parte define.

## Conflitos e lacunas vistos na conferência

A lista não marca estes pontos como decisão:

- **Entradas e saídas no subprocesso embutido** (09:09-055). A especificação proíbe o subprocesso embutido de declarar Data Inputs e Data Outputs direto (linhas 10000 a 10002). A plataforma faz isso hoje (`packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:274`). Falta decidir o que acontece com os desenhos e com as versões publicadas que usem essas listas. A tabela de Activity também dá `ioSpecification` a toda atividade (07:07-014, linhas 7568 a 7570), inclusive ao subprocesso.
- **Acesso do subprocesso aos dados do pai** (09:09-032, 09:09-033). A pergunta da linha 30 está como sem resposta, mas o texto responde: o acesso é direto (linhas 9850 a 9853, com o exemplo nas linhas 9873 e 9874).
- **Destino de uma atribuição** (09:09-161, 09:09-185). `to` é uma expressão que aponta um elemento ou parte dele. O CEL calcula valores e não aponta um lugar para gravar. Falta decidir como escrever `to`.
- **Nenhum OutputSet disponível** (07:07-227). A especificação manda lançar uma exceção de execução (linha 20002). Na atividade automática, a plataforma abre um incidente; na tarefa de pessoa, recusa a conclusão, e a atividade nem termina. O texto não separa os dois casos.
- **Requisitos que não fecham só com esta parte.** 03:03-018 e 03:03-027 incluem Choreography Activities (parte 18), que a especificação proíbe dentro de um Process (linhas 5038 e 5039). Outros dependem de Message e Operation (parte 1) e de Global Tasks e processo chamado (parte 12). O campo `dependsOn` do JSON traz a parte de cada um.
- **Camadas que a lista não cita.** 27 requisitos precisam de camada que a lista omite, quase sempre painel e e2e, exigidos pela definição de fatia do plano e pela rule `frontend-delivery`. Estão em `layersNotInList`: 03:03-003, 07:07-014, 07:07-017, 07:07-018, 07:07-084, 07:07-085, 07:07-086, 07:07-095, 07:07-096, 07:07-098, 07:07-212, 07:07-226, 07:07-227, 09:09-030, 09:09-031, 09:09-032, 09:09-033, 09:09-141, 09:09-144, 09:09-146, 09:09-147, 09:09-151, 09:09-173, 09:09-184, 09:09-185, 09:09-186, 09:09-188.

## O que a plataforma tem hoje para o lote

### Catálogo e modelo (`packages/process-graph`)

- O processo é nós, ligações e raias, sem dado nem expressão declarados: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java:18`: `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`
- São 20 tipos de nó, em quatro categorias (eventos, atividades, desvios e notas), nenhuma de dados: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeCategory.java:4`: `public enum NodeCategory {`
- Um dado calculado é id, chave e expressão: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/DataMapping.java:9`: `public record DataMapping(String id, String key, String expression) {`
- Entrada por expressão na tarefa automatizada: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:169`: `CONNECTION_ID, REQUIRED, INPUT_MAPPINGS, CONDITIONAL, SYSTEM,`
- e no envio de mensagem: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:179`: `CONNECTION_ID, REQUIRED, INPUT_MAPPINGS, CONDITIONAL, RECIPIENT,`
- Entradas e saídas no subprocesso: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:274`: `OPTIONAL, OUTPUTS, OPTIONAL, DATA_INPUTS, OPTIONAL, DATA_OUTPUTS,`
- Os campos do formulário têm nove tipos, com lista, grupo e arquivo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/StepField.java:40`: `public static final Set<String> TYPES = Set.of(TEXT, "long-text",`
- A atividade do catálogo tem campos de entrada e de saída, só escalares: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityType.java:22`: `List<ActivityField> input, List<ActivityField> output) {`
- Os tempos são valores fixos: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:55`: `DURATION("duration", FieldType.DURATION, "Duração", "duração"),`

### Validação (`apps/backend/process/core`)

- Confere a escrita da expressão e se o dado lido existe: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ExpressionFinding.java:90`: `return error("não existe bloco com a chave \"" + stepKey + "\"");`
- Avisa quando o bloco lido pode não ter rodado antes: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ExpressionFinding.java:99`: `"o bloco " + step.get().name() + " pode não ter rodado antes"));`
- Recusa `entrada` fora de subprocesso: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ExpressionFinding.java:69`: `return error("\"" + INPUT + "\" só existe dentro de um subprocesso");`
- Recusa campo obrigatório da atividade sem expressão: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityRules.java:148`: `if (field.required() && !written.contains(field.name())) {`
- Não confere tipo de resultado: `packages/process-cel/src/main/java/dev/processplatform/process/cel/CelExpressionEngine.java:40`: `* no adaptador do painel, e {@link #check} só confere a escrita.`

### Interpretador (`packages/process-graph` e `packages/process-cel`)

- Cada etapa guarda o que produziu, no próprio endereço: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunStepData.java:23`: `public record RunStepData(Map<String, Object> values, String exit,`
- A expressão enxerga as etapas do nível e as entradas do subprocesso dono: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunExpressions.java:52`: `static Scope scopeOf(RunLevel level, String scope,`
- Entradas do subprocesso calculadas no começo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRules.java:80`: `static void enterWithInputs(RunFlow flow, RunPlace place) {`
- e saídas calculadas no fim: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRules.java:97`: `static void leaveWithOutputs(RunFlow flow, RunPlace place) {`
- Mapeamento só aceita texto, número ou verdadeiro/falso: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunExpressions.java:22`: `static final String NOT_A_VALUE = "A expressão precisa resultar em texto, "`
- Lista só no valor inicial de campo de lista e na origem do Para cada: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunOpenSteps.java:123`: `? RunExpressions.items(expressions, field.initial(), scope)`
- Dado de dentro do subprocesso só é apagado quando ele começa de novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunFlow.java:91`: `data.keySet().removeIf(ref -> RunRefs.isWithin(ref, scope));`
- A linguagem é CEL, atrás da porta `ExpressionEngine`: `packages/process-cel/src/main/java/dev/processplatform/process/cel/CelExpressionEngine.java:42`: `public class CelExpressionEngine implements ExpressionEngine {`

### Worker e execução (`apps/backend/run`, `apps/backend/activity-worker`)

- A entrada da atividade é calculada antes de agendar: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1585`: `ActivityInput values = interpreter.activityInput(plan, state,`
- Entrada que não se calcula para a etapa num incidente: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1589`: `return activityRefused(step, refusal.get());`
- Saída que não serve também abre incidente: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1645`: `ActivityFailures.invalidOutput(refused.message()), cause);`
- O worker Go confere a entrada pelo esquema da atividade: `apps/backend/activity-worker/internal/core/runner.go:128`: `if fields := activity.Input.Validate(request.Input); len(fields) > 0 {`
- A execução começa sem dado de entrada do processo: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunInput.java:26`: `public record RunInput(String workspaceId, String runId, String processId,`
- O sinal só traz o nome do evento: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/Signal.java:11`: `public record Signal(IdempotencyKey id, ActivationId activation,`

### Serviços e contratos

- O resumo da versão grava id, chave e expressão do mapeamento: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java:228`: `private static String mapping(DataMapping mapping) {`
- O documento do processo é um objeto aberto no OpenAPI: `apps/backend/process/openapi/openapi.yaml:542`: `JsonObject:`
- O `run` devolve os dados por etapa: `apps/backend/run/openapi/openapi.yaml:626`: `RunStepData:`
- A entrada do e-mail é um JSON Schema: `packages/contracts/activities/email.send.v1.json:36`: `"required": ["to", "subject", "body"]`
- A entrada externa de sinal recusa conteúdo: `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundPayload.java:40`: `private static final Set<String> SIGNAL_FIELDS = Set.of(RUN_ID_FIELD,`

### Painel (`apps/frontend/backoffice`)

- As categorias da biblioteca não têm dados: `apps/frontend/backoffice/src/app/(painel)/processos/model/blocks.ts:259`: `export type BlockCategory = 'events' \| 'activities' \| 'gateways' \| 'notes';`
- Só há um tipo de conexão no canvas: `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:58`: `export const edgeTypes = { process: ProcessEdgeView };`
- Editor de entradas e saídas do subprocesso: `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-properties.tsx:167`: `list="dataInputs"`
- Uma expressão por campo da atividade: `apps/frontend/backoffice/src/app/(painel)/processos/properties/activity-inputs-editor.tsx:15`: `const PLACEHOLDER = 'etapas.<bloco>.<campo>';`
- Texto livre só na condição do ramo que uma pessoa decide: `apps/frontend/backoffice/src/app/(painel)/processos/properties/branch-editor.tsx:163`: `placeholder="Condição, por exemplo: valor acima do limite"`
- Lista "Dados disponíveis" para escrever a expressão: `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-properties.tsx:183`: `<AvailableData steps={available} inputs={inputs} onPick={pinKeys} />`

### E2E e suíte de conformidade

- Condição, valor inicial e dados do cartão: `apps/frontend/backoffice-e2e/src/process-data-flow.spec.ts:195`: `test.describe('Dados entre etapas', () => {`
- Expressões da entrada da atividade: `apps/frontend/backoffice-e2e/src/process-activities.spec.ts:89`: `test('escolhe a requisição HTTP e a conexão, escreve as expressões obrigatórias, vê o resultado e salva o rascunho', async ({`
- Três casos deste lote na suíte, em `DataCases.java`: `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:43`: `"A mensagem é montada com os dados das etapas anteriores",`

## O que não foi conferido

- Nada foi executado: a tarefa proíbe build, testes e Floci. O comportamento descrito vem da leitura do código e dos testes que já existem. O resultado da suíte de conformidade não foi conferido.
- As figuras da especificação (10.50 a 10.68) não estão no texto extraído. As formas e os marcadores citados vêm da prosa, e não do desenho.
- A especificação 2.0.2 (formal/2013-12-09) não foi obtida (P13-06 do plano). Uma correção dela pode mudar algum dos textos ambíguos.
- As versões publicadas nos ambientes não foram consultadas. Não sei quantas usam entradas e saídas no subprocesso embutido.
- A espera e a reavaliação quando a origem fica disponível (09:09-147 e 09:09-173) não têm código a conferir: só foi confirmado que hoje a etapa para num incidente.
- Os requisitos dos lotes 1 e 2 não foram conferidos aqui. As decisões deles que tocam este lote foram lidas na lista.
