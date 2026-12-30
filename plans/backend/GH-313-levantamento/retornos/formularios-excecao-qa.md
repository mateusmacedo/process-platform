# Retorno do qa: conferência comum e exceção no incidente (D3, #352)

**Nada de Java foi compilado nem rodado** (sem Gradle, `nx`, `javac` ou JUnit). Importações e assinaturas foram conferidas por leitura, e cada "falha esperada" abaixo é leitura do código, e não execução. Código de produção não foi tocado.

## Defeito achado (leia primeiro)

**As marcas das voltas anteriores se perdem quando a repetição termina por `skip`.**

- `apps/backend/run/worker/.../adapters/in/engine/InterpreterWorkflow.java:1677-1693`: só o `confirm` chama `keepUnchecked` (além da decisão da tarefa).
- As voltas ficam acumuladas em `UncheckedMarks.collected` e só chegam ao dado dentro de `concluded(...)` (`UncheckedMarks.java`).
- O `skip` da última instância passa por `RunRepetitions.terminate` (`RunRepetitions.java:86-95`), que grava o resultado agregado, com o valor não conferido das voltas anteriores, sem marca.
- Pela mesma leitura, `collected[etapa]` sobra e pode marcar uma ativação posterior da mesma etapa (dentro de um Laço). Essa parte não tem teste.
- Teste que deve **falhar hoje**: `theSkipOfTheLastRoundKeepsTheMarksOfTheEarlierOnes` (espera `["observacao"]`; pela leitura, vem vazio).
- Sugestão para o backend: no `skip` aceito, aplicar o acumulado com a lista vazia de chaves novas. Não conferido por execução.

## Divergências

1. **Laço**: o javadoc de `UncheckedMarks` e o pedido falam em "união das voltas no Laço". Pelo código, o nó Laço (`NodeKind.LOOP`) não une: o dado da etapa é substituído a cada volta (`RunFlow.keep`), e a marca vai com ele. Só o "para cada" e a repetição da tarefa (coleções) unem. Parece correto para o dado, e o texto é que precisa de ajuste. Não escrevi teste para o nó Laço.
2. **Endereço da célula**: o retorno D2 diz `grupo.linha.subcampo`; o código usa `grupo/linha/subcampo` (`CellAddress`). Os testes seguem o código.
3. **Justificativa no REST**: o `@Size(10, 500)` de `ResolutionBody.java:49-50` mede o texto cru, e o núcleo mede com `strip()` (`ProcessRun.java:1430`). Um texto de 500 caracteres com espaços nas pontas dá 400 no REST e passaria no núcleo.
4. **Permissão em espaço existente**: o papel de administração é gravado na criação do espaço; quem já existe não recebe `executions:override-check` sozinho. Não conferido em execução.
5. **Volta atrás**: um incidente gravado com `notChecked` ou `override` pode não ser lido pela versão anterior. Não conferido.

## Arquivos

Novos:

- `packages/process-graph/src/test/.../domain/model/DistinctChecksTest.java`
- `packages/field-check-client/src/test/.../client/FieldCheckCallsTest.java`
- `apps/backend/run/core/src/testFixtures/.../service/FakeFieldChecker.java`
- `apps/backend/run/core/src/test/.../service/ResolutionFieldCheckTest.java`
- `apps/backend/run/src/test/.../config/LoggedCheckReportsTest.java`
- `apps/backend/run/src/test/.../adapters/in/rest/RunIncidentCheckResourceTest.java`
- `apps/backend/run/worker/src/test/.../adapters/in/engine/ResolutionInputTest.java`

Alterados:

- `apps/backend/run/core/src/testFixtures/.../service/FakeExecutionEngine.java` (registra as resoluções)
- `apps/backend/run/worker/src/test/.../adapters/in/engine/UncheckedFieldsWorkflowTest.java`
- `apps/backend/run/worker/src/test/.../adapters/in/queue/InboxRoutesForRunTest.java`
- `apps/backend/run/src/test/.../adapters/in/rest/PermissionMatrixTest.java`
- `apps/backend/access/core/src/test/.../domain/model/ValueObjectsTest.java`
- `apps/backend/access/src/test/.../adapters/in/rest/PermissionsResourceTest.java`
- `packages/run-persistence/src/test/.../IncidentItemsTest.java`
- `packages/run-persistence/src/test/.../EventBodiesTest.java`

