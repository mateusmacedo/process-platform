# Retorno do qa: testes do grupo com todos os tipos (issue #352, passo C3)

**Java não foi compilado nem testado** (Gradle, nx, javac e JUnit fora). Importações e assinaturas foram conferidas por
leitura. Só rodou `packages/contracts/src/check-contracts.spec.ts` (Vitest, pelo `heavy-run`): 22 de 22.

"Sabotagem" é a troca de uma linha de produção que deve derrubar o teste. Nenhuma foi executada. As linhas são do
estado não commitado da worktree.

## 1. Testes que diziam o comportamento antigo (mudados)

| Teste                                                                     | Antes                                                        | Agora                                                                                                            | Motivo                                        |
| ------------------------------------------------------------------------- | ------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------- | --------------------------------------------- |
| `GroupFieldRulesTest.flagsEachProblemAtItsOwnSubfield`                    | lista com `itemType` e data com `visibleWhen` eram recusadas | os casos viraram subcampo grupo e lista sem `itemType` (`invalid-list-item-type:s7:h`)                           | os dois antigos agora são válidos             |
| `FieldCheckRulesTest.refusesACheckInASubfield` (removido)                 | conferência em subcampo era `field-check-in-group`           | subcampo `text` aceita conferência; outro tipo não                                                               | o código deixou de existir                    |
| `FileFieldRulesTest.aFileDoesNotEnterAGroup`                              | arquivo não entrava no grupo                                 | `aFileEntersAGroupWithTheSameRules`                                                                              | arquivo entra, com as mesmas regras           |
| `GroupFieldRunTest.theFormCompilesTheReadableSubfieldsWithTheirKeys`      | compilava `a`, `b` e apagava o `visibleWhen`                 | compila `a`, `b`, `d` (lista) e mantém o `visibleWhen`                                                           | `RunFieldCompiler.java:99` e `SUBFIELD_TYPES` |
| `MessageBodyTest.refusesARowWithAnotherShape`                             | `[{"nomes":["Ana"]}]` recusado                               | recusa booleano em lista, lista em lista e objeto que não é arquivo                                              | lista em célula é válida                      |
| `RunIncidentsResourceTest.refusesTheRowsOutOfTheRules`                    | `[{"nome":["Ana"]}]` recusado                                | `[{"nome":[true]}]`                                                                                              | idem                                          |
| Contrato `task.decided.v1/invalid/group-row-with-list.json`               | inválido                                                     | na lixeira; entrou `group-row-with-boolean-in-list.json`                                                         | virou válido                                  |
| Contrato `task.dispatched.v1/invalid/group-field-with-list-subfield.json` | inválido                                                     | na lixeira; entraram `group-field-with-group-subfield.json` e `group-field-list-subfield-without-item-type.json` | virou válido                                  |
| `check-contracts.spec.ts` (linhas 121 e 355)                              | 407 exemplos                                                 | 410                                                                                                              | contagem dos exemplos novos                   |

## 2. Testes novos: o que derruba cada um

### Publicação (`process-core`)

| Teste                                                                                                                                                                                         | Sabotagem                                                                    |
| --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| `GroupFieldRulesTest.acceptsLongTextListFileAndARuleInASubfield`                                                                                                                              | tirar `LIST` de `SUBFIELD_TYPES` (`StepField.java:42`)                       |
| `GroupFieldRulesTest.refusesAGroupInsideAGroup`                                                                                                                                               | pôr `GROUP` em `SUBFIELD_TYPES` (`StepField.java:42`)                        |
| `FieldCheckRulesTest`: `acceptsACheckedTextInASubfield`, `refusesACheckInASubfieldThatIsNotAText`, `theLimitOfAStepSumsFieldsAndSubfields`, `aConnectionCitedOnlyInASubfieldIsUsedAndChecked` | não descer nos subcampos em `FieldCheckRules.java` (linhas 115 a 150)        |
| `FileFieldRulesTest.aFileEntersAGroupWithTheSameRules`                                                                                                                                        | não conferir as regras do subcampo (`StepFieldRules.java:108`)               |
| `ChoiceOptionRulesTest.refusesTheMissingOptionComparedInARowRule`                                                                                                                             | não extrair `linha.<campo>` no `CelExpressionEngine`                         |
| `FieldVisibilityRulesTest`: `acceptsARowRuleThatReadsEarlierSubfieldsAndEarlierFields`, `refusesTheRowRuleAndSaysWhatToDo` (6 casos)                                                          | não emitir `field-visibility` para subcampo (`FieldVisibilityRules.java:31`) |

