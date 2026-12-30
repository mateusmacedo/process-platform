# QA, #276 passo 1.6: testes da API, do consumidor e da rota do `access`

Nada foi compilado nem rodado (o Gradle é de quem orquestra). A conferência feita foi estática: os imports de classes do projeto existem e não sobrou nome sem import; métodos e aridade não foram conferidos por ferramenta.

## Para resolver antes ou junto do código

1. **Falta o caso de uso de listagem** (`GET .../suggestions?state=open`): `core/.../application/service/` não tem nenhum. Proposta: `ListOpenSuggestions(Grants, SettingsStore, PendingSuggestions, Clock)`, `Command(WorkspaceId workspace, String processId /* pode ser nulo */)`, `execute -> Uni<List<Suggestion>>`, filtrando por quem pode ver e pelo estado visto. O dublê da API já implementa `PendingSuggestions`.
2. **A confirmar (decisão 3):** espaço excluído na rota do `access` responde `404` (o pedido diz "sem permissão nenhuma").
3. **A confirmar (decisão 5):** sugestão cancelada não devolve partes; exige filtro no núcleo (`ReadSuggestionParts`) ou na API.
4. `tools/ai/check-idempotency.mjs` lista os serviços em `SERVICES` e não tem o `assistance`: sem incluir, a checagem não cobra nada dele.

## Arquivos

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/`: `ApiTestBase`, `StubStore`, `StubQueue`, `StubGrants`, `StubDrafts`, `StubOpenRequests`, `CapturedLines`, `FakeSqs`, `FailingAccessServer`, `SuggestionsResourceTest`, `SuggestionOwnershipTest`, `SettingsResourceTest`, `AccessUnavailableRoutesTest`, `SuggestionMessageTest`, `OpenApiContractTest`.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/`: `ConsumerWorld`, `StubPermissions`, `StubInference`, `StubOpenRequests`, `CapturedLines`, `FakeSqs`, `QueueProfile`, `SqsEvents`, `SuggestionsFunctionTest`, `InboxFunctionTest`.
- `apps/backend/access/src/test/java/.../adapters/in/rest/`: `MemberPermissionsResourceTest` (novo) e `PermissionMatrixTest` (rota nova em `MACHINE_ONLY`).
- Para a lixeira: `HelloResourceTest` e `LoggedChangesTest`, `StreamHandlerTest`, `StreamHandlerWiringTest` (testes do esqueleto, que sai neste passo).

## O que o código precisa ganhar (proposta dos testes)

### Ligação

- `UseCases` produz e consome as portas **pelo tipo da interface**, e os adaptadores reais aceitam ser substituídos por `@Mock`. API: `SettingsStore`, `Suggestions`, `Spending`, `SuggestionQueue`, `SuggestionStops`, `SuggestionPartsAfter`, `ChangedSuggestions`, `Grants`, `ProcessDrafts`, `OpenRequestStore`. Consumidor: `SettingsStore`, `Suggestions`, `Spending`, `SuggestionProgress`, `SpendReservations`, `WorkspaceClosures`, `PendingSuggestions`, `MemberPermissions`, `TurnInference`, `OpenRequestStore`.
- O decorador da `TurnInference` (entrada 84) envolve o bean da porta; o teste substitui o bean de baixo. Se o decorador for o próprio bean `TurnInference`, o dublê o apaga e o teste fica vermelho.
- Handlers da função: `@Named("suggestions")` e `@Named("inbox")`, escolhidos por `quarkus.lambda.handler`.
- SQS pela extensão `quarkus-amazon-sqs` (cliente configurável por `quarkus.sqs.*`); URL da fila em `assistance.suggestions-queue-url`.
- Toda configuração obrigatória precisa de valor `%test` no `application.properties` das duas aplicações.

### Contrato HTTP

- `POST .../suggestions`: corpo com os nomes dos records (`intent`, `text`, `answers[{question,answer}]`, `base{processId,draftRevision,editorChange,levelPath}`, `selection{nodeId,branchId,fieldId}`); `202 {id}`.
- `GET .../suggestions/{id}`: `{id, status, partial, failure?, parts[{seq, kind, ...}]}`; `afterPart` negativo vale 0 (o núcleo já faz).
- `GET .../suggestions?state=open&processId=`: `{items:[{id}]}`.
- `GET/PUT .../settings`: `{enabled, provider}`, `ETag "<revisão>"`, `If-Match`; sem ele, `428`.
- `GET .../changes`: `{items:[{type:"suggestion", id, revision}], cursor, hasMore}`.
- `Idempotency-Key` obrigatória nas quatro gravações (sem ela, `400`).
- OpenAPI: exatamente as oito rotas sob `/v1/`, erros com `ErrorResponse`.

