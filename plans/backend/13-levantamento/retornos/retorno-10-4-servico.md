# Retorno: fatias 10.4, 10.5 e 10.7 (parte de serviço)

## Contrato para o painel

### O campo `repetition` do desenho

Vale na tarefa humana (`human-task`) e na aprovação (`approval`), opcional, na semântica 4 em diante. Ausente, a etapa abre uma vez, como hoje.

```json
{
  "repetition": {
    "mode": "parallel",
    "maxConcurrency": 3,
    "source": { "kind": "list", "expression": "etapas.cotacao.fornecedores" },
    "completionCondition": "size(etapas.diretoria.saida.filter(s, s == \"Aprovado\")) >= 2"
  }
}
```

| Campo                 | Valor                                                                                                 |
| --------------------- | ----------------------------------------------------------------------------------------------------- |
| `mode`                | `sequential` ou `parallel`                                                                            |
| `maxConcurrency`      | inteiro de 1 a 100; só vale no `parallel`; ausente é "todas de uma vez" (até 100)                     |
| `source.kind`         | `list`, `count` ou `candidates`                                                                       |
| `source.expression`   | obrigatória em `list` (devolve lista) e `count` (devolve inteiro de 0 a 100); ausente em `candidates` |
| `completionCondition` | expressão que devolve verdadeiro ou falso; ausente é "espera todas"                                   |

- **Catálogo** (`GET .../node-types`): o campo entra por último em `human-task` e `approval`, como `{ "name": "repetition", "type": "repetition", "required": false, "requirement": "optional" }`, e a versão sobe para 10 (11 depois da junção com a GH-185, que também usa a 10).
- **Saídas**: a etapa que se repete tem uma saída só, `out`. As portas `approved`, `rejected` e `expired` somem quando `repetition` está preenchido.
- **Expressões**: a origem vê as etapas anteriores e a entrada, sem `repeticao`. A condição de conclusão vê `repeticao` e, só ela, as listas parciais da própria etapa. As expressões da etapa (valor inicial, assunto, prioridade) veem `repeticao`.
- **Raiz `repeticao`** na etapa que se repete: `item` (só na origem `list`), `numero`, `total`, `ativas`, `concluidas` e `terminadas`. No "Para cada" ela continua sem `terminadas`.
- **Dados para as etapas seguintes**: `etapas.<chave>.<campo>` e `.parecer` nas duas etapas, e `.saida` só na aprovação. São listas, uma posição por instância, com o tamanho do total previsto. Instância terminada, pulada, não aberta ou sem valor deixa a posição vazia (nula).
- **`saida` guarda o NOME da saída** (`"Aprovado"` ou `"Rejeitado"`), como já acontece na aprovação que não se repete.
- **Limite conhecido, para o texto da tela**: com a origem `count` e um papel como candidato, a mesma pessoa pode assumir mais de uma instância. "Cada diretor uma vez" se faz com a origem `candidates`.

### Problemas da validação (todos com `field: repetition`)

| Código                                | Quando                                                                                        |
| ------------------------------------- | --------------------------------------------------------------------------------------------- |
| `invalid-repetition`                  | modo ou origem desconhecidos                                                                  |
| `invalid-repetition-concurrency`      | o número ao mesmo tempo não é inteiro de 1 a 100                                              |
| `empty-repetition-source`             | `list` ou `count` sem expressão                                                               |
| `repetition-without-candidates`       | origem `candidates` sem candidatos na tarefa                                                  |
| `repetition-with-computed-candidates` | origem `candidates` com candidato calculado                                                   |
| `repetition-exits-connected`          | sobrou ligação das saídas Aprovado e Rejeitado, ou da saída do prazo; o texto diz o que fazer |
| `repetition-source-expression`        | a expressão da origem não serve                                                               |
| `repetition-condition-expression`     | a condição de conclusão não serve                                                             |

Além deles, o campo de lista ou de grupo é recusado na etapa que se repete, com o código `for-each-list-field` que o "Para cada" já usa (`field` é `fields`, com o id do campo em `itemId`).

O texto das saídas ligadas: "a aprovação que se repete tem uma saída só; desligue as saídas Aprovado e Rejeitado e decida depois dela, numa Decisão exclusiva que lê a lista dos pareceres em etapas.<bloco>.saida."

### Simulação

- Problemas novos: `repetition-input` (a origem parou a etapa) e `repetition-condition` (a condição não se calculou e valeu falso).
- Efeitos novos (`type`): `repetition-started` (`step`, `name`, `mode`, `instances`), `repetition-ended` (`step`, `name`, `mode`, `created`, `completed`, `terminated`, `ending`), `repetition-problem` (`step`, `name`, `expression`, `message`) e `repetition-stopped` (`step`, `name`, `token`, `message`).
- A etapa aberta ganha `repetition` (abaixo), ou `null`.

