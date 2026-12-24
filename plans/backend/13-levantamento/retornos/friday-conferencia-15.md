# Conferência da parte 15: Processo, raias e instâncias (#170)

Entrega 13. Código conferido: `main` em `8adf06af9`, 24/12/2026. Lista de base: `13-requisitos/processo-raias-instancias.md` (levantamento em `b1bde5205`). Detalhe por requisito, com o que falta por camada e as citações: `conferencia-15/conferencia.json`.

## Contagem

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 12           | 12          |
| parcial  | 34           | 34          |
| ausente  | 47           | 47          |
| total    | 93           | 93          |

Os ids do JSON são exatamente os 93 da lista (conferido por script). 444 citações de código conferidas com o `check_citations.py`, nenhuma divergente. As 293 citações do levantamento continuam batendo na `main`.

## O que mudou desde o levantamento

**Nenhum requisito mudou de estado.** Depois do levantamento entraram, em código, a suíte de conformidade (só testes), a trava de escopo e os achados do Escoteiro (arranjo automático e normalização de texto); o modelo de raias e de processo não mudou.

Citações que mudaram (a suíte de conformidade passou a provar três requisitos):

| Requisito | Antes    | Depois   | Motivo                               | Citação                                                                                                                                                                          |
| --------- | -------- | -------- | ------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-160 | atendido | atendido | Ganhou caso na suíte de conformidade | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:49`: `"O nome da raia vira o papel da etapa que não declara um",`          |
| 04:04-180 | atendido | atendido | Ganhou caso na suíte de conformidade | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:52`: `"O mesmo plano serve a várias instâncias, todas pelos passos dele",` |
| 04:04-181 | atendido | atendido | Ganhou caso na suíte de conformidade | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:55`: `"A instância não conclui uma etapa fora da ordem do modelo",`        |

Achados que o levantamento não trazia (acrescentados ao que falta, sem mudar estado):

| Requisito             | Achado                                                                        | Citação                                                                                                                                                                                                   |
| --------------------- | ----------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-170             | O editor não tem ação de remover raia                                         | `apps/frontend/backoffice/src/app/(painel)/processos/properties/lanes-editor.tsx:90`: `* Raias por papel responsável: criar, renomear, mudar a ordem e a largura; o canvas as mostra como colunas, nessa` |
| 04:04-172 e 04:04-160 | Na execução real, o papel derivado da raia não atribui a tarefa               | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/EffectViews.java:56`: `assigneeOf(open.assignee(), cardAssignee),`                                               |
| 04:04-179             | Nada no servidor confere o `laneId` dos nós; o evento preso nunca recebe raia | `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:386`: `if (!band \|\| !node \|\| node.parentId) {`                                                                                 |
| 03:03-030             | O nível interno é compilado com as raias do processo principal                | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java:314`: `return compileLevel(new Level(process, level.lanes(), level.published(),`                    |

Ressalvas em atendidos: 01:01-054 vale só para o nível raiz (o resto é cobrado em 04:04-179), e 04:04-168 é atendido por vacuidade, porque não há LaneSet.

## Pontos que a lista marca como `pede decisão` (10)

- **03:03-022** `FlowElement.auditing` (ausente, linha 5003): FlowElement declara o atributo, mas a própria descrição diz que ele só pode ser definido para um Process, que não é FlowElement (é FlowElementsContainer e CallableElement). Precisa de decisão: oferecer no processo (recomendado) ou também em cada elemento, como o XSD tFlowElement permite.
- **03:03-023** `FlowElement.monitoring` (ausente, linha 5006): FlowElement declara o atributo, mas a própria descrição diz que ele só pode ser definido para um Process, que não é FlowElement (é FlowElementsContainer e CallableElement). Precisa de decisão: oferecer no processo (recomendado) ou também em cada elemento, como o XSD tFlowElement permite.
- **04:04-128** `Process.isExecutable` (ausente, linha 7359): A Tabela não dá padrão para isExecutable, mas as regras de isImmediate falam de processo que "assume" false ou true. Decidir o padrão dos processos da plataforma. Recomendação: publicado sem o atributo assume true (é o comportamento de hoje).
- **04:04-132** `Process público não pode ser executável` (ausente, linha 7372): O texto diz "The value MAY not be true", que pode ser lido como proibição ou como permissão de não ser. Recomendação: tratar como proibição.
- **04:04-173** `Lanes de um LaneSet: partition element do mesmo tipo` (ausente, linha 14178): O texto diz que todas as raias de um LaneSet MUST definir partition element do mesmo tipo, mas partitionElement é [0..1] e a Lane "pode" defini-lo. Decidir se raia sem partition element é aceita. Recomendação: exigir mesmo tipo só entre as raias que o definem e recusar mistura de raias com e sem.
- **04:04-176** `Lane.partitionElement` (ausente, linha 14191): A Tabela 10.135 dá a mesma descrição para partitionElement e partitionElementRef. Decidir se a plataforma implementa os dois (um contido no documento, outro por referência) ou um só. Recomendação: os dois, um por valor e outro por id.
- **04:04-177** `Lane.partitionElementRef` (ausente, linha 14194): A Tabela 10.135 dá a mesma descrição para partitionElement e partitionElementRef. Decidir se a plataforma implementa os dois (um contido no documento, outro por referência) ou um só. Recomendação: os dois, um por valor e outro por id.
- **04:04-203** `Auditing: atributos fora do escopo da especificação` (ausente, linha 14301): A especificação deixa fora do escopo os atributos e a semântica; sem uma definição do mantenedor não há o que implementar. Decidir o conjunto de atributos de auditoria da plataforma.
- **04:04-206** `Monitoring: atributos fora do escopo da especificação` (ausente, linha 14313): A especificação deixa fora do escopo os atributos e a semântica; sem uma definição do mantenedor não há o que implementar. Decidir o conjunto de atributos de monitoramento da plataforma.
- **01:01-569** `Lane` (parcial, linha 2600): A definição difere: aqui a Lane é subpartição do Process (às vezes dentro de um Pool), e a Table 7.2 a define como subpartição de um Pool.

## Perguntas em aberto que tocam a parte

Diretas:

- `perguntas-em-aberto.md:31`: Um SubProcess pode ter LaneSet próprio, e ele muda quem executa as atividades de dentro? (subprocessos-chamadas-transacoes#5) [sem resposta no texto]. Toca: 01:01-050, 03:03-030, 04:04-089, 04:04-156, 04:04-169, 04:04-170, 04:04-179.

Tangenciais (decididas em outra parte, mas tocam requisito desta):

- `perguntas-em-aberto.md:9`: Um StartEvent de mensagem cria uma instância nova para cada mensagem, mesmo com instância já ativa? (dados-participantes-artefatos#50) [sem resposta no texto; a parte 3 decide]. Toca: 04:04-180.
- `perguntas-em-aberto.md:47`: Num Collaboration com mais de um Participant executável, cada um é uma instância independente? (04-208) [resposta parcial; a parte 16 decide]. Toca: 04:04-180.
- `perguntas-em-aberto.md:96`: Quando duas fichas chegam ao mesmo SubProcess, a especificação exige uma instância independente por ficha, com dados próprios? (08-270) [resposta parcial; a parte 11 decide]. Toca: 11:11-132.
- `perguntas-em-aberto.md:124`: Cada instância de subprocesso multi-instância tem escopo de dados próprio? (08-330) [resposta parcial; a parte 10 decide]. Toca: 11:11-132, 11:11-134.
- `perguntas-em-aberto.md:129`: Recursos do nível do processo são herdados pelas atividades? (08-331) [resposta parcial; a parte 9 decide]. Toca: 04:04-124.

## Conflitos e lacunas vistos na conferência

- **Auditing e Monitoring: onde o gancho vale.** 03:03-022 e 03:03-023 dizem que só o Process pode tê-los (linhas 5003 a 5007 da especificação) e pedem recusar fora dele. 04:04-202 e 04:04-205 pedem os dois em todos os FlowElements e no Process (10.9 e 10.10, linhas 14301 e 14313), e o XSD `tFlowElement` (linhas 5490 a 5497) também os põe em cada elemento. Os dois pares de requisitos não podem ficar atendidos do jeito que a lista os escreve. A lista só marca `pede decisão` no par 03:03-022/023.
- **Nome de raia único.** A validação recusa duas raias com o mesmo nome (`LaneRules`), e o nome da raia vira o papel. Com sub-raias, matriz e vários LaneSets (04:04-161, 162 e 165), nomes repetidos em ramos ou conjuntos diferentes passam a ser possíveis, e `Node.laneId` guarda uma raia só. Nenhuma fonte diz como o papel sai nesse caso.
- **Raia e atribuição da tarefa.** Na execução real, a raia não atribui a tarefa (ver o mapa). A especificação não dá semântica à raia (04:04-160), então isso não muda estado nenhum, mas o texto da tela pede uma raia por papel responsável. Vale confirmar no desenho da parte o que o mantenedor espera.

## O que a plataforma tem hoje para a parte

### Catálogo e modelo (`packages/process-graph`)

- A raia é só id e nome.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Lane.java:9`: `public record Lane(String id, String name) {`
- O desenho tem nós, ligações e uma lista única de raias.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java:18`: `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`
- O canvas de subprocesso não tem raias.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java:10`: `* subprocesso é outro, sem raias, guardado no nó dele.`
- A pertença à raia é gravada no nó (`laneId`).
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Node.java:13`: `public record Node(String id, NodeKind kind, String label, String laneId,`
- Os campos de nó não incluem auditoria, monitoramento, categoria nem atributo de processo.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:15`: `public enum NodeField {`

### Documento (`packages/process-document`)

- Documento na versão 2; o leitor lê `version`, `lanes` e `graph`.
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:32`: `static final int VERSION = 2;`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:45`: `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:47`: `return level(graphPath.object(document.get("graph")), graphPath)`
- Da raia, só `id` e `name` entram no modelo.
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:74`: `lanes.add(new Lane(at.member("id").text(lane.get("id")),`

### Validação (`apps/backend/process/core`)

- Raia sem nome ou com nome repetido é erro.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/LaneRules.java:20`: `static List<ValidationIssue> of(List<Lane> lanes) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/LaneRules.java:31`: `issues.add(ValidationIssue.ofLane("duplicate-lane", lane.id(),`
- Atividade sem entrada e processo sem Início são erros.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/NodeRules.java:73`: `if (node.type().input() != InputLimit.NONE && incoming.isEmpty()) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/NodeRules.java:74`: `issues.add(ValidationIssue.ofNode("no-input", node.id(),`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java:128`: `return List.of(ValidationIssue.ofProcess("missing-start",`
- As raias entram no grafo canônico (hash). Nada confere que o `laneId` de um nó existe.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java:47`: `members.put("lanes", array(lanes(graph.lanes())));`

### Interpretador (`packages/process-graph` e `process-cel`)

- O papel da etapa é o campo Papel ou, sem ele, o nome da raia.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java:113`: `/** O papel do nó ou, sem ele, o nome da raia em que o nó está. */`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java:120`: `if (lane.id().equals(node.laneId())) {`
- O nível interno recebe as raias do processo principal, inclusive quando é a versão chamada percorrida por dentro (a simulação compila assim), e as raias dessa versão não são usadas nesse caminho.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java:314`: `return compileLevel(new Level(process, level.lanes(), level.published(),`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/Simulation.java:70`: `RunLevel plan = RunLevel.of(graph, published, semantics, activities);`
- A execução começa com uma única ficha no Início.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Interpreter.java:27`: `RunPlace start = RunPlace.in(plan, null, plan.startId());`
- As expressões só enxergam `etapas` e `entrada` (e `formulario` nas regras de campo).
  - `packages/process-cel/src/main/java/dev/processplatform/process/cel/CelExpressionEngine.java:79`: `: List.of(STEPS_ROOT, INPUT_ROOT);`
- O escopo é o endereço do subprocesso, e uma passagem nova apaga os dados da anterior.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRefs.java:22`: `return scope == null ? id : scope + SEPARATOR + id;`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRules.java:84`: `flow.forgetWithin(place.ref());`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunToken.java:18`: `/** Marca o subprocesso em andamento; só recebe exceção. */`

### Worker e execução (`apps/backend/run`)

- O plano sai do mesmo compilador, com ou sem execução filha.
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunDocuments.java:55`: `static RunLevel planOf(VersionDocuments documents, boolean childRuns) {`
- A tarefa real é atribuída pelo campo Responsável e pelo responsável do cartão; o texto do papel (e portanto o nome da raia) não vai na abertura da etapa.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:26`: `ASSIGNEE("assignee", FieldType.ASSIGNEE, "Responsável", "responsável"),`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/EffectViews.java:56`: `assigneeOf(open.assignee(), cardAssignee),`
- O papel derivado aparece na etapa aberta do interpretador, devolvida pela simulação.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunOpenSteps.java:78`: `step.boundaries(), step.formFields(), initial, step.role(),`
  - `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationOpenStepResponse.java:121`: `SimulationValues.values(step.initialValues()), step.role(),`

### Serviços

- A definição do processo não tem tipo, marca de executável, `isClosed`, `supports`, auditoria nem monitoramento.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessDefinition.java:24`: `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessDefinition.java:25`: `String name, String description, boolean archived, long draftRevision,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessDefinition.java:26`: `int latestVersion, Revision revision) {`
- A versão guarda o grafo e os metadados de publicação.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessVersion.java:15`: `public record ProcessVersion(int number, Graph graph, GraphHash hash,`
- A execução tem ciclo próprio.
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ProcessRun.java:78`: `public record ProcessRun(RunId id, WorkspaceId workspace, CardId card,`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/Lifecycle.java:8`: `ACTIVE("active"),`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/Lifecycle.java:11`: `CLOSED("closed");`
- Há envios fora do desenho (webhooks de saída).
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WebhookEvent.java:13`: `TASK_DECIDED("task.decided", 1),`
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WebhookEvent.java:14`: `RUN_CLOSED("run.closed", 1);`

### Contratos (OpenAPI)

- Criar e alterar processo só aceitam nome e descrição (e o documento, na criação).
  - `apps/backend/process/openapi/openapi.yaml:194`: `CreateProcessRequest:`
  - `apps/backend/process/openapi/openapi.yaml:82`: `ChangeProcessRequest:`
- O documento é um objeto aberto.
  - `apps/backend/process/openapi/openapi.yaml:263`: `DocumentRequest:`
- A raia só é tipada na comparação de revisões.
  - `apps/backend/process/openapi/openapi.yaml:108`: `$ref: "#/components/schemas/GroupLaneEntry"`
  - `apps/backend/process/openapi/openapi.yaml:545`: `LaneEntry:`
- Não há rota que crie atividade fora do desenho: há sinal para uma espera modelada e leitura de tarefas.
  - `apps/backend/run/openapi/openapi.yaml:1722`: `/v1/workspaces/{workspaceId}/runs/{runId}/signals:`
  - `apps/backend/task/openapi/openapi.yaml:602`: `/v1/workspaces/{workspaceId}/tasks:`

### Painel (`apps/frontend/backoffice`)

- A raia do painel tem id, nome e largura (a largura é apresentação).
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:6`: `export interface Lane {`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:5`: `/** Coluna de um papel responsável; as raias ficam lado a lado a partir de x = 0, na ordem da lista. */`
- A tela cria, renomeia, ordena e redimensiona. Não há ação de remover raia.
  - `apps/frontend/backoffice/src/app/(painel)/processos/properties/lanes-editor.tsx:90`: `* Raias por papel responsável: criar, renomear, mudar a ordem e a largura; o canvas as mostra como colunas, nessa`
  - `apps/frontend/backoffice/src/app/(painel)/processos/properties/lanes-editor.tsx:157`: `onClick={commands.addLane}`
- Renomear ou atribuir a raia grava o nome dela como papel de Tarefa humana e Aprovação.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:111`: `/** Renomeia a raia e atualiza o papel das Tarefas humanas e das Aprovações dentro dela. */`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:100`: `? { ...node.data, laneId: lane.id, role: lane.name }`
- Raias só no nível raiz.
  - `apps/frontend/backoffice/src/app/(painel)/processos/process-editor.tsx:231`: `lanes={editor.path.length === 0 ? editor.lanes : []}`
  - `apps/frontend/backoffice/src/app/(painel)/processos/use-document-history.ts:94`: `path.length === 0`
- O evento preso a uma atividade não recebe raia.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:386`: `if (!band || !node || node.parentId) {`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:417`: `const moved = nodeIds.includes(node.id) && !node.parentId;`
- No canvas e no diagrama da execução, colunas verticais de 8000 px com bordas laterais e nome sobre uma linha.
  - `apps/frontend/backoffice/src/app/(painel)/processos/lanes-layer.tsx:13`: `const LANE_DEPTH = 8000;`
  - `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-canvas.tsx:150`: `<LanesLayer lanes={lanes} onResizeLane={onResizeLane} />`
  - `apps/frontend/backoffice/src/scss/_custom.scss:557`: `border-right: 1px solid var(--cui-border-color);`
  - `apps/frontend/backoffice/src/scss/_custom.scss:558`: `border-left: 1px solid var(--cui-border-color);`
  - `apps/frontend/backoffice/src/scss/_custom.scss:565`: `border-bottom: 1px solid var(--cui-border-color);`
- Do processo, a tela só edita nome e descrição.
  - `apps/frontend/backoffice/src/app/(painel)/processos/process-text-dialogs.tsx:67`: `label="Nome do processo"`
  - `apps/frontend/backoffice/src/app/(painel)/processos/process-text-dialogs.tsx:113`: `label="Descrição do processo"`

### E2E e suíte de conformidade

- E2E de raia: mover tarefa entre raias e mudar a largura.
  - `apps/frontend/backoffice-e2e/src/process-editor-operations.spec.ts:30`: `test('move a tarefa para outra raia e desfaz', async ({ page }) => {`
  - `apps/frontend/backoffice-e2e/src/process-editor.spec.ts:42`: `.getByRole('separator', { name: 'Largura da raia Raia 1' })`
- Conformidade: casos para 04:04-160 (dois), 04:04-180 e 04:04-181.
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:46`: `"A raia não muda o caminho da execução",`
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:49`: `"O nome da raia vira o papel da etapa que não declara um",`
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:52`: `"O mesmo plano serve a várias instâncias, todas pelos passos dele",`
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:55`: `"A instância não conclui uma etapa fora da ordem do modelo",`

## O que não foi conferido

- Nada foi executado: nenhum teste, build, simulação, Floci ou tela no navegador. Todo estado vem da leitura do código da `main` no commit 8adf06af9.
- O trabalho em andamento da sessão jarvis (`.claude/worktrees/`) não foi lido. A parte 1 pode mudar o documento, o catálogo e os contratos antes de a parte 15 começar.
- Texto da especificação: reli os trechos de conformidade (2.1 e Tabela 2.1), das definições de Lane, dos atributos de Process, de Scope, de 10.7 a 10.10 e do XSD `tFlowElement`. Não reli as linhas 2519, 4894, 4987, 5026, 5043, 5410, 6224, 7299 a 7350, 7434 a 7480, 7616, 10946, 14205 a 14235 e 19914; para elas vale a conferência por script das citações do levantamento (274 citações dos 93 requisitos, nenhuma divergente).
- As diferenças entre a especificação 2.0 (formal/2011-01-03) e a 2.0.2 (formal/2013-12-09) não foram conferidas.
- `backoffice-bff`: não conferi se os atributos novos pedem rota nova no BFF; nenhuma linha da lista o cita como camada.
- A ausência foi provada por busca textual nos arquivos versionados de `apps`, `packages`, `infra` e `tools` (sem Markdown e sem o índice da suíte) e pela leitura dos pontos citados; uma implementação com nome sem relação com o termo da especificação escaparia da busca textual.
- Serena não foi usado: não havia projeto ativo, e não ativei um na instância compartilhada. A leitura foi por arquivo e por `git grep`.