### Núcleo do grupo (`process-cel`, `process-graph`)

| Teste                                                                                                                                                        | Sabotagem                                                                                                 |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------- |
| `GroupRowRulesTest`: `eachRowShows...`, `aShownRequiredSubfieldIsMissing...`, `aRowRuleReadsTheFieldBeforeTheGroup`, `aHiddenSubfieldIsNotReadByTheNextRule` | `GroupRows.java:202`: iterar `group.subfields()` em vez de `rules.shown(...)`                             |
| `GroupRowRulesTest`: `theHiddenCellsLeaveTheRequestBeforeItIsWritten`, `aValueThatIsNotRowsIsKeptToBeRefused`                                                | `GroupCells.java:51`: devolver as células sem filtrar (o segundo cai se o valor não-lista for descartado) |
| `GroupRowRulesTest.aListItemOfARowHasTheLimitOfTheRowText`                                                                                                   | `GroupRows.java:127`: tirar `hasLongItem`                                                                 |
| `GroupRowRulesTest.theOptionCitedInARowRuleIsExtractedWithItsPath`                                                                                           | tirar `ROW_ROOT` da extração no `CelExpressionEngine`                                                     |
| `GroupSizeTest`: três testes de tamanho                                                                                                                      | `GroupSize.java:31`: trocar `>` por `>=`, ou medir caracteres                                             |
| `GroupSizeTest.theAddressOfACellCountsRowsFromOne`                                                                                                           | `CellAddress.of` contando de zero                                                                         |
| `GroupFieldRunTest.theListAndTheFileOfACellReachTheDataOfTheRun`                                                                                             | tirar `FILE_TYPE` de `SUBFIELD_TYPES`                                                                     |

### Decisão, arquivo e teto (`task-core`, `GroupDecisionUseCasesTest`)

| Teste                                                                                           | Sabotagem                                                    |
| ----------------------------------------------------------------------------------------------- | ------------------------------------------------------------ |
| `aHiddenSubfieldIsNotDemandedCheckedNorWritten`                                                 | `TaskForm.java:526`: não chamar `withoutHidden`              |
| `everyProblemOfTheRowsComesWithItsAddress`, `aRefusedCellIsNamedByItsAddressAndNeverByItsValue` | `GroupRows.java:192` e `194`: endereço sem o número da linha |
| `asksOneBatchWithEachDistinctValueOnceAlongWithTheTopFields`                                    | `FieldChecks.java:76`: um item por célula, e não por valor   |
| `aRefusedValueRefusesEveryCellThatRepeatsIt`                                                    | `byField` responder só o primeiro campo de cada valor        |
| `acceptsFiftyDistinctValuesAndRefusesFiftyOne`                                                  | `FieldChecks.java:77`: trocar `>` por `>=`                   |
| `theLimitOfRateOfACellNeverBecomesWithoutAnswer`                                                | recuperar a falha do lote como `UNAVAILABLE`                 |
| `aBlockingCellWithoutAnswerStopsTheDecision`, `allowingCellsWithoutAnswerAreMarkedByAddress`    | tratar `UNAVAILABLE` como `ACCEPTED`                         |
| `theBatchSlowerThanTheDeadlineCountsAsWithoutAnswer`                                            | `FieldChecks.java:87`: tirar `.ifNoItem().after(limit)`      |
| `withoutACellTheFieldsAreAskedOneByOneAsBefore`                                                 | `FieldChecks.java:51`: usar sempre o lote                    |
| `theTypedValueOfACellIsCheckedByItsSubfield`                                                    | `CheckTaskField.java:125`: ignorar `groupId`                 |
| `theFileOfACellIsReferencedAndKeptAfterTheDecision`                                             | `DecisionFiles.java:81`: não juntar os arquivos das linhas   |
| `refusesInACellTheFileThatThisTaskDidNotReceive`                                                | `DecisionFiles.java:93`: copiar o valor sem `referenceOf`    |
| `aSubfieldTakesAFileOnlyThroughItsGroup`                                                        | `SendTaskFile.java:96`: ignorar `groupId`                    |
| `writesTheLargestGroupOfFiftyRows`                                                              | `GroupSize.java:31`: trocar `>` por `>=`                     |
| `refusesAGroupOneByteAboveTheLimitWithoutItsContent`                                            | aumentar `MAX_BYTES` em 1                                    |