### A instância na tarefa e na etapa aberta

O mesmo objeto, opcional, na etapa aberta da simulação, em `activations[]` e no incidente do `run`, na mensagem `task.dispatched.v1` (`body.repetition`) e na tarefa:

```json
{
  "repetition": {
    "mode": "parallel",
    "loopCounter": 2,
    "instancesToGenerate": 3,
    "item": "Fornecedor B"
  }
}
```

`loopCounter` começa em 1. `item` só existe na origem `list`: um texto, um número ou a linha de um grupo (objeto). O campo `item` que já existe continua sendo só do "Para cada". A aprovação que se repete ainda se responde com `approved` ou `rejected`, como hoje.

### Execução

- Motivo novo de retirada de tarefa e de incidente (`task.withdrawn.v1`, `run.incident-withdrawn`): `completion_condition`.
- Causa nova de incidente: `repetition-input`, com `detail.code` `repetition_input_error`. Ação que resolve: `retry`, que calcula a origem de novo.
- Num incidente de uma instância: `skip` não leva `exit` (não há caminho a escolher); `confirm` da aprovação leva.
- Migração de versão com uma etapa que se repete em curso: bloqueio `repetition_in_progress`, "Uma etapa que se repete está em curso. Conclua as instâncias dela antes de migrar."
- Fatos novos da linha do tempo:
  - `run.repetition-started.v1`: `step`, `stepName`, `mode`, `instancesToGenerate` (sai também com zero);
  - `run.repetition-ended.v1`: `step`, `stepName`, `mode`, `created`, `completed`, `terminated`, `ending` (`all_instances`, `completion_condition`, `interrupted` ou `path_ended`);
  - `run.repetition-problem.v1`: `step`, `stepName`, `expression`, `message` (uma vez por repetição).

## Situação

**Código e testes escritos em todas as camadas; NADA foi compilado nem testado** (proibido no pedido). A conferência foi por leitura e por scripts (imports, aridade dos records, visibilidade, `switch` exaustivo, JSON). A primeira compilação é sua.

Três arquivos, nesta ordem de aplicação, todos em `tmp/friday-13/pacote-165/`:

1. `repeticao-servico.patch`: a entrega (123 arquivos, 50 novos). Base `8507b58a`.
2. `fora-da-lista-10-4.patch`: o que ficou fora da minha lista. **Sem ele o `process` não compila** (o `switch` de `SimulationEffectResponse` não tem `default`).
3. `cel-posicao-vazia-10-4.patch`: a correção do `CelExpressionEngine`, arquivo seu. **Sem ele, "dois de três aprovam" não funciona** (seção "Leia antes de juntar").

## Leia antes de juntar

1. **A CEL não percorre lista com posição vazia.** Na `dev.cel:runtime:0.13.1`, `filter`, `exists` e `all` sobre uma lista com `null` do Java lançam `NullPointerException` (`DefaultInterpreter.IntermediateResult.create(null)`, um `AutoValue`), que ela mesma embrulha em `CelEvaluationException`, e a expressão vira "não se calculou". Conferido na fonte da biblioteca, sem executar. A lista parcial sempre tem posição vazia, então a condição `size(etapas.diretoria.saida.filter(s, s == "Aprovado")) >= 2` valeria falso para sempre, e o gateway depois da etapa também falharia. O "Para cada" com posição vazia já tem hoje o mesmo problema. **Os testes do patch principal não acusam isso**: as condições deles só leem `repeticao.concluidas` ou usam o motor de mentira. O teste que acusa está no patch 3 (`twoApprovalsOfThreeAreEnough`, no worker, e `theListWithAnEmptyPositionIsReadPositionByPosition`, no `process-cel`).
2. **A história de replay nova não foi gravada**, porque só se grava executando (seção "O que não foi testado").
3. **Ordem de implantação** (seção própria): o `task` antes do `run-worker`, e o `process` por último entre os serviços.

## Ordem de implantação

1. `packages/contracts` e o **`task`** (API e consumidor): passam a aceitar o motivo `completion_condition` e o `body.repetition`.
2. **`run-worker`**: passa a mandar os dois e a interpretar a repetição.
3. **`run`** (API): lê os fatos, a causa de incidente e a instância.
4. **`process`**: só então uma versão com `repetition` pode ser publicada.
5. Painel.

