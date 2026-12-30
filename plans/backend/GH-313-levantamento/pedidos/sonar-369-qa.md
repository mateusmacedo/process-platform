# Pedido ao qa: cobertura e achados do Sonar no PR #369, testes

Valem as `regras-comuns.md`, com a worktree `GH-353`. Um backend corrige o código de produção ao mesmo tempo e troca nomes de método nos testes que os chamam (`S6213`): não renomeie nada disso.

## 1. Cobertura do código novo

O código novo tem 89,8%, e a meta é acima de 90% em linhas e em ramos; mire 95%. Os casos de uso do histórico do rascunho e dos conjuntos de exemplo só têm teste pela API: escreva os testes do **núcleo**, com os dublês que já existem, provando comportamento (permissão, posse, limite, validade, revisão velha, repetição com a mesma chave, chave com outro pedido, disputa), e não linha por linha. No painel, os leitores de contrato e o dublê da API ganham os casos de resposta malformada e de recusa. Sem teste que só executa sem conferir.

Faltas, por arquivo:

- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/RestoreRevision.java`: 50 linhas, 2 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ReplaceSampleSet.java`: 35 linhas, 2 ramos
- `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/DynamoDefinitions.java`: 28 linhas, 8 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/CreateSampleSet.java`: 30 linhas, 0 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/RemoveSampleSet.java`: 27 linhas, 2 ramos
- `apps/frontend/backoffice/src/shared/api/sample-set-contract.ts`: 10 linhas, 18 ramos
- `apps/frontend/backoffice/src/shared/api/process-api-fake.ts`: 14 linhas, 13 ramos
- `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/DynamoReceipts.java`: 15 linhas, 8 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/SampleData.java`: 11 linhas, 10 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ReadRevision.java`: 18 linhas, 0 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ReadSampleSet.java`: 16 linhas, 0 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ListSampleSets.java`: 16 linhas, 0 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/PageRevisions.java`: 14 linhas, 0 ramos
- `apps/frontend/backoffice/src/shared/api/sample-set-fake.ts`: 3 linhas, 8 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/SampleSet.java`: 11 linhas, 0 ramos
- `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/ReceiptItems.java`: 4 linhas, 6 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/editor-layout.tsx`: 2 linhas, 6 ramos
- `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/S3DraftDocuments.java`: 8 linhas, 0 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/CompareRevisions.java`: 7 linhas, 1 ramos
- `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SampleSetReader.java`: 3 linhas, 4 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/SampleSetId.java`: 5 linhas, 2 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ChangeConnection.java`: 2 linhas, 5 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-samples.tsx`: 3 linhas, 3 ramos
- `apps/frontend/backoffice/src/instrumentation-client.ts`: 3 linhas, 2 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/draft-history-table.tsx`: 2 linhas, 3 ramos
- `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/DirectoryFailures.java`: 1 linhas, 4 ramos
- `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/MigrationWrites.java`: 2 linhas, 2 ramos
- `apps/frontend/backoffice/src/shared/api/sample-set-requests.ts`: 2 linhas, 2 ramos
- `apps/frontend/backoffice/src/shared/api/process-contract-readers.ts`: 1 linhas, 3 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/sample-set-actions.ts`: 2 linhas, 2 ramos
- `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/DynamoSampleSets.java`: 1 linhas, 3 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/StoredSampleSet.java`: 4 linhas, 0 ramos
- `tools/ai/check-openapi-success.mjs`: 1 linhas, 2 ramos
- `tools/ai/check-idempotency.mjs`: 1 linhas, 2 ramos
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/process-start.tsx`: 2 linhas, 1 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/use-sample-sets.ts`: 1 linhas, 2 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/use-revision-restore.ts`: 1 linhas, 2 ramos
- `apps/frontend/backoffice/src/app/(painel)/processos/use-editor-services.ts`: 3 linhas, 0 ramos
- `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/DirectoryConsultation.java`: 2 linhas, 1 ramos
- `apps/backend/process/core/src/main/java/dev/processplatform/process/core/ProcessError.java`: 3 linhas, 0 ramos
- `apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/WorkspaceGroupsResource.java`: 0 linhas, 3 ramos

## 2. Achados nos testes

- `java:S1612` `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoMigrationReceiptsTest.java:238`: Replace this lambda with method reference 'this::found'.
- `java:S1612` `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/DynamoReceiptsTest.java:96`: Replace this lambda with method reference 'this::find'.
- `go:S3776` `apps/backend/backoffice-bff/cmd/backoffice-bff/process_draft_routes_test.go:13`: Refactor this method to reduce its Cognitive Complexity from 24 to the 15 allowed.
- `java:S5778` `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/MigrationIdempotencyUseCasesTest.java:195`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S9068` `apps/backend/run/src/test/java/dev/processplatform/run/adapters/out/persistence/MigrationFakes.java:27`: Replace "@Singleton" by "@ApplicationScoped" or add a comment indicating why "@Singleton" is necessary.
- `java:S9068` `apps/backend/run/src/test/java/dev/processplatform/run/adapters/out/persistence/MigrationFakes.java:48`: Replace "@Singleton" by "@ApplicationScoped" or add a comment indicating why "@Singleton" is necessary.
- `java:S5778` `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/FieldCheckUseCasesTest.java:368`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S1128` `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/DraftRevisionsResourceTest.java:12`: Remove this unused import 'org.junit.jupiter.api.Assertions.assertTrue'.
- `java:S1612` `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/KeyedRequestsTest.java:356`: Replace this lambda with method reference 'Taken::id'.
- `java:S5785` `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/DynamoReceiptsTest.java:48`: Use assertEquals instead.
- `java:S5785` `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/DynamoReceiptsTest.java:84`: Use assertEquals instead.
- `java:S5778` `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/ConcurrentCommandsTest.java:191`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S5778` `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/ConcurrentCommandsTest.java:214`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S5778` `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/ConcurrentCommandsTest.java:225`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S5778` `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/ConcurrentCommandsTest.java:236`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S5778` `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/ConcurrentCommandsTest.java:247`: Refactor the code of the lambda to have only one invocation possibly throwing a runtime exception.
- `java:S1117` `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/FieldCheckUseCasesTest.java:262`: Rename "asked" which hides the field declared at line 71.

Pode rodar um arquivo do Vitest ou o `go test` de um serviço, pelo `heavy-run`. Java não se roda: diga o que rodar, e a sabotagem de uma linha que derruba cada teste novo do núcleo.

Retorno: `../retornos/sonar-369-qa.md`.
