# F1 (#179): retorno da camada do núcleo

Worktree `.claude/worktrees/GH-179`, branch `feat/GH-179-bpmn-errors`, sobre `a977a8c2e`. Sem commit, push, PR nem issue. Nada compilado nem executado: nenhum teste Java rodou.

## 1. O que foi entregue, na ordem do desenho

1. Definições no documento e no grafo: `ItemDefinition`, `Error` e a definição de evento de erro (contida no nó ou declarada no processo), com leitura e escrita estrita e sem perda, e `Graph.declarations`. O hash das versões já publicadas está fixado em teste (`GraphHashTest`, valor conferido com o `sha256` do Python sobre o mesmo texto canônico).
2. Catálogo na versão 6: campos `eventDefinitions`, `eventDefinitionRefs`, `eventInputs` e `eventOutputs`, e `eventDefinitionTypes` por tipo de nó; golden `node-types.json` atualizado.
3. Validação, publicação, comparação, simulação e REST do `process`, com o `openapi.yaml`.
4. Interpretador puro e semântica 4: Fim de erro, captura na borda da atividade e do subprocesso, propagação entre escopos, erro sem captura, falha de atividade e execução filha. As semânticas 1 a 3 não mudam.
5. Testes JUnit 5 e os 11 casos da suíte de conformidade (`ErrorCases`, registrados em `ConformanceCases.all()`).

## 2. Decisões tomadas

### D1. Projeto do Serena

- **Opções:** A. ativar o projeto do worktree no Serena compartilhado; B. trabalhar com leitura e busca por shell.
- **Escolhida:** B.
- **Por quê:** o Serena tem um único projeto ativo para todas as sessões, e havia outros agentes em andamento.
- **Fonte:** `~/.claude/rules/ferramentas.md`.

### D2. Tipos de definição de evento na F1

- **Opções:** A. só o erro, no Fim e na exceção; B. declarar já os demais subtipos sem execução.
- **Escolhida:** A. A espera (`wait-event`) não aceita definição.
- **Por quê:** nada conceitual: um subtipo entra com a fatia que o executa. 11:11-002 e 11:11-005 ficam parciais até lá.
- **Fonte:** desenho, F1 e F2 a F4.

### D3. Modelo das declarações

- **Opções:** A. tipos próprios (`Documentation`, `BaseElement`, `ItemDeclaration`, `ErrorDeclaration`, `EventDefinition` selada, `EventInput`, `EventOutput`, `Declarations`), com os campos da estrutura no recorte do ADR 0035 (`ActivityField`); B. mapas JSON soltos.
- **Escolhida:** A. O `default` do JSON Schema é aceito e preservado, sem ser modelado; `typeLanguage` não é componente (constante `Declarations.TYPE_LANGUAGE`).
- **Por quê:** tipos fechados e leitura estrita, como o restante do documento.
- **Fonte:** desenho 4.1; ADR 0035.

### D4. Onde as declarações ficam no grafo

- **Opções:** A. componente `declarations` do `Graph`, repassado ao canvas interno (`withDeclarations`); B. contexto separado passado a cada regra.
- **Escolhida:** A. O desenho de um processo chamado mantém as declarações dele.
- **Fonte:** desenho 4.1; `RunCompiler.innerOf`.

### D5. Catálogo

- **Opções:** A. quatro campos novos e `eventDefinitionTypes` no `NodeType`; B. reaproveitar `exceptionTrigger` e campos soltos.
- **Escolhida:** A, com `NodeTypes.VERSION = 6` e construtor de 8 argumentos mantido no `NodeType`.
- **Fonte:** desenho 4.2 e D30 (recomendada A).

### D6. Dado capturado pela borda

- **Opções:** A. `eventOutputs` por definição, com chave própria; B. o campo `key` do nó de exceção.
- **Escolhida:** A. A chave escrita fica reservada nas chaves automáticas; o dado é guardado em `state.data` sob o endereço da borda, plano, como `chave.campo`, e lido como `etapas.<chave>.<campo>`.
- **Por quê:** B deslocaria as chaves automáticas já geradas, e a especificação liga o dado à definição, e não ao evento.
- **Fonte:** `OfferedStep`, `RunErrors.keepCaptured`; 09:09-105 e 09:09-106.