O marcador `bpmn-multi-instance` protege o replay das execuções antigas, e não a execução nova num worker antigo: fora do replay ele sempre devolve a versão máxima. Quem garante que nenhum worker antigo receba uma versão com repetição é esta ordem. Para voltar atrás depois do passo 4, o `run-worker` só pode ser revertido quando não houver execução com repetição em curso.

## Arquivos por projeto

Em **negrito**, os novos.

- `apps/backend/process/core` (código): **CanonicalRepetition**, **RepetitionDataRules**, **RepetitionRules**, CanonicalGraph, DataContext, DataRules, FieldRules, NodeRules, Simulation, StepFieldRules
- `apps/backend/process/core` (testes): **RepetitionDataRulesTest**, **RepetitionRulesTest**, **SimulationRepetitionTest**, GraphHashTest
- `apps/backend/run` (código): **RunRepetitionResponse**, IncidentResponse, RunResponse
- `apps/backend/run` (testes): **RunRepetitionResourceTest**
- `apps/backend/run/core` (código): **RepetitionFacts**, Activation, Incident, InterpreterEffect, MigrationBlock, ProcessRun, RunFact, RunMigrationAnalyzer, TaskForm
- `apps/backend/run/core` (testes): **ProcessRunRepetitionTest**, MigrationTestGraphs, RunMigrationAnalyzerTest
- `apps/backend/run/worker` (código): **RepetitionTranslation**, **RepetitionViews**, EffectTranslation, EffectView, EffectViews, Incidents, InterpreterWorkflow, TaskBriefViews
- `apps/backend/run/worker` (testes): **InterpreterWorkflowRepetitionTest**, **RepetitionTranslationTest**
- `apps/backend/task` (código): **TaskRepetitionResponse**, TaskResponse
- `apps/backend/task` (testes): **TaskRepetitionResourceTest**
- `apps/backend/task/consumer` (código): **DispatchedInstance**, Dispatches
- `apps/backend/task/consumer` (testes): **DispatchedInstanceTest**
- `apps/backend/task/core` (código): TaskForm, WithdrawalReason
- `apps/backend/task/core` (testes): HumanTaskEndingsTest, TaskValuesTest
- `packages/outbox` (código): MetricLines
- `packages/process-document` (código): **RepetitionDocument**, DocumentValues, DocumentValueWriter
- `packages/process-document` (testes): **RepetitionDocumentTest**
- `packages/process-graph` (código): **InstanceScope**, **RepeatedSteps**, **RepetitionEnding**, **Repetition**, **RunInstances**, **RunRepetition**, **RunRepetitions**, **StepInstance**, **StepRepetition**, FieldType, NodeData, NodeField, NodeTypes, OfferedStep, Ports, RepetitionScope, RunActions, RunCollection, RunCollections, RunCompiler, RunEffect, RunErrors, RunFlow, RunMigrationData, RunOpenStep, RunOpenSteps, RunRefusal, RunResume, RunSettle, RunStep, RunTaskData, Semantics, TaskBriefs
- `packages/process-graph` (testes): **AttendedRepetitionCases**, **InterpreterRepetitionTest**, **RepeatedStepsTest**, **RepetitionTest**, **StepInstanceTest**, MultiInstanceCases, NodeTypesTest, SemanticsTest
- `packages/process-graph` (fixtures): **RepetitionGraphs**
- `packages/run-persistence` (código): **RepetitionBodies**, **RepetitionEntry**, **RepetitionMeasures**, DynamoRuns, EventBodies, RunParts
- `packages/run-persistence` (testes): **RepetitionBodiesTest**, **RepetitionMeasuresTest**, **RepetitionPartsTest**
- `packages/task-persistence` (código): **RepetitionEntry**, TaskParts
- `packages/task-persistence` (testes): **RepetitionEntryTest**
- Contratos e textos: **`packages/contracts/examples/task.dispatched.v1/invalid/repetition-counted-from-zero.json`**, **`packages/contracts/examples/task.dispatched.v1/invalid/repetition-item-as-list.json`**, **`packages/contracts/examples/task.dispatched.v1/invalid/repetition-without-total.json`**, **`packages/contracts/examples/task.dispatched.v1/invalid/repetition-with-unknown-mode.json`**, **`packages/contracts/examples/task.dispatched.v1/valid/repeated-per-candidate.json`**, **`packages/contracts/examples/task.dispatched.v1/valid/repeated-per-item.json`**, **`packages/contracts/examples/task.withdrawn.v1/valid/completion-condition.json`**, `apps/backend/run/README.md`, `apps/backend/run/worker/README.md`, `apps/backend/task/consumer/README.md`, `apps/backend/task/README.md`, `packages/contracts/README.md`, `packages/contracts/schemas/task.dispatched.v1.json`, `packages/contracts/schemas/task.withdrawn.v1.json`