### Sinais

- Cancelamento por outra pessoa: linha em `dev.processplatform` com o id da sugestão e o de quem cancelou (`p-bruno`), e a medida `SuggestionCancellations` (desenho, seção 6).
- Consumidor: linha com o id da sugestão, medida `SuggestionStageMillis`, e a classe da exceção da volta quebrada no log **sem** a mensagem dela.

### `access`

- `GET /workspaces/{id}/members/{personId}/permissions` → `200 {"permissions":[...]}`, só o escopo `process-platform-services/permissions.read`; o caminho entra em `quarkus.oidc.machine.tenant-paths` e no `openapi.yaml`.

### Dependências de teste (`build.gradle`, do devops)

- `assistance` e `assistance/consumer`: `testImplementation testFixtures(project(':assistance-core'))`, `rest-assured` (falta no consumidor), e `inference` se o núcleo não o expuser como `api`.
- `assistance`: `io.quarkus:quarkus-test-security-oidc`; `quarkus-amazon-sqs` na aplicação (e no consumidor). Locks e checksums regenerados.

## Testes: falha esperada e sabotagem

"Hoje" o módulo não compila (`UseCases` e `HelloResource` contra o núcleo antigo). A falha abaixo é a que se vê com o esqueleto trocado e a rota ainda ausente. A sabotagem é a mudança no código que deve pôr o teste vermelho depois de verde.

### API: `SuggestionsResourceTest`

| Teste                                                             | Falha esperada                             | Sabotagem                                                  |
| ----------------------------------------------------------------- | ------------------------------------------ | ---------------------------------------------------------- |
| `acceptsARequestStoresItAndQueuesOnlyOnce`                        | 404 em vez de 202                          | não enfileirar, ou enfileirar antes de gravar e duas vezes |
| `repeatingTheSameKeyAnswersTheSameSuggestion`                     | 404 (rota ausente)                         | id que não sai da chave                                    |
| `refusesTheSameKeyWithAnotherBody`                                | 404 (rota ausente)                         | ignorar o hash do corpo                                    |
| `refusesEveryWriteWithoutTheIdempotencyKey`                       | 404 em vez de 400                          | chave opcional em cancelar ou parar                        |
| `refusesANewRequestWhenTheAssistanceIsOff`                        | 404 em vez de 409                          | não ler a configuração                                     |
| `acceptsATextAtTheLimitAndRefusesOneCharacterMore`                | 404 (rota ausente)                         | limite 4.001                                               |
| `refusesTheRequestWhenTheSpendLimitOfTheMonthIsReached`           | 404 (rota ausente)                         | não consultar o gasto                                      |
| `answers503WhenTheQueueDoesNotAnswer`                             | 404 em vez de 503                          | engolir a falha do envio                                   |
| `refusesTheFourthOpenRequestOfTheSamePerson`                      | 404 em vez de 429                          | não reservar a vaga                                        |
| `cancellingFreesTheSlotOfAnOpenRequest`                           | 404 (rota ausente)                         | não liberar a vaga no cancelar                             |
| `cancelsAPendingSuggestionAndStopsDeliveringItsParts`             | 404; depois, partes ainda entregues        | devolver as partes de sugestão cancelada                   |
| `asksAPendingSuggestionToStop`                                    | 404 (rota ausente)                         | parar sem chamar a porta                                   |
| `doesNotAskAConcludedSuggestionToStop`                            | 404 (rota ausente)                         | parar mudando o estado de sugestão concluída               |
| `showsAsExpiredASuggestionOlderThanItsValidity`                   | 404 (rota ausente)                         | devolver o estado gravado, sem `seenAt`                    |
| `showsAsTimedOutASuggestionPastItsDeadline`                       | 404 (rota ausente)                         | idem, no prazo                                             |
| `returnsOnlyThePartsAfterTheOneAlreadySeen`                       | 404 (rota ausente)                         | ignorar `afterPart`                                        |
| `refusesTheRequestOfADeletedWorkspaceThatStillAnswersPermissions` | 404 em vez de 403                          | traduzir `workspace_deleted` como 500                      |
| `hidesAWorkspaceThePersonDoesNotSeeInEveryRoute`                  | falha no `create` (corpo sem `error.code`) | responder 403 a quem não vê                                |
| `doesNotFindTheSuggestionOfAnotherWorkspace`                      | 404 (rota ausente) já na criação           | buscar sem o espaço                                        |
| `listsTheOpenRequestsOfTheProcess`                                | 404 (rota ausente)                         | ignorar `processId`                                        |
| `answersEachRefusalWithItsStatusAndCode`                          | 404 (rota ausente) nos 4 casos             | trocar o status de um código                               |