### D7. Propagação e erro sem captura

- **Opções:** as do desenho D15 (A. `FAILED` até uma pessoa confirmar; B. encerrar como falha; C. ignorar).
- **Escolhida:** A. Procura do escopo de dentro para fora; no mesmo nível, o código específico antes da primeira borda genérica. A ficha fica `FAILED` no lugar do lançamento; a confirmação (`Complete` por pessoa) encerra o caminho, fecha os subprocessos que ficaram sem ficha sem seguir pela saída deles, e o desfecho é o declarado pelo fim que falhou ou, sem ele, `Erro sem captura`.
- **Fonte:** desenho D15, D24 e D36; `RunErrors`.

### D8. Fim de erro com várias definições ou com outros caminhos ativos

- **Opções:** A. terminar fichas, chegadas e coleções do escopo do fim, lançar todos os erros e entregar ao primeiro que tem captura; B. lançar só o primeiro.
- **Escolhida:** A. Sem captura de nenhum, vale o primeiro.
- **Fonte:** 10:10-158; `RunErrors.throwAtEnd`.

### D9. Borda de erro antiga (sem definição)

- **Opções:** A. na semântica 4 ela captura qualquer erro e continua acionável por pessoa; B. deixa de ser acionável; C. não captura.
- **Escolhida:** A. A borda com definição recusa o acionamento manual (`thrown-only`) e sai da lista de exceções da etapa; a antiga que não interrompe não captura (aviso `non-interrupting-error-exception`).
- **Fonte:** desenho D36 (A).
- **Achado fora do escopo, não corrigido:** `RunActions.raise` sobre um item de "para cada" interrompe só a ficha do item informado.

### D10. Falha de atividade sem captura

- **Opções:** A. estado inalterado e efeito `ErrorUnresolved` de origem `ACTIVITY`; B. ficha `FAILED`, como no Fim de erro.
- **Escolhida:** A. O nome do erro de atividade é o próprio código.
- **Por quê:** o desenho D14 diz "sem captura, incidente como hoje": o worker mantém o incidente `activity-failed`, e a resolução de repetir continua valendo.

### D11. Erro que sobe de uma execução filha

- **Opções:** A. efeito novo `ErrorPropagated` e marca `called` no `RunLevel` (`asCalled()`), com `RunError` em `ChildFinished`; B. a filha encerra como falha comum.
- **Escolhida:** A. `ErrorPropagated` não está na lista de efeitos do desenho.
- **Por quê:** sem ele a execução chamadora não recebe código, nome nem carga.
- **Fonte:** desenho D24 (A).

### D12. Códigos de validação

- **Opções:** A. um código por regra (lista na seção 5); B. um código genérico por definição inválida.
- **Escolhida:** A. `missing-event-input` e `missing-event-output` só valem com mais de uma definição e alguma com estrutura.
- **Fonte:** 09:09-104 a 09:09-106; padrão de `ValidationIssue`.

### D13. Simulação

- **Opções:** A. resposta `activity-failed`, problema `error-unresolved` e quatro variantes de efeito; B. não simular a falha.
- **Escolhida:** A.
- **Fonte:** desenho, linha "Validação e publicação" da F1.

### D14. Comparação de revisões

- **Opções:** A. grupo `declarations` (aditivo); B. só as mudanças de nó.
- **Escolhida:** A, com `kindLabel` "Erro", "Estrutura de dados" e "Definição de evento".
- **Por quê:** sem ele, mudar o código de um erro pareceria revisão sem mudança.

### D15. Estado do passo no diagrama

- **Opções:** A. novo estado `failed` em `RunStepStates`; B. manter `active` e o painel ler o estado da ficha na etapa aberta.
- **Escolhida:** B.
- **Por quê:** a ficha `failed` já chega na etapa aberta; o enum do diagrama é usado pela projeção da execução, fora da minha lista.

### D16. Tipo dos campos da carga

- **Opções:** A. conferir cada valor lançado ou capturado contra o tipo declarado (`NodeProblem` `payload-not-evaluated` e `payload-not-captured`); B. aceitar qualquer valor.
- **Escolhida:** A (`PayloadValues.fit`).
- **Por quê:** a estrutura é o contrato do que as expressões leem depois.

### D17. Fixture e README