## Testes e sabotagem de uma linha

Cada sabotagem troca o texto "antes" pelo "depois" no arquivo de produção e derruba os testes citados.

| #   | Arquivo                                    | Antes                                                                        | Depois                                                | Testes que caem, e como                                                                                                                                                         |
| --- | ------------------------------------------ | ---------------------------------------------------------------------------- | ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | `DistinctChecks.java:22`                   | `question.value());`                                                         | `question.address());`                                | `asksTheRepeatedValueOnce...`, `countsTheDistinctValuesAndNotTheAddresses`, `givesTheVerdictBackToEveryAddress...` (pergunta repetida a mais); `theRepeatedValueIsAskedOnce...` |
| 2   | `DistinctChecks.java:21`                   | `question.check().connectionId(), question.check().path(),`                  | `"", "",`                                             | `asksAgainWhenTheConnectionOrThePathIsAnother` (uma pergunta só)                                                                                                                |
| 3   | `DistinctChecks.java:45`                   | `return size() > MAX_VALUES;`                                                | `return size() >= MAX_VALUES;`                        | `takesFiftyDistinctValuesAndNotOneMore`, `takesFiftyDistinctValues`                                                                                                             |
| 4   | `DistinctChecks.java:55`                   | `FieldVerdict.UNAVAILABLE`                                                   | `FieldVerdict.ACCEPTED`                               | `answersOneUnavailableForEachDistinctValue...`, `theCheckerThatDoesNotAnswerInTime...`                                                                                          |
| 5   | `FieldCheckCalls.java:61`                  | `.onFailure(FieldCheckCalls::isLimit)`                                       | `.onFailure(failure -> false)`                        | `raisesTheLimitOfASingleValueAndLogsIt` (vem `unavailable`)                                                                                                                     |
| 6   | `FieldCheckCalls.java:93`                  | `.onFailure(FieldCheckCalls::isLimit)`                                       | `.onFailure(failure -> false)`                        | `raisesTheLimitOfABatchAndLogsIt`                                                                                                                                               |
| 7   | `FieldCheckCalls.java:103-104`             | `"timeout",` (lote)                                                          | `"cancelled",`                                        | `logsTheBatchThatIsGivenUp`                                                                                                                                                     |
| 8   | `FieldCheckCalls.java:71`                  | `"timeout"`                                                                  | `"cancelled"`                                         | `logsTheSingleCheckThatIsGivenUp`                                                                                                                                               |
| 9   | `FieldCheckCalls.java:113`                 | `return FieldVerdict.UNAVAILABLE;`                                           | `return FieldVerdict.ACCEPTED;`                       | `treatsAnAnswerWithoutAKnownVerdictAsUnavailable`                                                                                                                               |
| 10  | `FieldCheckCalls.java:125`                 | `.orElse(FieldVerdict.UNAVAILABLE))`                                         | `.orElse(FieldVerdict.ACCEPTED))`                     | `treatsAnUnknownItemOfTheBatchAsUnavailable`                                                                                                                                    |
| 11  | `FieldCheckCalls.java:119`                 | `\|\| reply.results().size() != distinct`                                    | `\|\| false`                                          | `treatsABatchWithoutOneVerdictPerValueAsUnanswered`                                                                                                                             |
| 12  | `FieldCheckCalls.java:138`                 | `return FieldVerdict.UNAVAILABLE;`                                           | `return FieldVerdict.ACCEPTED;`                       | `treatsARefusalOfTheWorker...`, `treatsAnyOtherFailure...`                                                                                                                      |
| 13  | `FieldCheckCalls.java:145`                 | `FieldVerdict.UNAVAILABLE`                                                   | `FieldVerdict.ACCEPTED`                               | `treatsAFailedBatchAsUnanswered...`, `treatsABatchWithoutResultsAsUnanswered`                                                                                                   |
| 14  | `RequestResolution.java:90`                | `granted.require(RunPermission.OVERRIDE_CHECK);`                             | `granted.require(REQUIRED);`                          | `theOverrideNeedsItsOwnPermission...`, `theExceptionIsForbiddenWithoutItsPermission`                                                                                            |
| 15  | `RequestResolution.java:130`               | `.ifPresent(override -> reports.overridden(...`                              | `.ifPresent(override -> {});` (as três linhas)        | `theOverrideRecordsTheBarredFields...`                                                                                                                                          |
| 16  | `FieldVerdicts.java:45`                    | `if (check.check().blocksWhenUnavailable()) {`                               | `if (false) {`                                        | `anUnansweredFieldThatBlocksStops...`                                                                                                                                           |
| 17  | `FieldVerdicts.java:44`                    | `notChecked.add(check.address());`                                           | (remover)                                             | `anUnansweredFieldThatAllowsIsRecordedAsNotChecked`                                                                                                                             |
| 18  | `FieldVerdicts.java:56`                    | `if (barred.isEmpty()) {`                                                    | `if (false) {`                                        | `theOverrideOfAConfirmationWithNothingBarredIsInvalid`                                                                                                                          |
| 19  | `ProcessRun.java:1426`                     | `request.kind() != ResolutionKind.CONFIRM`                                   | `false`                                               | `theOverrideOnlyFitsTheConfirmation`                                                                                                                                            |
| 20  | `ProcessRun.java:1430`                     | `.strip().length();`                                                         | `.length();`                                          | `theJustificationHasFromTen...` (`"         a"` passa no núcleo)                                                                                                                |
| 21  | `ProcessRun.java:1432`                     | `length > CheckOverride.MAX_JUSTIFICATION`                                   | `length >= CheckOverride.MAX_JUSTIFICATION`           | `theLongestJustificationIsAccepted`                                                                                                                                             |
| 22  | `PendingChecks.java:105`                   | `> MAX_LENGTH`                                                               | `> MAX_LENGTH * 10`                                   | `aValueThatIsNotTextOrIsTooLong...`                                                                                                                                             |
| 23  | `PendingChecks.java:51`                    | `if (hidden.contains(field.id())) {`                                         | `if (false) {`                                        | `theHiddenFieldAndTheHiddenCellAreNotChecked`                                                                                                                                   |
| 24  | `LoggedCheckReports.java:41`               | `metrics.count(MetricLines.FIELD_CHECK_OVERRIDES, fields,`                   | `metrics.count(MetricLines.FIELD_CHECK_OVERRIDES, 1,` | `warnsAboutTheExceptionAndCounts...`                                                                                                                                            |
| 25  | `ErrorMapper.java:54`                      | `case TOO_MANY_CHECKS -> TOO_MANY_REQUESTS;`                                 | `case TOO_MANY_CHECKS -> BAD_REQUEST;`                | `theLimitOfTheCheckerAnswersTooManyRequests`                                                                                                                                    |
| 26  | `IncidentResolutionRequestedRoute.java:75` | `.distinct()`                                                                | (remover)                                             | `joinsWhatWasNotAnsweredAndWhatTheExceptionPassedWithoutRepeating`                                                                                                              |
| 27  | `ResolutionInput.java:24`                  | `@JsonInclude(JsonInclude.Include.NON_EMPTY)`                                | `@com.fasterxml.jackson.annotation.JsonIgnore`        | `keepsTheUncheckedFieldsThroughTheHistory`                                                                                                                                      |
| 28  | `UncheckedMarks.java`                      | `\|\| address.startsWith(field.id() + "/");`                                 | `\|\| false;`                                         | `theConfirmationOfAnIncidentMarksTheFieldAndTheCell`, `theDecisionOfATaskMarksTheUncheckedCell`                                                                                 |
| 29  | `UncheckedMarks.java`                      | `collected.computeIfAbsent(ref, any -> new LinkedHashSet<>()).addAll(keys);` | `collected.put(ref, new LinkedHashSet<>(keys));`      | `theConfirmationOfTheLastRoundJoinsTheMarksOfTheRounds`                                                                                                                         |
| 30  | `InterpreterWorkflow.java:1677`            | `ResolutionInput.CONFIRM.equals(resolution.kind())`                          | `!ResolutionInput.FAIL.equals(resolution.kind())`     | `theRetryOfAnIncidentMarksNothingOfItsOwn`                                                                                                                                      |
| 31  | `RunParts.java:325`                        | `resolution.notChecked().isEmpty() ? null : resolution.notChecked(),`        | `null,`                                               | `keepsWhatTheResolutionPassedWithoutTheCheck`                                                                                                                                   |
| 32  | `EventBodies.java:407`                     | `.ifPresent(used -> body.set("override", JsonText.tree(used)));`             | `.ifPresent(used -> {});`                             | `writesWhatPassedWithoutTheCheckInTheRequestedResolution`                                                                                                                       |
| 33  | `Permission.java:30`                       | `"executions:override-check"`                                                | `"executions:overridecheck"`                          | `ValueObjectsTest`, `PermissionsResourceTest`                                                                                                                                   |

