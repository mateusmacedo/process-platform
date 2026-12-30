# Retorno: qa, passo 2 do pacote do acesso (entrada 53 e adaptadores do recibo)

**Nada foi compilado nem rodado.** O Gradle é de quem orquestra. "Devem falhar" e "devem passar" saíram da leitura do código, não de uma execução. Spotless também não rodou.

## O que rodar

```bash
./gradlew --no-daemon :access-core:spotlessApply :access:spotlessApply
./gradlew --no-daemon :access-core:test --tests '*RevokedPermissionReplayTest'
./gradlew --no-daemon :access:test --tests '*DynamoReceiptWritesTest' --tests '*DynamoReceiptsTest' --tests '*ReceiptImagesTest' --tests '*CognitoIdentityAdministrationTest'
```

## Arquivos

Em `apps/backend/access`. Só testes; nada em `packages/idempotency`.

- Novo: `core/src/test/java/dev/processplatform/access/core/application/service/RevokedPermissionReplayTest.java`
- Novos em `src/test/java/dev/processplatform/access/adapters/out/persistence/`: `DynamoReceiptWritesTest.java`, `DynamoReceiptsTest.java`, `ReceiptImagesTest.java`
- Alterado: `src/test/java/dev/processplatform/access/adapters/out/identity/CognitoIdentityAdministrationTest.java` (5 casos de `findByEmail` e o import de `ProviderAccount`)

## Devem falhar hoje (entrada 53)

Os 13 são de `RevokedPermissionReplayTest`. A asserção é `assertFails(AccessError.Code.FORBIDDEN, ...)`. Falha esperada: nenhuma exceção, porque o recibo responde antes da permissão (`KeyedCommand.java:47-50`); na corrida perdida, a releitura em `repetitionOr` (`KeyedCommand.java:53-55`) transforma o `forbidden` em resposta.

| Dono da permissão           | Teste                                                           |
| --------------------------- | --------------------------------------------------------------- |
| espaço                      | `refusesTheRenamedWorkspaceToWhoLostTheManagement`              |
| espaço                      | `refusesTheCreatedRoleToWhoLostTheRoleManagement`               |
| espaço                      | `refusesTheUpdatedRoleToWhoLostTheRoleManagement`               |
| espaço                      | `refusesTheCreatedGroupToWhoLostTheDirectoryManagement`         |
| espaço                      | `refusesTheUpdatedGroupToWhoLostTheDirectoryManagement`         |
| espaço                      | `refusesTheChangedAttributesToWhoLostTheDirectoryManagement`    |
| espaço                      | `refusesTheAssignedMemberToWhoLostTheMemberManagement`          |
| espaço                      | `refusesTheInvitationToWhoLostTheMemberManagement`              |
| plataforma                  | `refusesTheCreatedWorkspaceToWhoNoLongerAdministersThePlatform` |
| plataforma                  | `refusesTheCreatedPersonToWhoNoLongerAdministersThePlatform`    |
| membro que saiu             | `refusesTheCreatedRoleToTheMemberWhoLeft`                       |
| corrida perdida, espaço     | `theLostRaceDoesNotTurnTheLostPermissionIntoTheAnswer`          |
| corrida perdida, plataforma | `theLostRaceDoesNotTurnTheLostAdministrationIntoTheAnswer`      |

A correção passa por cada um dos 10 casos de uso com corpo, por isso há um teste para cada.

## Devem passar hoje e depois

### Sem resposta (`204`), em `RevokedPermissionReplayTest`

Impedem que a correção caia na opção 2 (permissão sempre antes).

- `repeatsTheRoleDeletionToTheMemberWhoLeft`
- `repeatsTheGroupDeletionToWhoLostTheDirectoryManagement`
- `repeatsTheWorkspaceDeletionToWhoNoLongerAdministersThePlatform`
- `repeatsTheDeactivationToWhoNoLongerAdministersThePlatform`
- `repeatsTheRemovalOfWhoLeftByTheirOwnRequest`

### `DynamoReceiptWritesTest`

Parametrizado sobre 14 gravações: `createWorkspace`, `saveWorkspace`, `deleteWorkspace`, `saveRole`, `deleteRole`, `addGroup`, `replaceGroup`, `renameGroup`, `deleteGroup`, `saveMembership`, `removeMembership`, `registerPerson`, `registerPersonWithoutEmail`, `changeActive`.

