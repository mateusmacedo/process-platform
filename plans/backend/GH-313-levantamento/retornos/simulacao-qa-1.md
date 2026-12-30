# Retorno: qa, passo A1 do pacote 2 (testes do `process`)

Worktree `GH-353`. **Nada foi compilado, formatado nem rodado**: imports e assinaturas foram conferidos só por leitura. Sem commit, contêiner ou subagente.

## Comandos (quem orquestra)

```bash
./gradlew --no-daemon :process-core:spotlessApply :process:spotlessApply
./gradlew --no-daemon :process-core:testClasses :process:testClasses
./gradlew --no-daemon --continue :process-core:test
./gradlew --no-daemon --continue :process:test
```

**Não há portão de assinatura nesta rodada**: tudo foi escrito para compilar com o código de hoje. Chamada a rota que não existe falha em execução.

## Arquivos

Base: `apps/backend/process`; `REST` = `src/test/java/dev/processplatform/process/adapters/in/rest`; `FX` = `core/src/testFixtures/java/dev/processplatform/process/core/application/service`.

| Parte | Arquivo                                                                                         | Mudança                                                                                 |
| ----- | ----------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| 1     | `REST/KeyedRequestsTest.java`                                                                   | novo: a chave nas 14 rotas que já existem                                               |
| 1     | `REST/IdempotencyKeys.java` e `src/test/resources/META-INF/services/…`                          | novo: põe chave nas gravações dos outros testes (cópia do `access`)                     |
| 1     | `REST/ProcessesResourceTest.java`, `REST/VersionsResourceTest.java`                             | o teste "sem chave" desliga o filtro                                                    |
| 1     | `adapters/out/persistence/DynamoReceiptsTest.java`                                              | um teste: recibo com `bodyHash`                                                         |
| 1     | `FX/InMemory{Receipts,Definitions,Versions,Connections,Partners,DraftDocuments}.java`           | recibo nas gravações com chave (métodos novos, sem `@Override`) e `remove` do documento |
| 1     | `adapters/out/persistence/InMemory{Connections,Partners}.java`, `core/src/test/…/Scenario.java` | ligam o fake de recibos                                                                 |
| 2     | `REST/DraftRevisionsResourceTest.java`                                                          | novo                                                                                    |
| 2     | `FX/InMemoryDefinitions.java`                                                                   | `revisions(…, limit, cursor)` e `revision(…, number)`                                   |
| 3     | `REST/SampleSetsResourceTest.java`                                                              | novo                                                                                    |

## Assinaturas que o código precisa ganhar

Os fixtures já têm estes métodos sem `@Override`. Com a mesma assinatura na porta, passam a implementá-la sem mudar nada; com outra, avise o qa.

```java
// Definitions
Uni<ProcessSummary> create(ProcessSummary created, CommandContext context);
Uni<ProcessSummary> save(ProcessSummary read, ProcessDefinition changed, Instant at, CommandContext context);
Uni<ProcessSummary> saveDraft(ProcessSummary read, ProcessDefinition.DraftSaved saved, CommandContext context);
Uni<Page<DraftRevision>> revisions(WorkspaceId workspace, ProcessId id, int limit, String cursor);
Uni<DraftRevision> revision(WorkspaceId workspace, ProcessId id, long number); // null se não existe
// Versions
Uni<Void> deactivate(WorkspaceId workspace, ProcessId id, int number, CommandContext context);
// Connections e Partners (X = Connection ou Partner)
Uni<Void> add(X value, CommandContext context);
Uni<Void> replace(X read, X changed, CommandContext context);
Uni<Void> remove(X read, CommandContext context);
// DraftDocuments
Uni<Void> remove(WorkspaceId workspace, ProcessId id, DraftRevisionId revision);
```