- **Opções:** A. `ErrorGraphs` em `testFixtures`, compartilhada entre testes unitários e conformidade, e a seção "Erros (semântica 4)" no README da lib; B. montar os grafos em cada teste.
- **Escolhida:** A.
- **Fonte:** `.agents/rules/file-organization.md`, `process-enforcement.md`.

### D18. `ComparisonResponseTest` sem a fixture do grafo

- **Opções:** A. acrescentar `testFixtures(project(':process-graph'))` ao `build.gradle` do serviço; B. montar o `ErrorDeclaration` no teste.
- **Escolhida:** B.
- **Por quê:** o classpath de teste do serviço só traz os fixtures do núcleo; o teste não justifica dependência nova.
- **Fonte:** `apps/backend/process/build.gradle:51`; `core/build.gradle`.

## 3. Requisitos da F1 na camada do núcleo

| Requisito           | Estado no núcleo                                                                                     | Onde                                                                                                    |
| ------------------- | ---------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------- |
| 01:01-459, 460, 461 | Feito                                                                                                | `ErrorDeclaration`, `Declarations`, `DeclarationReader`/`Writer`, `DeclarationRules`                    |
| 02:02-135           | Feito como conteúdo do evento; como Fault de Operation depende da Operation (F7)                     | `EventDefinition.ErrorDefinition`, `RunCompiler`                                                        |
| 02:02-136           | Feito                                                                                                | `structureRef` para `ItemDeclaration`; `eventOutputs`; `OfferedStep`, `DataRules`                       |
| 02:02-137           | Feito no interpretador; o worker precisa enviar `ActivityFailed`                                     | `RunErrors.activityFailed`; caso de conformidade                                                        |
| 02:02-138           | Feito (id, documentation, extensionElements)                                                         | `ErrorDeclaration`, `BaseElement`                                                                       |
| 02:02-139, 140, 141 | Feito                                                                                                | `ErrorDeclaration.structureRef`, `name`, `errorCode`; regras `missing-error-name`, `missing-error-code` |
| 03:03-122           | Feito no documento JSON; XML fora desta camada                                                       | `DeclarationReader`/`Writer`                                                                            |
| 07:07-216           | Capturada: a atividade sai do estado ativo. Sem captura: o estado Failed é o incidente do worker     | `RunErrors`; caso de conformidade                                                                       |
| 07:07-233           | Feito no interpretador; o worker precisa enviar o código do conector                                 | `RunErrors.activityFailed`; caso                                                                        |
| 09:09-104           | Feito                                                                                                | `EventDefinition`, `EventRules.payloadIssues`                                                           |
| 09:09-105           | Feito (várias definições, por ordem)                                                                 | `EventRules` (`event-input-order`, `event-output-order`, `missing-*`)                                   |
| 09:09-106           | Feito                                                                                                | `EventInput` com `DataMapping`; `EventOutput` com a estrutura                                           |
| 09:09-107, 108      | Feito                                                                                                | `RunErrors`; casos                                                                                      |
| 10:10-005           | Feito para erro (Fim de erro e falha de atividade); mensagem, sinal e escalação nas fatias seguintes | `RunSettle`, `RunErrors`; caso                                                                          |
| 10:10-012           | Feito                                                                                                | `RunErrors`; caso                                                                                       |
| 10:10-031, 032      | Feito na exceção (borda); demais eventos de captura nas fatias seguintes                             | `NodeData`, `EventDefinitions.of`                                                                       |
| 10:10-041, 042      | Feito no Fim; demais eventos de lançamento nas fatias seguintes                                      | idem                                                                                                    |
| 10:10-158, 159, 160 | Feito                                                                                                | `RunErrors`; casos                                                                                      |
| 10:10-243           | Feito                                                                                                | `RunErrors.find`; caso                                                                                  |
| 11:11-001, 008, 009 | Feito                                                                                                | `EventDefinition`, `Declarations.eventDefinitions`                                                      |
| 11:11-002           | Parcial: só `ErrorEventDefinition` (D2)                                                              | `EventDefinition.Type`                                                                                  |
| 11:11-005           | Parcial: Fim e borda aceitam erro (D2)                                                               | `NodeTypes`                                                                                             |
| 11:11-010           | Parcial: Error com estrutura feito; Escalation, Signal e Message nas fatias F2 a F4                  | `ErrorDeclaration`                                                                                      |
| 11:11-033, 034      | Feito                                                                                                | `errorRef`, `Declarations.errors`                                                                       |