Este retorno, os três patches e nada mais foram gravados fora da worktree GH-165. O `README.md` do `run`, do `run-worker`, do `task` e do `task-consumer` já descrevem a mudança.

## O que não foi testado

- **Nada foi compilado, formatado nem executado.** Umas dez linhas passam de 80 colunas (exemplo: `MultiInstanceCases.java:76`, com 81): rode o `spotlessApply` dos projetos alterados.
- **A história de replay.** Depois que os testes passarem, na GH-234:

  ```bash
  RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowRepetitionTest.theConditionDismissesTheTasksThatNobodyAnswered'
  ```

  O arquivo nasce como `task-repetition.json`. Depois dele, acrescente `"task-repetition"` ao fim de `HISTORIES` e de `CURRENT_SHAPE` no `RecordedHistoriesReplayTest` e de `HISTORIES` no `WorkflowTracingReplayTest`, e a linha do comando no `README.md` do worker. Não pus o nome nas listas porque, sem o arquivo, os dois testes falham.
- As histórias antigas não foram tocadas; que elas seguem idênticas só o replay prova.
- A equivalência entre a simulação e o workflow (`SimulationEquivalenceTest`) não ganhou cenário de repetição. Os casos de `AttendedRepetitionCases` cobrem o interpretador, que os dois usam.
- Nada rodou contra o Floci.

## O que quebra fora da minha lista

| Onde                                                                                                                                      | O quê                                                                   | Como está                                                         |
| ----------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------- | ----------------------------------------------------------------- |
| `apps/backend/process/src/**` (`SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationOpenStepResponse`)                         | não compila sem os efeitos novos                                        | pronto no patch 2, com o teste `SimulationRepetitionResponseTest` |
| as duas cópias de `node-types.json` (`process` e `backoffice-e2e`)                                                                        | o catálogo de teste diverge                                             | pronto no patch 2                                                 |
| `packages/process-cel`                                                                                                                    | lista com posição vazia                                                 | pronto no patch 3                                                 |
| `openapi.yaml` de `process`, `run` e `task`                                                                                               | contrato desatualizado                                                  | são gerados pelo build de cada serviço (ADR 0031); não os editei  |
| painel: `shared/process/timeline-text.ts`, `processos/execucao/run-event-records.ts` e os specs deles                                     | fatos `run.repetition-*` e motivo `completion_condition` sem texto      | textos prontos abaixo                                             |
| painel: `shared/api/run-incident-contract.ts`, `shared/process/incident-text.ts`, `processos/intervencoes/incident-resolution-dialog.tsx` | causa `repetition-input` desconhecida; procure onde citam `cycle-limit` | textos prontos abaixo                                             |
| e2e: `records.ts`, `incident-resolution-rules.ts`, `incident-resolution-effects.ts`                                                       | a mesma causa, no `run` simulado                                        | mesma busca                                                       |
| `apps/backend/process/README.md:59` (tabela dos campos)                                                                                   | falta a linha de `repetition`                                           | texto pronto abaixo                                               |
| ADR 0041, dois guias e o dashboard                                                                                                        | falta a repetição                                                       | textos prontos abaixo                                             |

**Não precisa mudar:** o conjunto `JAVA_ONLY` do `ValidationParityTest` (`apps/backend/process/src/test`). Ele só tira da comparação os códigos que aparecem nos exemplos de `validation-parity`, e nenhum exemplo tem `repetition`; os códigos dos candidatos também não entraram nele. O teste não foi rodado.

## Conflitos na junção

Medidos com `git merge-tree` e `git apply --3way` num índice temporário, sem tocar em branch nem em arquivo de worktree. A medida com a GH-234 é contra o commit `7b20c68b`, com a árvore dela limpa; se ela andar, meça de novo.

**Com `feat/GH-169-item-structures` (a da GH-234)**: use `git apply --3way` com a árvore limpa, porque ele recusa arquivo alterado e fora do índice. O `git apply` sem `--3way` falha também em `Simulation.java`, `NodeTypes.java` e `apps/backend/run/README.md`, só por contexto. Em todos, ficam os dois lados:

- `DataContext.java`: o record ganhou lá um 5º componente, `execution`; as minhas duas chamadas `new DataContext(..., instanceData(node))` ganham `, null` no fim. **Sem isso, não compila.** Foi o único erro que a conferência da árvore juntada acusou (aridade dos records e chamadores dos métodos que mudaram de assinatura: `TaskBriefViews.briefOf` e `Incidents.withdrawn`). Ela não substitui a compilação.
- `DataRules.java`: `repetition` ao lado de `candidates` e `scripts`.
- `ProcessRun.java`: `recordRepetition` ao lado de `recordCandidates`.
- `InterpreterWorkflow.java`: `repeated(...)` ao lado de `scriptStopped(...)`.
- `Incidents.java`: `openOnStoppedRepetition` ao lado de `openOnStoppedScript`.
- `NodeField.java`: `SCRIPT_FORMAT`, `SCRIPT` e `REPETITION`, com o `;` no último.
- `SimulationOpenStepResponse.java` (patch 2): os componentes e os imports dos dois lados.