- Resultado guardado no recibo: criação, alteração, arquivamento, restauração e `PUT draft`: `ProcessSummary` (o documento do rascunho sai do S3 pela revisão); publicação e desativação: `VersionSummary`; conexão e parceiro: o próprio registro; remoção: marca sem uso.
- `bodyHash`: hoje `CommandContext` tem um resumo só. Para o recibo gravar `requestHash` (método e caminho) e `bodyHash` (com o corpo), o backend precisa levar os dois até o adaptador (sugestão: `CommandContext(actor, key, requestHash, legacyHash)`, com o núcleo aceitando qualquer um dos dois). Isso quebra `Scenario.context` e os testes que constroem `CommandContext`: ajuste do qa na rodada 2.
- Rotas novas: `GET …/draft/revisions?limit=&cursor=` (com `nextCursor` e `restoredFrom`), `GET …/draft/revisions/{number}` (`{revision, document}`), `POST …/draft/revisions/{number}/restore` (corpo do rascunho e `ETag`), `GET|POST …/sample-sets`, `GET|PUT|DELETE …/sample-sets/{sampleSetId}`; comparação aceita `r<número>`.
- Códigos novos: `sample_set_name_taken` (409), `sample_set_limit_reached` (409), `sample_set_too_large` (413).
- Observabilidade: linhas `Request replayed operation=…`, `Sample set saved`, `Sample set removed` e medida `ReplayedRequests`.

## Falha esperada e sabotagem, por parte

"Guarda" = passa hoje e tem de continuar passando. "Sabotagem" = a mudança em `src/main` que derruba o teste depois de pronto. Nenhuma sabotagem foi executada.

### Parte 1: chave

Os 4 primeiros são parametrizados por `Write` (14 rotas).

| Teste (`KeyedRequestsTest`)                                 | Hoje                                                                                                                        | Sabotagem                                                                                                                          |
| ----------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `refusesTheWriteWithoutTheKeyAndChangesNothing`             | falha em 12 (2xx em vez de 400); guarda em `DUPLICATE_PROCESS` e `PUBLISH_VERSION`                                          | tirar `@NotNull` do cabeçalho de uma rota                                                                                          |
| `answersTheFirstResponseAgainWithoutASecondEffect`          | falha em 11 (409 de nome, 412 ou 404); guarda em duplicar e publicar. `DEACTIVATE_VERSION` pode passar hoje (não conferido) | não gravar o recibo; ou ler o recibo depois do alvo e do `If-Match`; ou gravar o documento no S3 antes de ler o recibo (`drafts=`) |
| `refusesTheSameKeyForAnotherRequest`                        | falha em 12 (2xx ou 412 em vez de 409 `idempotency_key_reused`); guarda em duplicar e publicar                              | resumo sem o corpo                                                                                                                 |
| `doesNotAnswerTheStoredResponseInAWorkspaceThatIsGone`      | guarda                                                                                                                      | responder o recibo antes de conferir a permissão                                                                                   |
| `createsAgainForAnotherPersonWithTheSameKey`                | guarda                                                                                                                      | tirar a pessoa da chave do recibo                                                                                                  |
| `runsTheRequestAgainAfterARefusalBecauseItLeftNoReceipt`    | guarda                                                                                                                      | gravar recibo na recusa                                                                                                            |
| `answersTheReceiptSavedBeforeTheBodyWasPartOfTheHash`       | guarda (o "recibo antigo")                                                                                                  | comparar só o resumo completo (409)                                                                                                |
| `keepsTheSecretOutOfTheStoredResultOfTheConnection`         | falha: `NullPointerException`, não há recibo                                                                                | pôr o segredo no resultado passado ao recibo (a imagem no Dynamo é da rodada 2)                                                    |
| `logsAndMeasuresTheRecognisedRepetition`                    | falha: a repetição sai 409                                                                                                  | tirar a medida ou a linha; incluir a chave nelas                                                                                   |
| `DynamoReceiptsTest.answersWithTheHashThatIncludesTheBody…` | falha no `assertTrue`                                                                                                       | `toReceipt` ler só `requestHash`                                                                                                   |

### Parte 2: revisões (`DraftRevisionsResourceTest`)