## 4. O que não foi testado nem compilado

- Nada em Java foi compilado nem executado (gradle proibido nesta tarefa): nem `spotlessApply`, nem `testClasses`, nem testes. A conferência foi por leitura das assinaturas, busca de todos os construtores alterados e contagem de chaves e parênteses.
- A cobertura acima de 90% não foi medida.
- O `openapi.yaml` foi conferido só quanto a YAML válido, ordem dos esquemas e chaves; o `OpenApiContractTest` não rodou, e nenhum teste de recurso exercita a simulação com erro.
- O módulo `run` e o `run-persistence` não foram compilados. Pela leitura, compilam: o `switch` de `RunEffect` em `InterpreterWorkflow.viewsOf` tem `default`, os construtores antigos foram mantidos e não há `switch` exaustivo sobre os enums que cresceram.
- Os casos de conformidade provam o interpretador, e não o worker.

## 5. Contratos para a execução e o painel

### Documento (JSON)

```text
declarations: {
  typeLanguage: "https://json-schema.org/draft/2020-12/schema",
  itemDefinitions: [{ id, kind: "information"|"physical", collection,
    structure: { type: "object",
      properties: { <nome>: { type, title, format, enum, default } },
      required: [] },
    documentation: [{ text, textFormat }], extensionElements }],
  errors: [{ id, name, errorCode, structureRef, documentation,
    extensionElements }],
  eventDefinitions: [{ id, type: "error", errorRef, documentation,
    extensionElements }]
}
node.data.eventDefinitions:    [{ id, type: "error", errorRef, ... }]
node.data.eventDefinitionRefs: [id]
node.data.eventInputs:  [{ definitionId, mappings: [{ id, key, expression }] }]
node.data.eventOutputs: [{ definitionId, key }]
```

A leitura é estrita: membro desconhecido é recusado. `kind` ausente vale `information` e `collection` ausente vale `false`. `structure` aceita ainda `$schema` (igual ao `typeLanguage`) e `additionalProperties: false`. Cada propriedade é `string` (texto), `string` com `format: "date"`, `string` com `enum` não vazio (lista), `number` ou `boolean`; todo nome em `required` precisa existir em `properties`.

### Catálogo e semântica

- `NodeTypes.VERSION = 6`; campo novo `eventDefinitionTypes: ["error"]` em `end` e `exception`, vazio nos demais.
- `FieldType`: `EVENT_DEFINITIONS`, `EVENT_DEFINITION_REFERENCES`, `EVENT_INPUTS`, `EVENT_OUTPUTS`.
- `Semantics.CURRENT = 4`; `runsErrorEvents()`.
- A carga de comparação ganha `declarations: { added, removed, changed: [{ declarationId, name, kindLabel }] }`.

### Interpretador

- Eventos: `RunEvent.ActivityFailed(step, token, code, values)`; `RunEvent.ChildFinished(step, token, offered, RunError error)` (o construtor de 3 argumentos fica).
- `RunError(code, name, values)`.
- `RunToken.State.FAILED` (o `run` precisa dele no OpenAPI do estado da ficha).
- `RunEffect.ErrorThrown(step, name, errorCode, errorName, origin)`, `ErrorCaught(step, name, exception, exceptionName, errorCode)`, `ErrorUnresolved(step, name, token, errorCode, errorName, origin)`, `ErrorPropagated(errorCode, errorName, values)`; `ErrorOrigin { EVENT, ACTIVITY, CHILD }`.
- `RunLevel.asCalled()` no plano da execução filha (`RunDocuments` monta o plano do worker).
- `RunRefusal.THROWN_ONLY` (`thrown-only`).
- Uma etapa aberta pode perder a ficha no mesmo passo (terminada pelo Fim de erro): o `ProcessRun.openStep` e o worker não podem criar tarefa para ela.

### Pendências de quem cuida da execução

