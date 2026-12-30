# Retorno: qa, passo 1 do pacote do acesso (testes que falham)

Worktree `GH-326`. **Nada foi compilado, formatado nem rodado.** As assinaturas foram copiadas do código, mas só o Gradle prova. Sem commit, container ou subagente.

## Comandos

```bash
./gradlew --no-daemon :idempotency:spotlessApply :access-core:spotlessApply :access:spotlessApply :board:spotlessApply
./gradlew --no-daemon :idempotency:testClasses :access-core:testClasses :access:testClasses :board:testClasses
./gradlew --no-daemon --continue :idempotency:test
./gradlew --no-daemon --continue :access-core:test
./gradlew --no-daemon --continue :access:test
./gradlew --no-daemon :board:test --tests '*AccessGrantsSignedOutTest'
```

## Devem falhar (na asserção)

### `:idempotency:test`

| Teste                                                                                                                                   | Asserção esperada                                  |
| --------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------- |
| `IdempotencyKeyTest.refusesAnEmptyKey`, `refusesAKeyLongerThan128Characters`, `refusesAKeyWithASpace`, `refusesAKeyOutsideVisibleAscii` | `assertThrows(IdempotencyRefusal)`: nada é lançado |
| `RequestHashTest.changesWithTheBody`, `changesWithThePathWhichCarriesTheWorkspace`, `changesWithTheMethod`                              | `assertNotEquals`: os dois são `""`                |
| `ReplayTest.findsTheReceiptOfTheSameRequest`                                                                                            | `assertNotNull`                                    |
| `ReplayTest.refusesTheSameKeyWithAnotherRequest`                                                                                        | `assertThrows`: nada é lançado                     |
| `ReceiptTest.givesBackTheStoredResult`                                                                                                  | `assertEquals`: `null`                             |

### `:access-core:test`

"replayed" = `the answer comes from the receipt`; "answered" = `the request must be answered` (o `assertDoesNotThrow` falha com o erro de domínio de hoje na mensagem).

| Teste                                                                                                                                                                                                                     | Asserção esperada                  |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------- |
| `WorkspaceCommandReplayTest.createsOneWorkspaceWhenTheRequestIsRepeatedAfterALostAnswer`                                                                                                                                  | replayed                           |
| `…createsOneWorkspaceWhenTwoAttemptsRunAtTheSameTime`                                                                                                                                                                     | replayed                           |
| `…leavesTheContendedFailureWhenTheOtherAttemptIsStillRunning`                                                                                                                                                             | `assertThrows(ReceiptContended)`   |
| `…refusesTheSameKeyWithAnotherBody`                                                                                                                                                                                       | `assertThrows(IdempotencyRefusal)` |
| `…treatsAnExpiredReceiptAsANewRequest`                                                                                                                                                                                    | 2 recibos gravados, há 0           |
| `…repeatsTheRenamedWorkspace`, `repeatsTheUpdatedRole`, `theLoserWithAStaleVersionRepeatsTheWinnerAnswer`                                                                                                                 | replayed                           |
| `…repeatsTheDeletionInsteadOfNotFound`, `theLoserThatNoLongerFindsTheWorkspaceRepeatsTheDeletion`, `repeatsTheRoleDeletionInsteadOfNotFound`                                                                              | answered                           |
| `…repeatsTheCreatedRole`                                                                                                                                                                                                  | replayed ou answered               |
| `…aStillRunningDeletionKeepsTheFailure`                                                                                                                                                                                   | `assertThrows`: nada é lançado     |
| `MemberCommandReplayTest.repeatsTheCreatedGroup`, `theLoserThatFindsTheNameTakenRepeatsTheWinnerAnswer`, `repeatsTheGroupDeletionInsteadOfNotFound`, `repeatsTheRemovalInsteadOfNotFound`                                 | answered                           |
| `…repeatsTheUpdatedGroup`, `repeatsTheAssignedMember`, `repeatsTheChangedAttributes`                                                                                                                                      | replayed ou answered               |
| `…theReceiptOfAnAssignmentLeavesOutTheOtherMembersOfTheGroups`, `theReceiptOfAttributesLeavesOutTheOtherMembersOfTheGroups`                                                                                               | `one receipt is kept`, há 0        |
| `PlatformCommandReplayTest.repeatsTheCreatedPerson`, `redoesTheProviderStepsWhenTheDeactivationIsRepeated`, `endsTheSessionsWhenTheDeactivationStoppedBeforeThem`                                                         | answered                           |
| `…leavesTheProviderAloneWhenThePersonIsActiveAgain`, `repeatsTheReactivation`, `repeatsTheGrantedAdministration`, `repeatsTheRevokedAdministration`                                                                       | replayed ou answered               |
| `InterruptedInvitationTest.adoptsTheConfirmedAccountLeftWithoutAPerson`, `adoptsTheConfirmedAccountWhenCreatingAPerson`, `repeatsTheInvitationInsteadOfAlreadyMember`, `theLoserThatFindsTheMemberRepeatsTheWinnerAnswer` | answered                           |
| `…invitesAsPendingThePersonRegisteredBeforeTheMembership`                                                                                                                                                                 | `assertTrue(pending())`            |

