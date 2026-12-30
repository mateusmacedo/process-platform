# qa: cobertura e achados do Sonar no PR #369 (testes)

Nada de Java foi compilado nem rodado. `go test` e Vitest rodaram pelo `heavy-run`.

## Arquivos alterados pelo qa

Novos:

- `apps/backend/process/core/src/test/java/.../application/service/SampleSetUseCasesTest.java`
- `apps/backend/process/core/src/test/java/.../application/service/DraftHistoryUseCasesTest.java`
- `apps/backend/process/core/src/test/java/.../domain/model/SampleDataTest.java`
- `apps/frontend/backoffice/src/shared/api/sample-set-contract.spec.ts`
- `apps/frontend/backoffice/src/shared/api/sample-set-requests.spec.ts`
- `apps/frontend/backoffice/src/shared/api/sample-set-fake.spec.ts` (inclui as revisões do `process-api-fake`)

Alterados:

- `process-core`: `ConcurrentCommandsTest` (5 `S5778` e 1 teste de disputa), `PermissionsTest` (8 comandos novos e 1 teste), `RepeatedSecretRemovalTest` (1 teste)
- `process`: `DynamoReceiptsTest` (`S5785`, `S1612` e 5 testes), `DynamoDefinitionsTest` (4 testes), `KeyedRequestsTest` (`S1612`), `DraftRevisionsResourceTest` (`S1128`)
- `run-core`: `MigrationIdempotencyUseCasesTest` (`S5778`)
- `run`: `MigrationFakes` (`S9068`)
- `run-persistence`: `DynamoMigrationReceiptsTest` (`S1612`)
- `task-core`: `FieldCheckUseCasesTest` (`S5778`, `S1117`)
- `task-persistence`: `DynamoFieldCheckReceiptsTest` (teste do `S2259`)
- `backoffice-bff`: `process_draft_routes_test.go` (`S3776`)

Os outros arquivos modificados na worktree (incluindo os `testFixtures` renomeados) são do backend.

## Conferido

- `go test ./cmd/backoffice-bff/`: passou. `gofmt -l`: vazio.
- Vitest dos três specs novos: 20 testes passam. `biome check` neles: sem correção.
- Os specs cobrem código que já existe, então não houve passo vermelho. Os testes Java não foram rodados: não há prova de que compilam, passam ou falham sob sabotagem.

## O que rodar

1. `./gradlew --no-daemon spotlessApply` em `process-core`, `process`, `run-core`, `run`, `run-persistence`, `task-core` e `task-persistence` (a ordem dos imports novos pode mudar).
2. `testClasses` e `test` nos mesmos projetos. `process-core` primeiro.
3. Nova análise do Sonar no PR.

## Sabotagem de uma linha por teste novo do núcleo

Caminhos a partir de `process/core/src/main/java/dev/processplatform/process/core`. Cada sabotagem deve derrubar o teste citado; não foi executada.

`SampleSetUseCasesTest`:

| Teste                                              | Sabotagem                                                                                                                    |
| -------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| `createsTheSetWithItsAuthor...`                    | `CreateSampleSet`: trocar a revisão `1` por `2`                                                                              |
| `answersTheRepeatedCreation...`                    | `KeyedCommand:70`: tirar o `replayed.run()`                                                                                  |
| `refusesTheCreationKeyUsedByAnotherRequest`        | `KeyedCommand.receipt`: tirar a comparação do hash (devolver o recibo com `context.requestHash()`)                           |
| `answersTheCreationThatWasWrittenBeforeTheFailure` | `KeyedCommand:64`: tirar o `recoverWithUni`                                                                                  |
| `keepsTheRefusalOfTheStore...`                     | `KeyedCommand:64`: recuperar com sucesso vazio em vez de propagar. A regra do nome é do dublê: o teste só prova a propagação |
| `listsTheSetsOfTheProcess...`                      | `ListSampleSets:44`: tirar o `sorted`                                                                                        |
| `doesNotFindTheSetThroughAnotherProcess`           | `ReadSampleSet:49`: passar um processo fixo. A posse é decidida no dublê e, em produção, no adaptador                        |
| `refusesEveryOperationOnAMissingProcess`           | qualquer `ProcessLookup` dos cinco casos de uso: removê-lo                                                                   |
| `replacesTheSetOverTheReadRevision...`             | `ReplaceSampleSet:81`: `read.revision()` sem o `+ 1`                                                                         |
| `refusesToReplaceOverAStaleRevision`               | `ReplaceSampleSet:76`: remover o `if`                                                                                        |
| `answersTheRepeatedReplacement...`                 | `ReplaceSampleSet`: ignorar o `KeyedCommand`                                                                                 |
| `refusesToReplaceOrRemoveASetThatDoesNotExist`     | `SampleSetLookup:24`: tirar o `ifNull().failWith`                                                                            |
| `removesTheSetAndAnswersTheRepetition...`          | `RemoveSampleSet`: ignorar o `KeyedCommand`                                                                                  |
| `refusesToRemoveOverAStaleRevision`                | `RemoveSampleSet:64`: remover o `if`                                                                                         |