Testes sem sabotagem própria na tabela (guardas de contrato ou de caminho feliz): `sendsOneValue...`, `sendsTheBatchInOrder...`, `asksNothingBeforeSomeoneSubscribes`, `aRefusedValueStops...`, `aRefusedValueAnswersTheFields...`, `theShortestJustificationIsEnough`, `theCellsOfAGroup...`, `anEmptyValueIsNotSent...`, `refusesFiftyOneDistinctValuesWithoutCalling`, `moreThanFiftyDistinctValuesAreInvalid`, `anotherKindOfResolutionAsksNothing`, `aResolvedIncidentIsRefused...`, `theDisputedWriteDoesNotAsk...`, `theConfirmationWithoutVerdicts...`, `theExceptionIsRecordedOnce...`, `refusesTheJustificationOutOfTheSize`, `warnsAboutTheRefusal...`, `aResolutionWithoutExceptionOrSilence...`, `leavesTheEmptyFieldOut...`, `leavesTheCheckOutOfAResolutionWithoutIt`, `PermissionMatrixTest`.

## Replay de histórico antigo

Não criei histórico novo. `histories/script-incident.json` e `end-results.json` têm `confirm` gravado sem `uncheckedFields`, e o `RecordedHistoriesReplayTest` existente já os repete. Nenhum JSON foi forjado.