### `:access:test` (`KeyedRequestsTest`)

| Teste                                                         | Asserção esperada                      |
| ------------------------------------------------------------- | -------------------------------------- |
| `answersTheFirstResultWhenTheCreationIsRepeated`              | mesmo `id`, vem outro                  |
| `answersTheDeletionAgainInsteadOfNotFound`                    | `204`, vem `404`                       |
| `refusesTheSameKeyWithAnotherBody`                            | `409`, vem `201`                       |
| `refusesAWriteWithoutTheKey`, `refusesAKeyLongerThanTheLimit` | `400`, vem `201`                       |
| `answersConflictWhileTheSameRequestIsStillRunning`            | `409`, vem `201`                       |
| `logsAndMeasuresTheRecognisedRepetition`                      | linha `Request replayed operation=`    |
| `logsAndMeasuresTheRefusedKeyReuse`                           | `409`, vem `201`                       |
| `logsAndMeasuresTheRequestStillInProgress`                    | linha `Request in progress operation=` |

### `:board:test`

`AccessGrantsSignedOutTest.doesNotTurnTheRefusedSessionIntoAnInternalFailure`: `assertFalse(failure instanceof IllegalStateException)`. **Continua vermelho até o passo 3**, e não sai no passo 2.

## Já nascem verdes

- `:idempotency:test`: `IdempotencyKeyTest.acceptsKeysFrom1To128VisibleCharacters`, `RequestHashTest.isTheSameForTheSameRequest`, `ReplayTest.findsNothingForANewKey`, `keepsAReceiptForADay`.
- `:access-core:test`: `WorkspaceCommandReplayTest.doesNotAnswerOnePersonWithTheReceiptOfAnother`, `PlatformCommandReplayTest.keepsNoReceiptForAWriteThatChangesNothing`, `InterruptedInvitationTest.doesNotAdoptAnAccountWithAnUnconfirmedEmail`, e os testes que já existiam.
- `:access:test`: `KeyedRequestsTest.acceptsAWriteThatCarriesTheKeyWithTheSameAnswer` (entrada 35), `addsAKeyToTheWritesOfTheOtherTests` (prova que o filtro abaixo está ligado), e os testes que já existiam.

## Arquivos