**Sem conflito de texto, com essa mesma branch:**

- `RepetitionRules.isComputed(StepCandidate)` é o método único da conferência dos candidatos. Troque o corpo por `return !candidate.hasFixedId();`. **Sem a troca, o candidato fixo com `sameUnitAs` passa como fixo.**
- `Simulation.candidatesOf` mostra os candidatos do desenho por etapa. Na etapa que se repete por candidato, cada instância mostraria todos, em vez do dela. O worker está certo, porque `CandidateDirectory.open` usa `step.candidates()` quando são fixos. Correção sugerida: na origem `candidates`, montar a lista a partir de `step.candidates()`.
- Nas origens `list` e `count`, um candidato calculado não enxerga `repeticao`, porque `CandidateLookups.of` só põe `execucao`. Assim, "o aprovador é o gerente do item" não se escreve (dúvida 1).

**Com `feat/GH-185-service-interfaces-and-contracts`**: a base já tem de 27 a 29 conflitos com ela. O meu patch acrescenta `EffectTranslation.java`, `EffectView.java`, `Semantics.java` e mais um trecho de `ProcessRun.java`. Pontos de atenção: `NodeTypes.VERSION` é 10 nas duas (fica 11, com os testes do catálogo); `Semantics.CURRENT` lá é 5, e `repeatsAttendedSteps()` vale "4 em diante"; a borda de lá mexe em `RunFlow.interrupt`, `RunActions.raise` e `RunActions.reopen`, por onde passam `RunRepetitions.interrupt` e `endWithin`.

## Onde divergiu do "Para cada"

| Ponto                         | "Para cada"            | Etapa que se repete                                                           | Por quê                                                              |
| ----------------------------- | ---------------------- | ----------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| Borda que interrompe          | como estava            | vale para o conjunto: retira todas, e a ficha sai uma vez                     | pedido                                                               |
| Repetir e pular um incidente  | o item os recusa       | valem para a instância: repetir reabre a mesma posição, pular a deixa vazia   | a instância é tarefa de pessoa, e o item não abre incidente de prazo |
| Prazo vencido                 | não há                 | termina a instância, e a posição fica vazia; com `open-incident`, só ela para | não existe saída de prazo na etapa que se repete                     |
| Lista sem nenhum valor        | a coluna fica ausente  | a coluna existe, toda vazia                                                   | a condição e o gateway leem a lista sem `has(...)`                   |
| Origem vazia                  | igual: conclui na hora | igual, com listas vazias                                                      | D16                                                                  |
| Item na raiz `repeticao`      | igual                  | `item` só na origem `list`, e `terminadas` a mais                             | pedido                                                               |
| Migração com a etapa em curso | a regra dele não mudou | recusada, com motivo próprio                                                  | a ficha migrada não leva a contagem nem as listas                    |

O "Para cada" não mudou de comportamento. No código, os dois dividem `RunCollection`, `RepetitionScope` e o estado `collections`.

## Textos prontos

### ADR 0041, depois de "O resultado do 'para cada' é uma lista por campo"

> **A tarefa humana e a aprovação se repetem (`repetition`), na semântica 4.** O desenho diz o modo (`sequential` ou `parallel`), quantas instâncias abrem ao mesmo tempo (vazio é todas, até 100), a origem e a condição de conclusão. A origem é uma lista (`list`, valores simples ou linhas de um grupo), um número (`count`) ou os candidatos da tarefa (`candidates`, uma instância por candidato, aberta só para ele, e só com candidatos fixos). A origem que não se calcula, ou que dá número não inteiro, negativo ou acima de 100, para a etapa num incidente (`repetition-input`), e repetir o incidente a calcula de novo. Lista vazia ou zero conclui a etapa na hora, com listas vazias.
>
> **A etapa que se repete tem uma saída só.** Cada campo, o parecer (`parecer`) e, na aprovação, a saída escolhida (`saida`) viram listas em `etapas.<bloco>`, com uma posição por instância prevista; a posição de quem não respondeu fica vazia. A decisão vem depois, numa Decisão exclusiva que lê as listas, e a validação recusa a aprovação que se repete com as saídas Aprovado e Rejeitado ligadas. Como no "para cada", o campo não pode ser lista nem grupo.
>
> **A condição de conclusão encerra o conjunto antes.** Ela é calculada a cada instância concluída, depois de a resposta entrar nas listas, e só ela lê as listas parciais da própria etapa. Quando vale, as tarefas abertas são retiradas com o motivo `completion_condition`, as que não abriram não abrem, e a ficha segue. A condição que não se calcula vale falso, com o motivo na linha do tempo uma vez por repetição. A borda também vale para o conjunto: a exceção que interrompe retira todas as instâncias, e a ficha sai uma vez.
>
> Limite: com a origem `count` e um papel como candidato, a mesma pessoa pode assumir mais de uma instância. "Cada diretor uma vez" se faz com a origem `candidates`.

