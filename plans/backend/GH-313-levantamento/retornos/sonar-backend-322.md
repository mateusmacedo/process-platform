# Sonar do PR #367: retorno do backend

São 36 achados de Java fora de `src/test`: 35 corrigidos e 1 julgado falso positivo (S1135). **Nada foi compilado nem testado**: o Gradle é de quem orquestra.

## O que o qa precisa ajustar (assinaturas que mudaram)

| Antes                                                                                                           | Depois                                                                                                                                                         |
| --------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `WorkspaceClosures.record(WorkspaceClosure)` (portas de `board`, `integration` e `run`)                         | `markClosed(WorkspaceClosure)`. Os três `InMemoryWorkspaceClosures` e os testes já usam esse nome na worktree                                                  |
| `new CreateInboundIntegration(grants, integrations, receipts, clients, clock, newId, ingestScope[, orphans])`   | `new CreateInboundIntegration(grants, integrations, receipts, new CreateInboundIntegration.ClientProvisioning(clients, ingestScope[, orphans]), clock, newId)` |
| `new MigrationConductor(runs, records, lookups, engine, batchAdvance, clock, timings, deletedWorkspaces)`       | `new MigrationConductor(runs, new MigrationConductor.Tracking(records, batchAdvance), lookups, engine, clock, timings, deletedWorkspaces)`                     |
| `useCases.migrationConductor(runs, records, lookups, engine, batchAdvance, clock, settings, deletedWorkspaces)` | `useCases.migrationConductor(runs, tracking, lookups, engine, clock, settings, deletedWorkspaces)`                                                             |

Chamadas de teste a ajustar:

- `CreateInboundIntegrationTest` (`integration-core`), perto das linhas 38 e 188.
- `MigrationRoutesTest` (`run-worker`), linhas 88 e 287.
- `DeletedWorkspaceWiringTest` (`run-worker`), linha 213.
- `MigrationBatchEndToEndTest` (`run-core`), linha 98.
- `MigrationConductorTest` (`run-core`), linha 406.

## Achados e o que mudou

| Regra | Qtde. | O que mudou                                                                                                                                                                                                                        |
| ----- | ----- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| S6213 | 6     | `record` virou `markClosed` nas três portas e nos três `DynamoWorkspaceClosures`, com as chamadas em `ShutDownBoardWorkspace`, `ShutDownWorkspace` e `WorkspaceDeletedRoute`                                                       |
| S1612 | 9     | Referências de método, na forma que o Sonar sugere (`GetItemResponse` importado nos três adaptadores)                                                                                                                              |
| S1192 | 6     | `InboxHandler`: constante `DETAIL`. Persistência do `integration`: `REVISION_ATTRIBUTE` e `EXPECTED_REVISION` em `IntegrationWrites`, e `REVISION_UNCHANGED` nas duas classes. As expressões do DynamoDB ficam com o mesmo texto   |
| S1905 | 4     | Casts removidos. `Uni.onFailure(Class<E>)` do Mutiny 3.3.0 já entrega o tipo (conferido com `javap`)                                                                                                                               |
| S1117 | 1     | `InterpreterWorkflow.startChild`: o parâmetro do lambda `failure` virou `childFailure`                                                                                                                                             |
| S107  | 3     | Os dois records da tabela acima; o produtor `migrationTracking` é `@Singleton`, como o `migrationPlanLookups`                                                                                                                      |
| S3398 | 3     | `cleanedName`, `cleanedResource` e `cleanedScope` foram para `CleanedSpanData`, junto com `httpName` (e o `WHY:` dele), que só o `cleanedName` usa. Locais renomeados para não sombrear campos (`cleaned`, `spanName`, `original`) |
| S6353 | 1     | `"/[0-9]+"` virou `"/\\d+"`                                                                                                                                                                                                        |
| S1128 | 1     | `import java.util.List` removido do `OutboxFacts`                                                                                                                                                                                  |
| S9068 | 1     | `TraceCleaning` passou a `@ApplicationScoped`                                                                                                                                                                                      |
| S1135 | 1     | **Não alterado**, ver abaixo                                                                                                                                                                                                       |

## Não corrigido: S1135 em `SpanCleaning`

O Sonar lê como TODO a palavra portuguesa "todo" no `WHY:` de `CleanedSpanData` ("marcaria todo span"). Não há tarefa pendente ali. Não suprimi nem marquei o achado, e não reescrevi o comentário, porque o pedido proíbe trocar o texto só para calar a regra. Se você aceitar trocar "todo span" por "cada span", a decisão é sua.

## Decisões

| Questão                                   | Opções                                                                                          | Escolhida e porquê                                                                                                                                                                                            |
| ----------------------------------------- | ----------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Nome no lugar de `record`                 | `markClosed`; `close`; `register`                                                               | `markClosed`: faz par com `isClosed` e com "Grava a marca" do Javadoc da porta. É o nome que os testes da worktree já usam                                                                                    |
| Agrupamento em `CreateInboundIntegration` | emissão do client (`clients`, `ingestScope`, `orphans`); `clock` e `newId`                      | Emissão do client: os três só existem para criar, apagar e avisar do client de máquina. Os dois construtores viraram um, e o padrão sem aviso de órfão passou para o record                                   |
| Agrupamento no `MigrationConductor`       | `records` e `batchAdvance`; `clock` dentro de `Timings`; `runs`, `engine` e `deletedWorkspaces` | `records` e `batchAdvance` (acompanhamento da migração), no padrão de `PlanLookups`. Reduz o construtor e o produtor para 7                                                                                   |
| Onde ficam as constantes de revisão       | em cada classe; em `IntegrationWrites`                                                          | `IntegrationWrites`, que já guarda `RECEIPT_ABSENT` e serve às duas classes                                                                                                                                   |
| S9068                                     | `@ApplicationScoped`; manter `@Singleton` com justificativa                                     | `@ApplicationScoped`: o bean não tem estado e não achei motivo para `@Singleton`. A documentação do Quarkus consultada não fala do escopo do customizer: **não conferido**, validar no teste da lib `tracing` |

## O que rodar

- `spotlessApply` e `testClasses` em: `board-core`, `board-consumer`, `board-persistence`, `integration`, `integration-core`, `integration-consumer`, `integration-persistence`, `run-core`, `run-worker`, `run-persistence` e `tracing`. Há linhas acima de 80 colunas que o Spotless vai quebrar.
- `testClasses` só fecha depois do ajuste do qa nas chamadas acima.
- Testes de `tracing`, `integration` e `run` (núcleo e worker). O `QuarkusTest` do `run-worker` e das APIs confere a injeção do `Tracking` e o `TraceCleaning` com o escopo novo.