### API: demais

| Teste                                                                           | Falha esperada                                   | Sabotagem                                                     |
| ------------------------------------------------------------------------------- | ------------------------------------------------ | ------------------------------------------------------------- |
| `SuggestionOwnershipTest.doesNotShowNorChangeItWithoutBothReadAndTheIntent`     | passa em parte por falta de rota; falha na lista | dispensar a leitura ou a permissão da intenção                |
| `SuggestionOwnershipTest.letsAReaderSeeButNotCancelNorStop`                     | 404 em vez de 200                                | cancelar só com `suggestions:read`                            |
| `SuggestionOwnershipTest.letsAManagerCancelAndRecordsWhoDidIt`                  | 404 (rota ausente)                               | não registrar quem cancelou, ou não medir                     |
| `SuggestionOwnershipTest.showsOnlyTheChangesThePersonMaySee`                    | 404 (rota ausente)                               | não filtrar `changes` por pessoa                              |
| `SettingsResourceTest.readsTheSettingsWithTheRevisionInTheEtag`                 | 404 (rota ausente)                               | não mandar o `ETag`                                           |
| `SettingsResourceTest.turnsTheAssistanceOffAndRefusesNewRequests`               | 404 (rota ausente)                               | não gravar o desligamento                                     |
| `SettingsResourceTest.requiresTheRevisionThePersonRead`                         | 404 (rota ausente)                               | ignorar `If-Match`                                            |
| `SettingsResourceTest.requiresTheIdempotencyKeyToChange`                        | 404 em vez de 400                                | chave opcional no `PUT`                                       |
| `SettingsResourceTest.doesNotTurnOnWithoutAProvider`                            | 404 (rota ausente)                               | ligar sem fornecedor                                          |
| `SettingsResourceTest.letsAMemberReadButOnlyTheAdministratorChange`             | 404 (rota ausente)                               | não conferir `workspace:manage`                               |
| `SettingsResourceTest.refusesTheChangeOfADeletedWorkspace`                      | 404 (rota ausente)                               | traduzir `workspace_deleted` como 500                         |
| `AccessUnavailableRoutesTest.answers503WithoutLeakingWhatTheAccessSaid`         | 404 em vez de 503, nas 8 rotas                   | tratar falha do `access` como sem permissão; repassar o corpo |
| `SuggestionMessageTest.sendsOnlyTheIdentifiersAndKeepsTheTextOutOfTheLogs`      | 404 (rota ausente)                               | pôr o texto na mensagem ou no log                             |
| `OpenApiContractTest.documentsExactlyTheRoutesOfTheAssistance`                  | conjunto vazio                                   | rota a mais ou a menos                                        |
| `OpenApiContractTest.requiresTheIdempotencyKeyOfEveryWrite`                     | parâmetro ausente                                | cabeçalho opcional                                            |
| `OpenApiContractTest.declaresTheSchemaOfEverySuccessAndTheEnvelopeOfEveryError` | pode passar sem rotas de domínio                 | erro sem `ErrorResponse`                                      |
| `OpenApiContractTest.declaresTheStatusesTheRoutesAnswer`                        | status ausentes                                  | esquecer o `429` no contrato                                  |

### Consumidor: `SuggestionsFunctionTest`