| Teste                                                   | Hoje                                                | Sabotagem                                         |
| ------------------------------------------------------- | --------------------------------------------------- | ------------------------------------------------- |
| `pagesTheRevisionsNewestFirst`                          | 3 itens em vez de 2                                 | ignorar `limit` ou `cursor`                       |
| `pagesByFiftyWhenNoLimitIsGiven`                        | 51 itens                                            | padrão sem teto                                   |
| `readsAnOldRevisionWithItsDocument`                     | 404 (rota)                                          | ler o documento da revisão corrente               |
| `answersNotFoundForARevisionThatDoesNotExist`           | o primeiro `GET` sai 404                            | devolver a mais nova quando o número não existe   |
| `restoresARevisionAsANewOneAndKeepsTheHistory`          | 404                                                 | sobrescrever a revisão; não gravar `restoredFrom` |
| `requiresTheCurrentRevisionToRestore`                   | 404 em vez de 428                                   | restaurar sem conferir o `If-Match`               |
| `refusesTheSecondOfTwoRestoresOverTheSameRevision`      | 404                                                 | idem                                              |
| `repeatsTheRestoreWithoutANewRevisionOrDocument`        | 404                                                 | não ler o recibo na volta                         |
| `refusesToRestoreWithoutTheKey`                         | 404 em vez de 400                                   | chave opcional                                    |
| `answersNotFoundWhenRestoringARevisionThatDoesNotExist` | pode passar hoje (404 de rota; corpo não conferido) | restaurar a corrente quando o número não existe   |
| `letsOnlyWhoUpdatesRestore`                             | o `GET` sai 404                                     | volta com `processes:read`                        |
| `restoresARevisionThatCitesAPartnerThatIsGone`          | 404                                                 | conferir referências na volta                     |
| `comparesARevisionOfTheDraftWithAnother`                | 400 para `r1`                                       | `r<n>` ler o rascunho corrente                    |
| `refusesToCompareARevisionThatDoesNotExist`             | 400 em vez de 404                                   | cair no rascunho quando não acha                  |
| `answersThePageAndTheRevisionAsTheContractDeclares`     | recusas do contrato                                 | omitir o campo no OpenAPI                         |

### Parte 3: conjuntos de exemplo (`SampleSetsResourceTest`)

Todos falham hoje no primeiro pedido (404), menos a guarda da simulação. **Depois das rotas prontas, só passam com o fake da porta** (rodada 2).

| Teste                                                            | Sabotagem                                               |
| ---------------------------------------------------------------- | ------------------------------------------------------- |
| `keepsTheSetAndListsItWithoutTheValues`                          | devolver `input` ou `answers` na lista                  |
| `expiresNinetyDaysAfterTheLastWrite`                             | outro prazo                                             |
| `readsTheValuesOfOneSet`                                         | ler sem as respostas ou sem `ETag`                      |
| `replacesTheSetOverTheReadRevision`                              | substituir sem conferir a revisão                       |
| `removesTheSetOverTheReadRevisionAndFreesTheName`                | não soltar a reserva do nome                            |
| `requiresTheIfMatchToReplaceAndRemove`                           | `If-Match` opcional                                     |
| `refusesANameAlreadyUsedInTheProcess`                            | sem reserva do nome, ou reserva por espaço              |
| `acceptsNamesFromOneToEightyCharacters`                          | sem limite do nome                                      |
| `acceptsTwoHundredAnswersAndRefusesOneMore`                      | limite de 201 ou nenhum                                 |
| `refusesASetLargerThanTheLimit`                                  | sem teto de 64 KiB                                      |
| `refusesAnAnswerTheSimulationCannotRead`                         | gravar o JSON cru                                       |
| `keepsAtMostTwentySetsInAProcess`                                | limite errado; contador que não desce na remoção        |
| `answersNotFoundForTheSetOfAnotherProcessOrWorkspace`            | buscar o conjunto só pelo id                            |
| `asksForTheUpdatePermissionEvenToRead`                           | leitura com `processes:read`                            |
| `repeatsEachWriteWithoutASecondEffectAndRefusesTheKeyForAnother` | sem recibo em uma das três gravações                    |
| `refusesEachWriteWithoutTheKey`                                  | chave opcional                                          |
| `keepsTheNameAndTheValuesOutOfTheLogAndTheMeasures`              | logar nome ou corpo; tirar as linhas `Sample set …`     |
| `answersAsTheContractDeclares`                                   | resposta fora do contrato                               |
| `simulationIgnoresTheAnswerOfAFieldThatNoLongerExists`           | guarda: a simulação passar a recusar chave desconhecida |