### `apps/backend/process/README.md`, linha nova depois de `candidates` (l. 59)

```md
| `repetition` | tarefa humana e aprovação, por último | A repetição da etapa: o modo, quantas instâncias ao mesmo tempo, a origem (`list`, `count` ou `candidates`) e a condição de conclusão ([ADR 0041](../../../docs/adr/0041-listas-laco-declarado-e-para-cada.md)). A etapa fica com uma saída só | `invalid-repetition`, `invalid-repetition-concurrency`, `empty-repetition-source`, `repetition-without-candidates`, `repetition-with-computed-candidates`, `repetition-exits-connected`, `repetition-source-expression`, `repetition-condition-expression` |
```

### Guias

`docs/guides/observabilidade-de-recurso-novo.md`, na tabela das medidas (ajuste o número da linha depois da junção):

```md
| `RepetitionInstances` | número | | `mode` | [RepetitionMeasures.java](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/RepetitionMeasures.java) (`metrics.count(MetricLines.REPETITION_INSTANCES,`) |
```

`docs/guides/desempenho-e-recursos.md`, na tabela das medidas:

```md
| `RepetitionInstances` | `run-worker` | Instâncias que a origem deu à etapa que se repete, na chegada, por modo |
```

### Dashboard (`grafana-dashboard-runs.json`), dois quadros depois do id 19

```json
{
  "id": 20,
  "type": "timeseries",
  "title": "Instâncias das etapas que se repetem",
  "description": "Quantas instâncias a origem deu às etapas que se repetem, por modo.",
  "datasource": { "type": "loki", "uid": "loki" },
  "gridPos": { "x": 8, "y": 69, "w": 8, "h": 9 },
  "targets": [
    {
      "refId": "A",
      "expr": "sum by (modo) (sum_over_time({service_name=\"run-worker\"} |= `CloudWatchMetrics` | regexp `\"Name\":\"(?P<medida>\\w+)\"` | medida=~`RepetitionInstances` | json modo=\"mode\", instancias=\"RepetitionInstances\" | unwrap instancias | __error__=`` [$__auto]))",
      "datasource": { "type": "loki", "uid": "loki" },
      "queryType": "range",
      "legendFormat": "{{modo}}"
    }
  ],
  "fieldConfig": {
    "defaults": {
      "unit": "short",
      "decimals": 0,
      "custom": { "drawStyle": "bars", "fillOpacity": 60 }
    },
    "overrides": []
  }
}
```

```json
{
  "id": 21,
  "type": "timeseries",
  "title": "Repetições com problema",
  "description": "Repetições que pararam num incidente, porque a origem não deu as instâncias, e condições de conclusão que não se calcularam e valeram falso. O motivo do incidente está nele; o da condição, na linha do tempo da execução.",
  "datasource": { "type": "loki", "uid": "loki" },
  "gridPos": { "x": 16, "y": 69, "w": 8, "h": 9 },
  "targets": [
    {
      "refId": "A",
      "expr": "sum(count_over_time({service_name=\"run-worker\"} |= `Repetição parou num incidente` [$__auto]))",
      "datasource": { "type": "loki", "uid": "loki" },
      "queryType": "range",
      "legendFormat": "Paradas"
    },
    {
      "refId": "B",
      "expr": "sum(count_over_time({service_name=\"run-worker\"} |= `Expressão da repetição não se calculou` [$__auto]))",
      "datasource": { "type": "loki", "uid": "loki" },
      "queryType": "range",
      "legendFormat": "Condições sem cálculo"
    }
  ],
  "fieldConfig": {
    "defaults": {
      "unit": "short",
      "decimals": 0,
      "custom": { "drawStyle": "bars", "fillOpacity": 60 }
    },
    "overrides": []
  }
}
```

### Painel

| Onde                   | Chave                       | Texto                                                                                                                                                                                                                                                        |
| ---------------------- | --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| linha do tempo         | `run.repetition-started.v1` | "Repetição começou: 3 instâncias ao mesmo tempo" (`parallel`) ou "3 instâncias, uma de cada vez" (`sequential`); com zero, "Repetição sem instâncias: a etapa seguiu"                                                                                        |
| linha do tempo         | `run.repetition-ended.v1`   | "Repetição terminou: 2 de 3 concluídas, 1 dispensada" mais o porquê: `all_instances` "todas terminaram"; `completion_condition` "a condição de conclusão valeu"; `interrupted` "uma exceção interrompeu a etapa"; `path_ended` "o caminho da etapa terminou" |
| linha do tempo         | `run.repetition-problem.v1` | "A condição de conclusão não se calculou e valeu como falsa: <message>"                                                                                                                                                                                      |
| `WITHDRAWN_TASK`       | `completion_condition`      | "Tarefa dispensada: a condição de conclusão valeu"                                                                                                                                                                                                           |
| `INCIDENT_CAUSE_TEXT`  | `repetition-input`          | "A origem da repetição não deu as instâncias da etapa." (prefira `detail.message`, como no `cycle-limit`)                                                                                                                                                    |
| `INCIDENT_CAUSE_SHORT` | `repetition-input`          | "repetição sem instâncias"                                                                                                                                                                                                                                   |
| `RETRY_HELP`           | `repetition-input`          | "A origem da repetição é calculada de novo, com os dados de agora."                                                                                                                                                                                          |

### Correção da CEL

Está inteira em `cel-posicao-vazia-10-4.patch`. Ela troca, na entrada, o `null` de dentro das listas de `etapas` por `dev.cel.common.values.NullValue.NULL_VALUE` e desfaz a troca na saída, em lista e em mapa. A classe já está no classpath de compilação do `process-cel`: não há dependência nova. O patch aplica sobre o `process-cel` da GH-234 e, depois do principal, sobre o teste do worker.

## Decisões

As do pedido foram seguidas sem reabrir, e nenhuma se mostrou impossível. As opções abaixo foram escritas agora, com o retorno, e não na hora de cada escolha: são as que o código e o desenho admitem.

### Modelo e interpretador

1. **Como o campo é lido.** Opções: só o objeto interpretado; objeto cru mais o interpretado. Escolhida: os dois (`Repetition` e `StepRepetition`). Por quê: o rascunho com modo desconhecido é guardado como veio, e a validação aponta o erro, como já acontece com os candidatos.
2. **Onde fica o estado das instâncias.** Opções: um mapa novo em `RunState`; as `collections` do "Para cada". Escolhida: as `collections`, com um componente a mais, nulo no "Para cada". Por quê: um mecanismo só, sem mudar o estado gravado de quem não se repete.
3. **O que a origem guarda por posição.** Opções: só a contagem; o valor de cada posição. Escolhida: o valor (o item, o número ou o candidato). Por quê: a instância reaberta por "repetir" volta com o mesmo item ou candidato.
4. **A condição vale também na última instância?** Opções: conferir em todas; pular na última. Escolhida: conferir em todas. Por quê: o pedido diz "a cada instância concluída". Se ela vale na última, o fim sai como `completion_condition`.
5. **Instância terminada (vencida ou pulada) faz conferir a condição?** Opções: sim; não. Escolhida: não. Por quê: o pedido fala em instância concluída. Consequência: uma condição que só lê `repeticao.terminadas` espera a próxima conclusão.
6. **Tamanho das listas.** Opções: só as respostas; o total previsto. Escolhida: o total previsto, com posição vazia. Por quê: mantém as listas alinhadas entre si e com a origem.
7. **O que `saida` guarda.** Opções: o id (`approved`); o nome ("Aprovado"). Escolhida: o nome. Por quê: é o que `etapas.<bloco>.saida` já tem na aprovação comum.
8. **`saida` na tarefa humana.** Opções: lista sempre vazia; não existir. Escolhida: não existir. Por quê: a tarefa não escolhe saída, e a validação acusa quem a lê.
9. **Campo de lista ou de grupo na etapa que se repete.** Opções: aceitar lista de listas; recusar. Escolhida: recusar, com o código `for-each-list-field` do "Para cada". Por quê: é a mesma regra do ADR 0041.
10. **Lista de origem com posição vazia, ou com mais de 100 itens.** Opções: pular as vazias e cortar em 100; parar. Escolhida: parar num incidente, com o motivo. Por quê: cortar ou pular em silêncio perderia trabalho.
11. **Repetição incompleta no desenho que chega à execução.** Opções: abrir uma vez; parar com motivo. Escolhida: parar. Por quê: abrir uma vez esconderia o erro; a validação já barra a publicação.
12. **Semântica menor que 4.** Opções: recusar; ignorar o campo. Escolhida: ignorar. Por quê: as versões anteriores ficam idênticas.
13. **Pular uma instância com escolha de saída.** Opções: aceitar e ignorar; recusar. Escolhida: recusar. Por quê: não há caminho a escolher.
14. **Efeitos do interpretador.** Opções: componente novo nos efeitos que existem; uma família nova (`RepetitionEffect`). Escolhida: a família nova. Por quê: não muda nenhum histórico gravado, e um só `case` do workflow a trata, atrás do marcador.
15. **Compensação.** Opções: uma tarefa de desfazer por conjunto; uma por instância concluída. Escolhida: por instância. Por quê: é o que o worker já faz com os itens do "Para cada"; não mexi nisso.

### Validação e simulação

16. **Resultado de expressão constante** (a origem `"3"`, por exemplo). Opções: conferir só na execução; conferir já na validação. Escolhida: na validação. Por quê: o erro aparece antes de publicar.
17. **Ligação sobrando numa saída que sumiu.** Opções: só os códigos que já existem; um código próprio. Escolhida: o próprio (`repetition-exits-connected`), que pode aparecer junto de `invalid-edge` e `no-output`. Por quê: só o texto próprio diz o que fazer.

### Execução, contratos e persistência

18. **Esquema dos fatos `run.repetition-*`.** Opções: criar em `packages/contracts`; não criar. Escolhida: não criar. Por quê: o `README.md` de lá pede esquema só para fato com consumidor fora do serviço.
19. **Teto de `instancesToGenerate` no esquema.** Opções: 100; sem teto. Escolhida: sem teto. Por quê: o teto é do interpretador, e o `task` não deve recusar tarefa se ele mudar.
20. **Tarefa dispensada.** Opções: reusar `path_ended` ou `interrupted`; motivo próprio. Escolhida: `completion_condition`, também no passo que encerra a execução e no incidente de instância dispensada. Por quê: pedido; e a pessoa entende por que a tarefa sumiu.
21. **Migração.** Opções: levar a contagem; recusar. Escolhida: recusar a origem com repetição em curso (`repetition_in_progress`) e a retomada numa etapa que se repete no destino. Por quê: a execução migrada não traz as instâncias nem as respostas.
22. **Onde a instância aparece no `run`.** Opções: só na tarefa; na ativação e no incidente também. Escolhida: nos dois. Por quê: sem isso, três ativações iguais na tela não se distinguem.
23. **Medida.** Opções: contar no worker; contar ao gravar. Escolhida: ao gravar, em `RepetitionMeasures`. Por quê: a gravação é idempotente, e a atividade repetida não conta duas vezes.
24. **Log da condição que não se calcula.** Opções: levar a expressão e a mensagem; levar só o campo. Escolhida: só o campo (`campo=repetition`). Por quê: nenhum valor de resposta pode ir ao log. O texto fica na linha do tempo.
25. **O que saiu da minha lista.** Opções: descrever; entregar patch à parte. Escolhida: patch à parte, como o `fora-da-lista-10-1-10-2.patch`. Por quê: não toca nos seus arquivos e não deixa trecho para redigitar.
26. **"Dois de três" com a CEL real.** Opções: pôr o teste no patch principal, onde ele falharia sem a sua correção; pôr no patch da CEL. Escolhida: no da CEL. Por quê: o teste entra com a correção de que depende. **Se o patch 3 não entrar, o requisito fica sem prova e não funciona.**

## Limites conhecidos

- Origem `count` com um papel como candidato: a mesma pessoa pode assumir mais de uma instância.
- Duas fichas que chegam ao mesmo tempo à mesma etapa dividem o mesmo endereço, com a limitação que o "Para cada" já tem.
- A execução cancelada não grava o fim da repetição: a linha do tempo mostra o cancelamento.

## Dúvidas, com a minha recomendação

1. **Candidato calculado que lê `repeticao.item`** ("o aprovador é o gerente do fornecedor da vez"). Hoje não lê, porque `CandidateLookups` é seu. Recomendo ligar: ele teria de receber a ficha, e não só o endereço, e envolver o escopo com `RepetitionScope.within(...)`, como fiz em `TaskBriefs.of(plan, state, token, expressions)`. Sem isso, o texto da tela não deve prometer.
2. **Texto do `for-each-list-field`**: "o resultado de cada item não pode ser uma lista" serve às duas etapas, mas fala em "item". Recomendo manter.
3. **Compensação por instância** (decisão 15): três diretores que aprovaram geram três tarefas de desfazer. Recomendo deixar assim até a parte 13, que trata a compensação.
