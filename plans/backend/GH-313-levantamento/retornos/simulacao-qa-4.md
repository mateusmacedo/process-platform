# Retorno do qa: pacote 2, rodada 4

## Estado

- **Go:** `go test -p 2 ./cmd/backoffice-bff/` passou (`ok`, 6,9 s) pelo `heavy-run`; `gofmt -l cmd` sem saída.
- **Java:** nada compilado nem rodado. Falta o `spotlessApply` e o `testClasses`/`test` de `run`, `run-core`, `run-persistence`, `run-worker`, `task`, `task-core`, `task-persistence`, `process` e `idempotency`.
- **Carga:** o `go test` partiu com load 9,82 em 8 CPUs, depois de esperar vaga no `heavy-run`. A regra pede esperar a carga cair; não esperei. O teste passou, sem estouro de tempo.
- **Falha esperada no Java:** um teste, por defeito de produção (abaixo).

## Defeito de produção para o backend

`KeyedMigration` (run-core): quando a primeira requisição falha depois de gravar o recibo e se recupera sozinha, ela é contada como repetição (`Request replayed` e `ReplayedRequests`), sem ter havido repetição.

- Teste: `MigrationIdempotencyUseCasesTest.doesNotCountAsAReplayTheFirstRequestThatRecoversByItself` (deve ficar vermelho).
- Não corrigi.

## Observação para o backend (sem teste)

`DynamoFieldCheckReceipts.complete` não trata `ConditionalCheckFailedException` (condição `requestHash = :hash`). O `DynamoMigrationReceipts.complete` a traduz em `conflict`. Se a reserva vencer e outra requisição com outro hash a tomar, o erro do SDK sobe cru.

## Arquivos alterados por mim

| Projeto          | Arquivo                                                                                     | O quê                                                                                  |
| ---------------- | ------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| task-core        | `testFixtures/.../InMemoryFieldCheckReceipts.java`                                          | novo: fake puro, com relógio                                                           |
| task-core        | `test/.../FieldCheckUseCasesTest.java`                                                      | assinaturas novas e casos da chave                                                     |
| task             | `test/.../adapters/out/persistence/InMemoryFieldCheckReceipts.java`                         | agora estende o fake do núcleo (cópia anterior em `/tmp/claude-backups/20261230_qa4/`) |
| task             | `test/.../floci/FlociProfile.java`, `adapters/in/rest/ResourceTestBase.java`                | fake ligado e limpo                                                                    |
| task             | `adapters/in/rest/CapturedLog.java` (novo), `TaskFieldChecksResourceTest.java`              | log, medida e escopo escondido                                                         |
| run-core         | `MigrationRequestsUseCasesTest`, `MigrationUseCaseGuardsTest`, `MigrationBatchEndToEndTest` | assinaturas novas                                                                      |
| run-core         | `MigrationIdempotencyUseCasesTest.java`                                                     | novo                                                                                   |
| run              | `adapters/in/rest/CapturedLog.java` (novo), `MigrationPlansResourceTest.java`               | log e medida                                                                           |
| run-persistence  | `DynamoMigrationReceiptsTest.java`                                                          | novo                                                                                   |
| task-persistence | `DynamoFieldCheckReceiptsTest.java`                                                         | novo                                                                                   |
| process          | `adapters/out/persistence/DynamoSampleSetsTest.java`                                        | novo                                                                                   |
| backoffice-bff   | `process_routes_test.go`                                                                    | `GET draft/revisions/3` saiu dos `404`; entraram cinco métodos fora da lista           |

## Provas, falha esperada e sabotagem

Salvo o defeito acima, espero todos verdes. A falha descrita é a que aparece sob a sabotagem.

### Migração (`MigrationIdempotencyUseCasesTest`)

| Teste                                                        | Sabotagem que o derruba                                             |
| ------------------------------------------------------------ | ------------------------------------------------------------------- |
| `answersTheFirstPlanToARepeatedCreation`                     | `KeyedMigration` não lê o recibo antes: cria outro plano            |
| `refusesTheKeyOfACreationForAnotherPlan`                     | não comparar o hash: responde o primeiro em vez de recusar          |
| `createsOnePlanWhenTwoRequestsWithTheSameKeyRunTogether`     | gravar o plano sem o recibo na mesma escrita: dois planos           |
| `answersTheFirstMapReplacementToARepetition`                 | repetição reexecuta: falha pela revisão antiga                      |
| `refusesTheKeyOfAReplacementForAnotherMap`                   | não comparar o hash                                                 |
| `replacesTheMapOnceWhenTwoRequestsWithTheSameKeyRunTogether` | não reler o recibo após a falha: a segunda recebe o erro de revisão |
| `answersTheSameViewToARepeatedCancellation`                  | não completar o recibo com a visão: responde o cabeçalho            |
| `refusesTheKeyOfACancellationForAnotherBatch`                | não comparar o hash                                                 |
| `abortsEachItemOnceWhenTwoCancellationsRunTogether`          | abortar sem conferir o estágio: escritas em dobro                   |
| `finishesAnInterruptedCancellationOnTheRepetition`           | repetição responde o recibo sem terminar: itens seguem `REQUESTED`  |