- Marcador `getVersion` `bpmn-errors` no `InterpreterWorkflow`, incidente `unhandled-error` com as resoluções confirmar e `fail`, e o envio de `ActivityFailed` e do erro da filha.
- `RunMigrationAnalyzer.remapData` descarta, com aviso, o dado capturado por borda, porque o endereço da borda não é etapa (`mappedAddress`).
- ADRs (desenho 4.9) e `docs/` não são desta camada.

### Validação (códigos)

- Declarações: `duplicate-declaration-id`, `item-property-limit` (30), `item-property-name` (40, `[A-Za-z0-9_]+`), `item-property-title` (80), `item-property-options` (50 de 80), `missing-error-name`, `repeated-error-name`, `unknown-item-definition`, `collection-error-structure`, `unknown-error`.
- Eventos: `repeated-event-definition`, `unknown-event-definition`, `unknown-error`, `event-definition-not-allowed`, `non-interrupting-error-exception` (aviso), `conflicting-exception-trigger`, `non-interrupting-error-boundary`, `missing-error-reference`, `missing-error-code`, `unknown-event-input`, `repeated-event-input`, `event-input-order`, `missing-event-input`, `event-input-without-structure`, `unknown-payload-property`, `repeated-payload-property`, `missing-payload-property`, `unknown-event-output`, `repeated-event-output`, `event-output-order`, `event-output-key`, `event-output-without-structure` (aviso), `missing-event-output`.
- Dados: `data-key-repeated`, `payload-blank`, `payload-expression`.
- Chave: `code:itemId` nas declarações; `code:nodeId[:itemId]` nos nós.

### Simulação

- Resposta `{ type: "activity-failed", step, token?, code, values? }`.
- Efeitos `error-thrown`, `error-caught`, `error-unresolved`, `error-propagated`.
- Problema `error-unresolved`.

## 6. Arquivos alterados (80; 26 novos)

```text
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ValidateProcess.java
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DataRules.java
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/Simulation.java
 M apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ValidationIssue.java
 M apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/DataRulesTest.java
 M apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/GraphHashTest.java
 M apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/RevisionDiffTest.java
 M apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/SimulationTest.java
 M apps/backend/process/openapi/openapi.yaml
 M apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/ComparisonResponse.java
 M apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/NodeTypesResponse.java
 M apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationEffectResponse.java
 M apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationEffectTypes.java
 M apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationReader.java
 M apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/ActivityBlocksResourceTest.java
 M apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/ComparisonResponseTest.java
 M apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/SimulationReaderTest.java
 M apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/SimulationResponseTest.java
 M apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/VersionsResourceTest.java
 M apps/backend/process/src/test/resources/node-types.json
 M packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java
 M packages/process-document/src/main/java/dev/processplatform/process/document/DocumentValueWriter.java
 M packages/process-document/src/main/java/dev/processplatform/process/document/DocumentValues.java
 M packages/process-document/src/main/java/dev/processplatform/process/document/DocumentWriter.java
 M packages/process-graph/README.md
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/FieldType.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Interpreter.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeData.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeType.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/OfferedStep.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunActions.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEffect.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEvent.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunExpressions.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunFieldValues.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunFlow.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunLevel.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunOpenSteps.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRefusal.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunRules.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunSettle.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunStep.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunToken.java
 M packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Semantics.java
 M packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ConformanceCases.java
 M packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/NodeTypesTest.java
 M packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/SemanticsTest.java
?? apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalDeclarations.java
?? apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DeclarationChange.java
?? apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DeclarationRules.java
?? apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/EventRules.java
?? apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/DeclarationRulesTest.java
?? apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/EventRulesTest.java
?? packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationReader.java
?? packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationWriter.java
?? packages/process-document/src/test/java/dev/processplatform/process/document/GraphDocumentDeclarationTest.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/BaseElement.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Declarations.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Documentation.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ErrorDeclaration.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/EventDefinition.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/EventDefinitions.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/EventInput.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/EventOutput.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Extensions.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ItemDeclaration.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/PayloadValues.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunError.java
?? packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunErrors.java
?? packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ErrorCases.java
?? packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/DeclarationsTest.java
?? packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/InterpreterErrorsTest.java
?? packages/process-graph/src/testFixtures/java/dev/processplatform/process/graph/domain/model/ErrorGraphs.java
```