### API e lote (`task`)

| Teste                                                                                                       | Sabotagem                                                                                      |
| ----------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| `TaskGroupResourceTest`: `refusesTheRefusedCellByItsAddress`, `aRowWithAProblemComesAsAFieldWithItsAddress` | montar o erro sem `fields`                                                                     |
| `TaskGroupResourceTest.theTypedValueOfACellTakesTheGroup`                                                   | `TaskFieldChecksResource`: não repassar `groupId`                                              |
| `TaskGroupResourceTest.theSubfieldWithoutItsGroupIsNotChecked`                                              | `typedCheck` achar o subcampo sem o grupo                                                      |
| `TaskGroupResourceTest.answersTooManyCheckedValuesAsAnInvalidRequest`                                       | tirar `TOO_MANY_CHECKED_VALUES` de `ErrorMapper.java:42`                                       |
| `HttpFieldCheckerTest.sendsTheBatchInOrderAsADecision`                                                      | logar o corpo do lote, ou mudar os campos de `field_check_batch`                               |
| `HttpFieldCheckerTest.aBatchThatFailsOrComesShortIsWithoutAnswerWithoutValuesInTheLog`                      | `HttpFieldChecker.java:89`: não conferir o tamanho da resposta; ou logar a mensagem da exceção |
| `HttpFieldCheckerTest.keepsTheLimitOfTheBatchAsAnError`                                                     | `HttpFieldChecker.java:74`: tirar o `onFailure(isLimit)`                                       |

### `run`, simulação, persistência e compatibilidade

| Teste                                                                       | Sabotagem                                                                     |
| --------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| `ProcessRunIncidentsTest.theConfirmationDoesNotTakeAFileInACell`            | `ProcessRun.java:1401`: `sendsFile` olhar só o campo do topo                  |
| `ProcessRunIncidentsTest.theConfirmationRefusesAGroupAboveTheSizeLimit`     | tirar `requireGroupSizes` (`ProcessRun.java:1375`)                            |
| `RunIncidentsResourceTest.theConfirmationTakesAListInACell`                 | `FieldValues.java:170`: recusar lista em célula                               |
| `MessageBodyTest.readsTheListAndTheFileOfACellWithoutLosingThem`            | `MessageBody.java:220`: tratar lista ou arquivo da célula como item           |
| `EffectViewsTest.aRuleOnlyInASubfieldAlsoSendsTheKeys`                      | `EffectViews.java:354`: olhar só os campos do topo                            |
| `SimulationReaderTest.refusesAGroupAboveTheSizeLimitInASampleAndInAnAnswer` | `SimulationReader.java:175`: tirar `bounded`                                  |
| `SimulationReaderTest.theSizeLimitOfAGroupDoesNotReachAListOfValues`        | `SimulationReader.java:182`: tirar o `anyMatch(Map)`                          |
| `TaskItemTest.readsBackAGroupWithEveryKindOfSubfieldAndItsCells`            | `TaskParts.fieldEntries`: não descer em `fields`, ou perder `file` ou `check` |
| `TaskItemTest.readsAGroupStoredBeforeTheNewKindsOfSubfield`                 | exigir atributo novo na leitura                                               |
| `IncidentItemsTest.keepsEveryKindOfSubfieldOfAGroup`                        | o mesmo em `FormEntries.java`                                                 |
| `MigrationItemsTest.readsBackTheRowsWithAListAndAFileThatARunCarries`       | `MigrationItems` descartar valor que não é escalar                            |

## 3. Decisões