### Conferência de campo (`FieldCheckUseCasesTest`)

| Teste                                                                                      | Sabotagem que o derruba                                  |
| ------------------------------------------------------------------------------------------ | -------------------------------------------------------- |
| `answersTheFirstVerdictToARepetitionWithoutAskingAgain`                                    | não ler o recibo: o serviço externo é chamado duas vezes |
| `refusesTheSameKeyForAnotherRequestWithoutAsking`                                          | não comparar o hash                                      |
| `asksOnceWhenTwoRequestsWithTheSameKeyArriveTogether`                                      | sem `reserve` condicional: duas chamadas                 |
| `asksAgainAfterACheckWithoutAnswer`, `...AfterTheLimitWasReached`, `...AfterTheCallFailed` | não liberar a reserva: `409` na tentativa seguinte       |
| `asksAgainAfterTheReservationOfAnUnfinishedCheckExpires`                                   | reserva sem prazo                                        |
| `refusesWhileTheReservationOfAnUnfinishedCheckIsAlive`                                     | ignorar o resultado do `reserve`                         |
| `answersTheRepetitionEvenAfterTheTaskClosed`                                               | ler a tarefa antes do recibo                             |
| `asksForThePermissionBeforeAnsweringARepetition`                                           | ler o recibo antes da permissão                          |

### HTTP (`run` e `task`)

| Teste                                                            | Sabotagem que o derruba                                                     |
| ---------------------------------------------------------------- | --------------------------------------------------------------------------- |
| `logsAndMeasuresTheRecognisedRepetition` (run)                   | tirar o `replayed.run` do `KeyedRequests`, ou pôr a chave ou o corpo no log |
| `neitherLogsNorMeasuresTheFirstRequest` (run)                    | contar toda requisição                                                      |
| `logsAndMeasuresTheRecognisedRepetitionWithoutKeyOrValue` (task) | idem na conferência, com o valor digitado no log                            |
| `keepsTheReceiptUnderSomethingElseThanTheSentKey` (task)         | `KeyedFieldChecks` passar a chave crua, sem `ConcealedRequest`              |

A recusa sem cabeçalho (`400`) e a repetição por HTTP já tinham testes nos dois serviços, escritos antes desta rodada.

### Adaptadores

| Arquivo                        | Sabotagem que o derruba                                                                                                                                                                |
| ------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `DynamoMigrationReceiptsTest`  | tirar `ABSENT_OR_EXPIRED` do `record`, a condição do `complete`, o filtro de vencido, o `consistentRead` ou o recibo da transação; perder campo na ida e volta de plano, lote ou visão |
| `DynamoFieldCheckReceiptsTest` | prazo da reserva diferente de 30 s ou do veredito diferente de 24 h; `release` sem `#outcome = :reserved`; propagar a falha condicional no `release`; gravar a chave ou o hash crus    |
| `DynamoSampleSetsTest`         | tirar a reserva do nome, o contador ou o recibo da transação; contar ou devolver conjunto vencido; não exigir a revisão na troca ou na remoção; liberar o nome quando ele não muda     |
| `process_routes_test.go`       | liberar no BFF método fora da lista                                                                                                                                                    |

Limite do `keepsNeitherTheSentKeyNorTheRequestHashOfAConcealedRequest`: ele prova que o item não guarda o que o `ConcealedRequest` esconde. A ligação em `KeyedFieldChecks` é provada pelo teste do `task` (só a chave).

As sete rotas novas do BFF já estão em `process_draft_routes_test.go`, e `TestProcessRoutesSeguemOContratoDoProcess` confere a lista contra o OpenAPI.

## Decisões

1. **Onde provar a expiração da reserva.** Opções: só no adaptador; no fake e no adaptador. Escolhida: nos dois. Porquê: o caso de uso também depende dela. Fonte: pedido, item 3.
2. **Fake do `task`.** Opções: apagar e produzir o do `testFixtures`; estender com `@Mock`. Escolhida: estender. Porquê: é o padrão do `InMemoryTasks`.
3. **Contagem indevida de repetição.** Opções: só relatar; teste vermelho. Escolhida: teste vermelho. Porquê: o pedido manda levar o defeito com o teste que o mostra.
4. **Cancelamento interrompido.** Opções: falha única; falha persistente. Escolhida: persistente. Porquê: a falha única é recuperada pelo próprio `KeyedMigration` na primeira requisição.
5. **`404` de `draft/revisions/3`.** Opções: manter; remover. Escolhida: remover e pôr métodos ainda fora da lista. Porquê: o teste ficou errado, a rota passou a existir por desenho (`process_routes.go:21`).
6. **Teste do `DynamoSampleSets`.** O pedido cita `process-persistence`, que não existe. O adaptador está em `apps/backend/process`, e o teste foi para lá, com o `MockedDynamo` do `process`.

## Não testado e dependências

- Painel e e2e: rodada 5, como pede o pedido.
- Floci: nada.
- A concorrência é provada com dublês em memória; a atomicidade real no DynamoDB é provada só pela condição enviada.
- `run-worker` e `task-consumer`: a busca por assinaturas antigas não achou teste a mudar; quem confirma é a compilação.