**Achado para a tela**: a simulação **ignora** resposta de campo que não existe. `RunFieldValues.checkShown` (`packages/process-graph/…/domain/model/RunFieldValues.java`) percorre só os campos declarados. Pelo desenho (seção 4), a tela lista as respostas sem campo correspondente.

## Rodada 2 do qa (depende das assinaturas do backend; não escrita)

1. **Adaptadores com `MockedDynamo`**: recibo na mesma transação em cada gravação nova, com `kind`, `bodyHash` e `requestHash`; recibo conferido antes do nome repetido; recibo antigo sem `kind` segue lido pelo `sk`; imagem de conexão e parceiro sem segredo; `restoredFrom` gravado; contador `< 20` na condição; TTL `expiresAt` de 90 dias; conjunto vencido fora da lista e do `GET` (o relógio não é controlável nos testes REST).
2. **Núcleo**: duas tentativas simultâneas com um efeito só (a perdedora relê o recibo; `TransactionConflict` sem recibo dá `409 conflict`); remoção do documento órfão e do segredo na perdedora, e nenhuma remoção em desfecho desconhecido; `WARN` quando a limpeza falha; medida `RequestsInProgress`, se o backend a criar.
3. **Fake dos conjuntos** (`FX` e bean em `adapters/out/persistence`) e a limpeza dele em `ResourceTestBase`.
4. **Ajustes de assinatura**: as cerca de 70 chamadas `execute(new …Command)` dos testes, `Scenario` e `CommandContext`.
5. **Matrizes**: rotas novas em `PermissionMatrixTest`, `OpenApiResponsesTest` (`@Covers`; sem isso `OpenApiContractTest.coversEveryOperationOfTheContract` falha quando o contrato ganhar as rotas), `OMITTED_WHEN_NULL` (`restoredFrom`, `nextCursor`, `start`) e, se preciso, `GatewayRoutesParityTest`.
6. Tirar os métodos antigos (sem chave) dos fixtures, que sobram depois das portas novas.

## Depende de outro papel

- **devops**: `project(':idempotency')` nos `build.gradle` do `process` e do `process-core`, se o backend usar a lib (os testes desta rodada não a importam); caminhos no `serverless.yml`; `tools/ai/check-idempotency.mjs`.
- **backend**: `openapi.yaml` com as rotas e `x-idempotency-exempt`.

## Decisões

| Questão                                   | Opções                                                                                                       | Escolhida e porquê                                                                                                                                          |
| ----------------------------------------- | ------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Onde provar o comportamento               | (a) núcleo, com assinaturas e stubs antes; (b) HTTP, que compila hoje                                        | b: o conjunto de testes compila inteiro ou nada, e assim as três partes têm vermelho sem portão. Perde: corrida e persistência ficam para a rodada 2        |
| Forma das portas nos fixtures             | (a) `NewReceipt` da lib, como o `access`; (b) `CommandContext` no fim, como `duplicate` e `publish` já fazem | b: convenção do próprio serviço e não amarra o teste à lib. O backend pode usar a lib por dentro; se trocar os tipos das portas, o qa ajusta                |
| Fixtures antes da porta mudar             | (a) `@Override` e quebrar até o backend; (b) método extra sem `@Override`                                    | b: compila antes e depois                                                                                                                                   |
| Gravações dos outros testes               | (a) cabeçalho em cada uma; (b) filtro global                                                                 | b: é o que o `access` faz (`IdempotencyKeys`)                                                                                                               |
| Sem chave e sem `If-Match` ao mesmo tempo | fixar 400 ou 428; ou não fixar                                                                               | não fixar: o desenho não define a ordem. Cada teste omite um só                                                                                             |
| Unicidade do nome com caixa diferente     | afirmar; ou não afirmar                                                                                      | não afirmar: o desenho diz "`SAMPLENAME#<chave do nome>`" sem definir a chave. Recomendo a do processo (`Names.key`), a confirmar                           |
| "Conferência de espaço aberto" (item 4)   | (a) a permissão do `access` (`grants.in`); (b) consulta nova ao estado do espaço                             | a: desenho do pacote 2, seção 3, e pacote 1, seção 1.3 ("Criar ou religar depois da exclusão: já barrado"). Provada nas 14 rotas, com chave repetida e nova |