| Questão                                         | Opções                                                                               | Escolhida e porquê                                                                                                                                                                          |
| ----------------------------------------------- | ------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Onde provar a regra de linha                    | `process-core` com expressão falsa; `process-cel` com CEL real                       | CEL real (`GroupRowRulesTest`): o `process-core` não tem CEL nas dependências de teste                                                                                                      |
| Teto no limite                                  | tamanho aproximado; calculado ao byte                                                | calculado (`BIGGEST_NOTE=2033`, `LEFT_OVER=49`, total 102400), para pegar `>=`                                                                                                              |
| 51 valores pela API                             | um subcampo (não cabe: máximo de 50 linhas); somar um campo do topo                  | campo do topo, que entra no mesmo lote (`FieldChecks.java:76`)                                                                                                                              |
| Captura de log do lote                          | `CapturedLog` de `adapters/in/rest` (visível só no pacote); handler no próprio teste | handler no `HttpFieldCheckerTest`, no molde do `CapturedLog` do `integration`                                                                                                               |
| Replay de histórico antigo                      | gravar histórico novo com grupo; confiar no `WorkflowTracingReplayTest`              | sem teste novo: gravar exige rodar o código antigo; o interpretador não mudou, e o teste existente repete os históricos gravados antes (os tipos novos eram recusados na publicação antiga) |
| Compatibilidade de definição, versão e execução | escrever o formato antigo; não testar                                                | não testado: o diff não muda o formato (`StepField` sem componente novo; `process-document` e os mapeadores das persistências sem diff). Só a tarefa ganhou caso escrito no formato antigo  |

## 4. Divergências (não resolvidas em teste)

1. `packages/process-graph/.../GroupRows.java:184-195`: a linha em que todas as células preenchidas ficam ocultas cai
   em `!line.filled` e vira inválida, também depois de `GroupCells.withoutHidden`. O desenho diz só "não é exigido nem
   gravado". O endereço dessa linha tem dois segmentos (`grupo/N`): conferir se o painel o aceita.
2. `GroupSize.java:24`: caractere de controle (`\n`, `\t`) conta 6 bytes, quando o JSON escreve `\n` em 2. É
   conservador, mas um `long-text` com muitas quebras é recusado antes dos 100 KiB.
3. `form-builder/group-settings.tsx:53` (painel) ainda lista os códigos antigos.

## 5. Não testado

- **Pedido incompleto**: compatibilidade de definição, versão e execução gravadas antes com o formato antigo escrito
  no teste (ver decisões).
- Passo D (conferência e exceção na resolução de incidente): não implementado.
- Condição de linha pela API de simulação (a regra está provada no núcleo com CEL).
- `run`: o caminho de `task.decided.v1` até os dados numa execução do Temporal só em duas metades (`MessageBodyTest` e
  `GroupFieldRunTest`).
- Ida e volta no DynamoDB real (os testes usam os mapeadores, sem Floci).
- `groupId` no envio de arquivo pela API: provado só no caso de uso.
- Log do caso de uso e das rotas com marcador: o marcador está no adaptador do lote e na mensagem de erro do núcleo.
- `process/openapi` e `run/openapi` não foram alterados pelo backend; geração de OpenAPI não conferida.

## 6. O que rodar (quem orquestra, um por vez)

1. `./gradlew --no-daemon spotlessApply` dos projetos abaixo.
2. `testClasses` e depois `test`: `process-cel`, `process-graph`, `process-document`, `process-core`, `process`,
   `task-core`, `task`, `task-consumer`, `task-persistence`, `run-core`, `run`, `run-worker`, `run-persistence`.
3. `pnpm nx test contracts` e `contracts:sync-go` (há exemplos novos).

## Arquivos alterados

- `process-core`: `ChoiceOptionRulesTest`, `FieldCheckRulesTest`, `FieldVisibilityRulesTest`, `FileFieldRulesTest`,
  `GroupFieldRulesTest`
- `process`: `SimulationReaderTest`
- `process-cel`: `GroupRowRulesTest` (novo)
- `process-graph`: `GroupSizeTest` (novo), `GroupFieldRunTest`
- `task-core`: `GroupDecisionUseCasesTest` (novo)
- `task`: `TaskGroupResourceTest` (novo), `HttpFieldCheckerTest`
- `task-persistence`: `TaskItemTest`
- `run-core`: `ProcessRunIncidentsTest`
- `run`: `RunIncidentsResourceTest`
- `run-worker`: `EffectViewsTest`, `MessageBodyTest`
- `run-persistence`: `IncidentItemsTest`, `MigrationItemsTest`
- `packages/contracts`: 5 exemplos novos, 2 na lixeira, `src/check-contracts.spec.ts`