- `packages/idempotency/src/test/java/dev/processplatform/idempotency/`: `IdempotencyKeyTest`, `RequestHashTest`, `ReplayTest`, `ReceiptTest` (novos).
- `access/core/src/test/…/application/service/`: novos `InMemoryReceipts`, `KeyedLegalWorkspace`, `WorkspaceCommandReplayTest`, `MemberCommandReplayTest`, `PlatformCommandReplayTest`, `InterruptedInvitationTest`; com as formas com recibo `InMemory{Workspaces,Roles,Groups,Memberships,People}`; com `findByEmail` e `unverified` o `InMemoryIdentityAdministration`.
- `access/src/test/…/adapters/`: novo `out/persistence/InMemoryReceipts` (`@Mock`); formas com recibo nos cinco `InMemory*`; `findByEmail` no `out/identity/InMemoryIdentityAdministration`; novos `in/rest/IdempotencyKeys` e `in/rest/KeyedRequestsTest`; `CapturedLog.ofTheService()`.
- `access/src/test/resources/META-INF/services/io.quarkus.test.junit.callback.QuarkusTestBeforeEachCallback` (novo).
- `board/src/test/…/adapters/out/rest/AccessGrantsSignedOutTest.java` (novo).

## Decisões

| Questão e opções                                                                                                                                                     | Escolhida                                              | Por quê                                                                                                                                               | Fonte                                                                 |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- |
| Testes REST antigos do `access` gravam sem chave e quebrariam no passo 2: (a) editar cada pedido; (b) filtro de teste que põe uma chave nova; (c) deixar para depois | b                                                      | um ponto só, verde antes e depois; (c) faria o passo 2 mexer em teste                                                                                 | pedido (entrada 35); `regras-comuns.md` (refatoração sem mudar teste) |
| Recibo sem os outros membros dos grupos: provar no núcleo ou no adaptador                                                                                            | núcleo                                                 | o adaptador de recibo ainda não existe. **Isso fixa a opção (a) do retorno do backend** (o caso de uso tira os membros)                               | `acesso-backend-1.md`, "Decisão em aberto"                            |
| Corrida: threads ou leitura que não vê o recibo (`missNext`) e disputa sem recibo (`contendNext`)                                                                    | controles no substituto                                | determinístico                                                                                                                                        | desenho 1.4                                                           |
| Pedido sem chave: status                                                                                                                                             | `400 invalid_input`                                    | o `board` descreve `400` para chave ausente; o `code` não foi conferido por execução                                                                  | `board/…/ColumnWipLimitResource.java:35`; desenho 2                   |
| "Em andamento": nome da linha e da medida                                                                                                                            | `Request in progress operation=`, `RequestsInProgress` | **proposta do backend, fora da seção 6 do desenho**                                                                                                   | `acesso-backend-1.md`, "Log e medida"                                 |
| Pedido em voo na saída: (a) teste HTTP no `access`; (b) unitário no `AccessGrants` do `board`; (c) não testar                                                        | b                                                      | o `500` das issues nasce no `AccessGrants` dos consumidores; o tipo novo (`AccessRefused`) ainda não existe, então a asserção só nega a falha interna | #326; desenho 4.1                                                     |

## Não coberto e o que depende de outro papel

- **O caso do quadro depois do logout não foi reproduzido de ponta a ponta.** O teste do `board` prova só que um `401` do `access` vira falha interna hoje. O status `401`/`403`/`503` por serviço é dos testes do passo 3.
- O teste antigo `board/…/AccessGrantsTest.turnsAFailedQueryIntoAnInternalFailure` afirma o comportamento errado para `401`: muda no passo 3 (qa), e os quatro serviços irmãos precisam do mesmo caso.
- **Adaptador do DynamoDB sem teste:** transação com a condição do recibo, `expiresAt` conferido na leitura, `TransactionConflict` virando `ReceiptContended`, serialização da imagem. O tipo ainda não existe. Os `Dynamo*Test` que esperam `putItem`/`updateItem` devem quebrar quando a escrita virar transação: é rodada de qa depois que o backend escolher Enhanced ou baixo nível.
- A imagem serializada não foi testada (os substitutos guardam o objeto).
- `register` que devolve outra pessoa (identidade já ligada) não grava recibo: o substituto respeita, sem teste próprio.
- Se o passo 2 remover o `execute` antigo, os testes atuais do `access-core` deixam de compilar (decisão de quem orquestra).