| Teste                                                    | Falha esperada                                                  | Sabotagem                                                    |
| -------------------------------------------------------- | --------------------------------------------------------------- | ------------------------------------------------------------ |
| `answersOnceAndOnlyAcknowledgesTheRedelivery`            | handler `suggestions` inexistente                               | responder de novo a sugestão concluída                       |
| `sendsToTheProviderOnlyTheFieldsOfTheList (3 intenções)` | handler `suggestions` inexistente                               | pôr pessoa, espaço, processo ou o desenho inteiro na entrada |
| `returnsToTheQueueTheMessageOfASuggestionHeldElsewhere`  | handler `suggestions` inexistente                               | confirmar mensagem em andamento                              |
| `acknowledgesASuggestionThatDoesNotExist`                | handler `suggestions` inexistente                               | devolver a mensagem à fila                                   |
| `sendsToTheDeadLetterQueueWhatIsNotARequest`             | handler `suggestions` inexistente                               | engolir mensagem ilegível                                    |
| `doesNotCallTheProviderWithoutThePermissionOfThePerson`  | handler `suggestions` inexistente                               | não perguntar antes de chamar                                |
| `dropsTheAnswerWhenThePermissionIsRemovedDuringTheTurn`  | handler `suggestions` inexistente                               | perguntar uma vez só                                         |
| `endsTheSuggestionOfAWorkspaceDeletedBeforeTheCall`      | handler `suggestions` inexistente                               | tratar espaço excluído como sem permissão                    |
| `endsTheSuggestionOfAWorkspaceDeletedDuringTheTurn`      | handler `suggestions` inexistente                               | não conferir depois do turno                                 |
| `failsClosedWhenTheAccessStopsAnsweringDuringTheTurn`    | handler `suggestions` inexistente                               | tratar `Unavailable` como concedido                          |
| `cancelsWithoutCallingTheProviderWhenTheStopCameFirst`   | handler `suggestions` inexistente                               | não ler o controle                                           |
| `keepsTheCancellationMadeDuringTheTurn`                  | handler `suggestions` inexistente                               | sobrescrever o cancelamento                                  |
| `timesOutASuggestionPastItsDeadlineWithoutCalling`       | handler `suggestions` inexistente                               | relógio ou prazo ignorado                                    |
| `doesNotCallAfterTheSecondAttempt`                       | handler `suggestions` inexistente                               | 3 tentativas                                                 |
| `doesNotCallWhenTheSpendLimitIsReached`                  | handler `suggestions` inexistente                               | não consultar o gasto                                        |
| `logsTheCauseOfABrokenTurnWithoutWhatTheProviderSaid`    | handler `suggestions` inexistente; sem o decorador, sem a linha | logar a exceção com a mensagem                               |
| `reportsTheOutcomeWithoutTheTextOfThePerson`             | handler `suggestions` inexistente                               | não emitir o relatório; logar o texto                        |
| `hidesTheMessageForSixtySecondsWhenItStarts`             | handler `suggestions` inexistente                               | não chamar `ChangeMessageVisibility`                         |

### Consumidor: `InboxFunctionTest`

| Teste                                               | Falha esperada              | Sabotagem                                      |
| --------------------------------------------------- | --------------------------- | ---------------------------------------------- |
| `endsTheOpenSuggestionsOfADeletedWorkspaceOnlyOnce` | handler `inbox` inexistente | não marcar o espaço ou não encerrar as abertas |
| `sendsToTheDeadLetterQueueWhatIsNotADeletion`       | idem                        | confirmar corpo que não é evento               |

### `access`: `MemberPermissionsResourceTest` e matriz

| Teste                                                                 | Falha esperada                         | Sabotagem                               |
| --------------------------------------------------------------------- | -------------------------------------- | --------------------------------------- |
| `answersOnlyThePermissionsOfAMember`                                  | 404 em vez de 200                      | devolver nome ou e-mail                 |
| `answersNothingForSomeoneWhoIsNotAMember`                             | 404 em vez de 200                      | 404 para quem não é membro              |
| `answersNothingForADeactivatedPerson`                                 | 404 em vez de 200                      | ignorar a desativação                   |
| `answersNotFoundForADeletedWorkspace`                                 | pode passar por falta de rota          | responder permissões de espaço excluído |
| `refusesAMachineWithAnotherScopeAndCountsTheRefusal`                  | 404 em vez de 403                      | aceitar `directory.read`                |
| `refusesThePersonToken`                                               | 404 em vez de 401                      | aceitar token de pessoa                 |
| `PermissionMatrixTest (comparação com o OpenAPI, teste já existente)` | vermelho até a rota entrar no contrato | esquecer a rota no `openapi.yaml`       |

## Decisões