## Decisões

| Questão                                            | Opções                                | Escolhida e porquê                                                                                                        |
| -------------------------------------------------- | ------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| Regex do código de permissão em `ValueObjectsTest` | manter `[a-z]+:[a-z]+`; aceitar hífen | Aceitar hífen (`(-[a-z]+)*`): o código novo tem hífen, e a regex só existe no teste. Alterei um teste existente por isso. |
| Histórico antigo                                   | forjar JSON; reusar os gravados       | Reusar: forjado não prova o que o Temporal grava.                                                                         |
| Teste que expõe o defeito do `skip`                | só relatar; deixar o teste vermelho   | Deixar: é o critério para a correção. A suíte do `run-worker` fica vermelha até lá.                                       |
| Testes de `skip` e `retry`                         | sobre tarefa simples; sobre repetição | Repetição: na tarefa simples não há dado a marcar, e o teste passaria com qualquer código.                                |
| Idempotência da exceção                            | testar no caso de uso; no REST        | No REST: a repetição é reconhecida pelo recibo em `Commands.run`; no caso de uso, repetir dá `incident_resolved`.         |

## Não provado

- Nada foi executado.
- "Erro sem captura não marca": o incidente do erro sem captura não tem formulário (`EffectViews.java:150`), e o `fail` sem captura sai antes de `keepUnchecked`. Não vi como observar a marca por teste.
- Nó Laço (divergência 1) e o resíduo de `collected` numa volta posterior.
- `skip` no "para cada" (o bloco não tem prazo de atendimento).
- "`retry` não lê a execução a mais".
- Partida do `task` e do `run` com o cliente REST vindo da lib.

## O que rodar (orquestrador)

O lockfile de `packages/field-check-client` está incompleto para os testes.

```bash
./gradlew resolveAndLockAll --write-locks
./gradlew -Pruntime=container :run:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :task:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 classes testClasses
./gradlew spotlessApply
./gradlew :process-graph:test :field-check-client:test :task-persistence:test :task-core:test :task:test \
  :run-core:test :run:test :run-worker:test :run-persistence:test :access-core:test :access:test
```

## Depende de outro papel

- backend: o defeito do `skip`.
- arquiteto ou dono dos docs: o texto do "Laço" (divergência 1).