Caminhos de sabotagem relativos a `src/main/java/dev/processplatform/access/adapters/out/persistence/`. O "`settling`" de cada gravação é: `DynamoWorkspaces.java:77,121,138`; `DynamoRoles.java:72,88`; `DynamoGroups.java:116,132,147,158`; `DynamoMemberships.java:130,148`; `DynamoPeople.java:134,218`.

| Teste                                                             | Sabotagem que o deixa vermelho                                                                                                                                                                                  |
| ----------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `putsTheReceiptInTheSameTransaction`                              | tirar o `addPutItem(receipts, …)` de uma gravação, ou o `conditionExpression` em `ReceiptWrites.java:29`                                                                                                        |
| `readsARefusedReceiptAsAnotherAttempt`                            | trocar o índice de um `settling` (ex.: `DynamoRoles.java:72`, `1` por `0`), ou tirar `refusedAt(canceled, action)` em `ReceiptWrites.java:63`                                                                   |
| `readsARefusedReceiptBeforeTheRefusedItems`                       | pôr o `refusingStaleTransaction` por dentro do `settling` (ex.: `DynamoRoles.java:72`), de modo que o item velho seja lido antes do recibo                                                                      |
| `readsADisputeOnTheReceiptAsAnotherAttempt`                       | tirar `\|\| disputedAt(canceled, action)` em `ReceiptWrites.java:64`                                                                                                                                            |
| `readsADisputeOnAnotherItemAsAConflict`                           | em `ReceiptWrites.java:67`, remover o `if (TransactionActions.disputed(...))`: fica vermelho onde não há `refusingStaleTransaction` por fora (`createWorkspace`, `addGroup`, `registerPerson*`, `changeActive`) |
| `readsAStaleItemAsAConflict`                                      | em `DynamoMemberships.java:148`, `left.size() + 1` (o segundo) por `1`; ou tirar o `refusingStaleTransaction` de qualquer gravação versionada                                                                   |
| `readsATakenGroupNameWhenTheReceiptIsFree`                        | tirar o `refusingTakenName` em `DynamoGroups.java:116`                                                                                                                                                          |
| `leavesAnInactivePersonUnchangedWhenOnlyTheUpdateIsRefused`       | tirar `.onFailure(DynamoPeople::unchanged).recoverWithItem(false)` em `DynamoPeople.java:219`                                                                                                                   |
| `answersTheLinkedPersonWhenTheIdentityIsTakenAndTheReceiptIsFree` | tirar o `recoverWithUni(() -> alreadyLinked(identity))` em `DynamoPeople.java:135-136`                                                                                                                          |
| `removesWithAsManyGroupsAsTheTransactionHolds`                    | `MAX_GROUPS_LEFT - 1` por `- 2` em `DynamoMemberships.java:39`                                                                                                                                                  |
| `refusesTheRemovalThatLeavesNoRoomForTheReceipt`                  | `>` contra `MAX_GROUPS_LEFT` (sem o `- 1`) em `DynamoMemberships.java:39`                                                                                                                                       |

`registerPerson` e `registerPersonWithoutEmail` também ficam vermelhos com `3 : 4` alterado em `DynamoPeople.java:140`.

### `DynamoReceiptsTest`

| Teste                                                   | Sabotagem (`DynamoReceipts.java`)                                                               |
| ------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| `findsNothingWithoutAReceipt`                           | tirar o `if (document == null)` (linha 60)                                                      |
| `readsTheReceiptOfThePersonAndKeyWithStrongConsistency` | `consistentRead(false)` (linha 41)                                                              |
| `answersTheHashAndTheStoredResult`                      | trocar o hash ou `ReceiptImages.result(…)` por `null` em `live`                                 |
| `ignoresTheExpiredReceiptThatTheTableStillHolds`        | tirar o `if (IdempotencyRecord.expired(…))` (linha 64)                                          |
| `writesTheReceiptForADayOnlyOverNothingOrAnExpiredOne`  | tirar o `conditionExpression` de `save`, ou outra validade em `ReceiptWrites.java:37`           |
| `readsARefusedWriteAsAnotherAttempt`                    | tirar `ConditionalCheckFailedException` (linha 54)                                              |
| `readsADisputedWriteAsAnotherAttempt`                   | tirar `TransactionConflictException` (linha 55)                                                 |
| `keepsTheOtherFailuresOfTheWrite`                       | tirar o `onFailure(…)` com filtro e transformar toda falha em `ReceiptContended` (linhas 54-56) |