1. **Como testar sem as classes novas.** Opções: (a) HTTP e evento SQS, com `@Mock` nas portas; (b) testes unitários dos handlers. Escolhida (a): o módulo de teste é uma compilação só, e um símbolo ausente derruba todos. Fonte: pedido, "Estado da árvore".
2. **Testes do esqueleto.** Opções: manter; mandar para a lixeira. Escolhida: lixeira, porque o esqueleto sai (ponto fechado d) e o consumidor deles deixaria de compilar.
3. **Espaço excluído na rota do `access`.** O desenho (2.1) diz `404`; o pedido diz "sem permissão nenhuma". Opções: `404`; `200` vazio. Escolhida: `404`, que também não dá permissão e casa com `MemberAccess.WorkspaceGone`. Pessoa sem acesso, desativada ou desconhecida: `200` vazio.
4. **Espaço excluído na criação e na configuração.** Opções: `403 workspace_deleted` (vizinhos `integration` e `board`); `404`. Escolhida: o dos vizinhos; quem o `access` não vê continua `404`.
5. **Partes de sugestão cancelada.** O desenho (4, "partes deixam de ser entregues") pede lista vazia, mas `ReadSuggestionParts` só esvazia a expirada. Escolhida: o teste cobra o desenho. **Pede correção no núcleo ou na API.**
6. **Fila sem SDK no classpath.** Opções: só dublê da porta; SQS falso por HTTP. Escolhida: os dois, o falso só onde o que se prova é o adaptador (mensagem enviada e visibilidade).
7. **Nomes de medida.** Só os do desenho (seção 6).

8. **"Campo fora da lista".** Opções: campo desconhecido no corpo do `POST` dá `400`; a entrada do fornecedor fica restrita à lista. Escolhida: a segunda. Fonte: `plans/backend/GH-275-partes/01-base.md:30` ("campos que cada intenção pode mandar ao fornecedor").
9. **Mensagem de sugestão em andamento** volta à fila; **de sugestão inexistente** é confirmada; **ilegível** vai para a DLQ. Opções em cada caso: confirmar ou devolver. Escolhida: devolver só o que uma nova entrega pode resolver ou que precisa ser visto. Fontes: `AnswerSuggestion.java` (`IN_PROGRESS`; `onItem().ifNotNull()`) e a rule `services-errors` (falha parcial de lote).
10. **Nomes dos handlers** `suggestions` e `inbox`. Opções: um handler só; dois. Escolhida: dois, como o `integration` (`StreamHandlerWiringTest` usa `@Named`).
11. **`PermissionMatrixTest`.** Opções: deixar para o backend; incluir a rota em `MACHINE_ONLY`. Escolhida: incluir; o teste existente fica vermelho até a rota ser documentada.

Fontes das demais: 1 e 2, pedido `api-276.md` ("Estado da árvore", ponto d); 3, `desenho-base-api.md` seção 2 e `MemberAccess.java:23`; 4, `ErrorMapper` de `integration` e `board`; 5, `desenho-base-api.md:203` e `ReadSuggestionParts.java`; 7, `desenho-base-api.md:320`.

## Não testado

- Campo desconhecido no corpo do `POST`.
- Repetição de `PUT /settings` com a mesma chave: sem `Receipts` no núcleo e na persistência, o segundo pedido daria `412`. Precisa de decisão do backend.

- Renovação da visibilidade a cada 20 s (esperaria 20 s reais).
- Parar **durante** o turno, com partes já entregues, pelo consumidor (coberto no núcleo).
- `SuggestionFirstPartMillis`, `ToolCalls`, `PartsRejected`, medidas de gasto e de recusa, e o trace ligado pelo `traceparent`.
- Token da pessoa fora da fila e do log (os testes usam `@TestSecurity`, sem token real).
- Aviso de resposta de teste no `GET` (o nome do campo não está no desenho).
- `GET /changes` com cursor expirado.
- Esquema do OpenAPI contra as respostas reais: o teste confere rotas, status e cabeçalho, não cada campo.
- Terraform, gatilhos das duas filas, `GatewayRoutes` e a ligação real dos adaptadores DynamoDB e REST.

## Riscos a confirmar na primeira compilação

- **Premissa de todo o consumidor:** `given().body(evento).when().post()` chega ao servidor de eventos de uma aplicação só-Lambda com `test-port=0`. Nenhum consumidor do repositório testa assim; não conferi na documentação.

- `quarkus-junit` trazer `junit-jupiter-params`.
- O SDK SQS serializar `"VisibilityTimeout":60` sem espaços, no protocolo JSON.
- `@Mock` vencer produtores de `UseCases` (vale para produtor não alternativo).