`DraftHistoryUseCasesTest`:

| Teste                                                           | Sabotagem                                                              |
| --------------------------------------------------------------- | ---------------------------------------------------------------------- |
| `readsAPastRevision...`                                         | `ReadRevision`: ler o documento da revisão atual                       |
| `doesNotFindARevisionOrAProcess...`                             | `RevisionLookup:20`: tirar o `ifNull().failWith`                       |
| `pagesTheHistory...`                                            | `PageRevisions:38`: passar `null` no cursor                            |
| `restoresARevisionAsANewOne...`                                 | `RestoreRevision:108`: tirar o `restoring`                             |
| `refusesToRestoreOverADraft...`                                 | `RestoreRevision:92`: remover o `if`                                   |
| `answersTheRepeatedRestore...` / `refusesTheRestoreKey...`      | `RestoreRevision`: ignorar o `KeyedCommand`                            |
| `dropsTheCopiedDocument...`                                     | `RestoreRevision:113`: trocar o `Leftovers...` pelo `saveDraft` direto |
| `keepsTheCopiedDocument...`                                     | `Leftovers`: descartar em qualquer falha (`onFailure()` sem tipo)      |
| `comparesAPastRevision...` / `refusesToCompareWithARevision...` | `CompareRevisions:84`: remover o ramo `r`                              |

Demais:

| Teste                                                  | Sabotagem                                                                            |
| ------------------------------------------------------ | ------------------------------------------------------------------------------------ |
| `SampleDataTest`                                       | `SampleData:32`, `:35`, `:38` (trocar `>` por `>=`), `SampleSet:34`, `SampleSetId:9` |
| `PermissionsTest` (os dois)                            | a linha `require(ProcessPermission...)` de qualquer dos casos de uso novos           |
| `keepsTheSecretWhenAChangeThatDoesNotDropItIsRepeated` | `ChangeConnection:87`: tirar o `!command.changes().removeSecret()`                   |
| `keepsTheSecretOfTheChangeThatWon...`                  | `ChangeConnection:147`: tirar `current.secretConfigured()`                           |

## Decisões

1. **Conjuntos de exemplo no teste, e não no `Scenario`.** Opções: campo no `Scenario`; instância na classe. Escolhida: na classe, porque só ela usa (rule `file-organization`).
2. **Falha depois da gravação.** Opções: estender o `Race` do `ConcurrentCommandsTest`; subclasse local do dublê. Escolhida: subclasse local, menor.
3. **`S9068`.** Opções: `@ApplicationScoped`; comentário que justifica o `@Singleton`. Escolhida: comentário, que o próprio achado aceita e não muda o comportamento sem Gradle para provar.
4. **`S3776` no Go.** Opções: extrair só as verificações; extrair o tipo do caso, o pedido e as verificações. Escolhida: a segunda.
5. **Alvo dos testes.** Usei as linhas descobertas do próprio Sonar do PR (`get_file_coverage_details`, `pullRequest=369`).
6. **`tools/ai/check-openapi-success.mjs` e `check-idempotency.mjs`** (1 linha e 2 ramos cada). Não mexi: as regras comuns dão `tools/**` com os testes ao devops.

## O que não ficou coberto

- Painel: `editor-layout.tsx`, `simulation-samples.tsx`, `instrumentation-client.ts`, `draft-history-table.tsx`, `sample-set-actions.ts`, `process-start.tsx`, `use-sample-sets.ts`, `use-revision-restore.ts`, `use-editor-services.ts` e `process-contract-readers.ts`.
- Java: `S3DraftDocuments`, `DynamoSampleSets`, `ReceiptItems`, `SampleSetReader`, `DirectoryFailures`, `DirectoryConsultation`, `MigrationWrites` e os 3 ramos do `WorkspaceGroupsResource`.
- São poucas linhas. A estimativa de passar de 95% no código novo **não foi medida**: só a nova análise do Sonar confirma.
- `S2259`: o caso "com `result` e sem `verdict`", que o backend relata como ainda sujeito a NPE, segue sem teste.