### `ReceiptImagesTest`

| Teste                                                           | Sabotagem (`ReceiptImages.java`)                                                                                                                       |
| --------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `answersWhatWasKeptAfterTheTripThroughTheTable` (10 resultados) | omitir um campo num formato: `"active"` (linhas 102 e 107), `invitedAt` (145-147), `attributes` (153), `changedKeys` (194), ou trocar o `case` (73-79) |
| `keepsNoImageForTheCommandWithoutResult`                        | o `case null` devolver outro nome de formato, ou sair (linha 58)                                                                                       |
| `keepsOfAGroupOfTheMemberOnlyTheKindAndTheId`                   | guardar e ler o nome ou os membros do agrupamento (linhas 148-152 e 178-182)                                                                           |
| `refusesTheImageOfAnUnknownFormat`                              | `default -> null` em `result` (linha 80)                                                                                                               |
| `refusesToKeepAResultWithoutAFormat`                            | `default -> new Image(NONE, null)` em `of` (linha 66)                                                                                                  |

### `CognitoIdentityAdministrationTest`

Em `adapters/out/identity/CognitoIdentityAdministration.java`.

| Teste                                                  | Sabotagem                                                         |
| ------------------------------------------------------ | ----------------------------------------------------------------- |
| `findsTheAccountOfAnEmail`                             | `.username(email)` por outro valor (linha 88)                     |
| `saysThatTheEmailOfTheAccountIsNotConfirmed`           | `true` fixo na linha 246                                          |
| `treatsTheAccountWithoutTheConfirmationAsNotConfirmed` | tratar a ausência de `email_verified` como confirmada (linha 246) |
| `findsNoAccountForAnUnknownEmail`                      | tirar o `recoverWithNull` (linhas 93-94)                          |
| `doesNotTakeAnUnavailableProviderForAnUnknownEmail`    | tirar o filtro `isIdentityNotFound` (linha 93)                    |

Nenhuma sabotagem foi aplicada: são previsões.

## Vermelhos por defeito achado

Nenhum previsto além da entrada 53. A leitura não achou defeito nos adaptadores; só a rodada confirma.

## Decisões

| Questão                                                   | Opções                                         | Escolhida                                    | Por quê                                                                                                |
| --------------------------------------------------------- | ---------------------------------------------- | -------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| Nível dos testes da entrada 53                            | núcleo; REST                                   | núcleo                                       | a regra está no `KeyedCommand` e nos casos de uso; o `AccessError` já tem tradução própria             |
| "O próprio membro que saiu"                               | comando com corpo (403); autoexclusão (204)    | cobrir as duas leituras                      | `refusesTheCreatedRoleToTheMemberWhoLeft` e `repeatsTheRemovalOfWhoLeftByTheirOwnRequest`              |
| Teste da correção com construtor novo (`CreateWorkspace`) | supor `ResolveGrants`; usar o construtor atual | atual                                        | criar espaço só pede `actor.requirePlatformAdmin()` (`CreateWorkspace.java:66`), que já vem no `Actor` |
| Imagem de formato desconhecido                            | falhar; tratar como ausente                    | fixar a falha, que é o código de hoje        | o desenho não diz (`desenho-acesso.md` §1.3 a §1.5)                                                    |
| Adaptadores                                               | um teste por adaptador; um parametrizado       | parametrizado, com os casos próprios à parte | a mesma regra de cancelamento vale para as 14 gravações                                                |

## Lacunas e o que depende de outro papel

- **Desenho desatualizado:** `desenho-acesso.md:83` ainda diz "a leitura do recibo vem antes de tudo, inclusive da autorização". A entrada 53 mudou isso (arquiteto).
- **Desativação repetida por quem perdeu a administração:** pela opção 3 (`204` sai direto), a repetição ainda chama o provedor (desativar e encerrar as sessões da pessoa). Há efeito sem permissão atual. `repeatsTheDeactivationToWhoNoLongerAdministersThePlatform` afirma só que a repetição responde, e não os efeitos. Levar à entrada 53.
- **Comando que tira a própria permissão** (atribuir a si mesmo um papel menor): pela entrada 53, a repetição passa a responder `403`, mesmo tendo dado certo. Sem teste; é consequência da decisão.
- **Sem teste:** `DynamoMemberships` com 99 agrupamentos sem recibo (fora do pedido); a REST da entrada 53; `PlatformAdmins` grava o recibo por `DynamoReceipts.save`, coberto só no adaptador.
