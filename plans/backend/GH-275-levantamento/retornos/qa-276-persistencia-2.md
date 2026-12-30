# Retorno do qa: segunda rodada da persistência da sugestão (#276, passo 1.6)

**Estado: escrito e conferido só por leitura. Nada foi compilado, formatado nem testado.**

## Para confirmar antes do backend

A linha das cinco disputas ficou numa porta nova: `void gaveUp(WorkspaceId, SuggestionId, int attempts)` em
`OpenRequestStore` (decisão 1). Se a escolha for outra, mudam `RequestSlotsTest` e `DynamoOpenRequestsDisputeTest`.

## Ordem de execução

Há erro de compilação nos dois conjuntos até as assinaturas existirem, e ele esconde os verdes junto. Então:

1. o backend entrega só as assinaturas abaixo, sem comportamento (`gaveUp` vazio, parâmetros novos ignorados);
2. `spotlessApply` e `:assistance-core:test :assistance-persistence:test`: os verdes passam e os vermelhos da lista falham;
3. o backend implementa.

## Assinaturas que o código precisa ganhar

1. `RequestSuggestion.Ports(settings, drafts, suggestions, spending, queue, OpenRequestStore openRequests)`
2. `CancelSuggestion(grants, settings, suggestions, OpenRequestStore openRequests, clock)`
3. `AnswerSuggestion(settings, suggestions, progress, spending, reservations, permissions, inference, tools,
   OpenRequestStore openRequests, WorkspaceClosures closures, limits, clock)`
4. `OpenRequestStore.gaveUp(WorkspaceId workspace, SuggestionId suggestion, int attempts)`, `void`
5. `DynamoOpenRequests(dynamo, table, clock, WriteDisputeLines disputes)`, de pacote; o público de três argumentos segue

Sem assinatura que os testes exijam para compilar:

- `AssistanceError.Code.WORKSPACE_DELETED` (`workspace_deleted`) e `AssistanceError.workspaceDeleted()`. O teste confere
  só `code().name()`, não a mensagem (`board` e `run` usam textos diferentes).
- Atributos do mês `committed` e `spent` (hoje `spentMicros` e `settledMicros`).
- Remover `Spending.add` e, em `DynamoSpending`, `add`, `sum`, `mark`, `isAlreadyCharged` (e
  `SuggestionItems.CHARGED_ATTEMPTS`, se ficar sem uso). O fixture compila antes e depois.

## O que não compila até lá

| Projeto      | Arquivo                                            | Assinatura |
| ------------ | -------------------------------------------------- | ---------- |
| núcleo       | `RequestSuggestionTest`                            | 1          |
| núcleo       | `CancelSuggestionTest`, `SuggestionPermissionTest` | 2          |
| núcleo       | `AnswerBench` (e quem o usa)                       | 3          |
| núcleo       | `RequestSlotWiringTest`                            | 1, 2, 3    |
| persistência | `DynamoOpenRequestsDisputeTest`                    | 4, 5       |

## O que fica vermelho, já compilando

| Arquivo                         | Testes                                                                                                             | Falha esperada                                          |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------- |
| `RequestSlotWiringTest`         | `takesASlot...`, `refusesTheFourth...`, `acceptsTheRepetition...`, os 5 `freesTheSlot...`, `acceptsANewRequest...` | nenhuma vaga é reservada; o quarto pedido é aceito      |
| `RequestSlotWiringTest`         | `endsWithoutCallingTheProvider...`                                                                                 | o modelo é chamado                                      |
| `RequestSlotsTest`              | `failsAndReportsTheDispute...`, `leavesTheSlot...ReportsTheDispute...`                                             | `givenUp` vazio                                         |
| `DynamoClosedWorkspaceTest`     | os 4                                                                                                               | grava com `PutItem`, sem `ConditionCheck`, e não recusa |
| `DynamoSpendingTest`            | `readsWhatTheMonthAlreadySpent`                                                                                    | lê `spentMicros`, acha 0                                |
| `DynamoSpendReservationsTest`   | `keepsWhatIsCommittedApartFromWhatWasSpent`                                                                        | não há `committed`                                      |
| `DynamoOpenRequestsDisputeTest` | `writesTheDisputeLine...`                                                                                          | `gaveUp` não grava linha                                |

`takesNoSlotForARequestThatTheSpendLimitRefuses` e `keepsNoSlotWhenTheSuggestionCannotBeStored` passam com as assinaturas
vazias: são guardas da ligação, e ficam vermelhos se a vaga for reservada antes do gasto ou não for devolvida na falha.

## Sabotagem de cada verde

Nenhuma foi executada. Cada linha diz o que tirar para o teste cair.

| Teste                                 | Tirar ou trocar                                                                                                                       |
| ------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| `StopSuggestionTest`                  | `requireCancellableBy` (outra pessoa); o `isAwaitedAt` (encerrada e prazo); o `find` depois de `written=false`; exigir a chave ligada |
| `DynamoSuggestionStopsTest`: parada   | a condição `#status = :pending`; o `if_not_exists`; o `written(...)` de `requestStop`                                                 |
| idem: `control`                       | o ramo `STOP_REQUESTED_AT` ou o `ENDED` de `controlOf`                                                                                |
| idem: `pendingIn`                     | o laço de `pages`; o `filter(this::isKept)`; o `consistentRead`                                                                       |
| idem: `partsAfter`                    | o `seq + 1`; o `~`                                                                                                                    |
| `ReadSuggestionPartsTest`             | o `Math.max(0, ...)`; o ramo `EXPIRED`; passar pelo `ReadSuggestion`                                                                  |
| `OpenRequestsTest`                    | o `LIMIT`; o `containsKey` de `reserving` ou `releasing`; o `removeIf` de `openAt` (ou `isAfter` por `isBefore`)                      |
| `RequestSlotsTest`                    | as novas tentativas (`ATTEMPTS`); o atalho `changed.equals(current)`; o `orElseThrow`                                                 |
| `DynamoOpenRequestsTest`              | a condição de versão; `attribute_not_exists`; o `recoverWithItem(FALSE)`; o `consistentRead`; o TTL pelo maior prazo                  |
| `ListSuggestionChangesTest`           | o filtro `isVisibleTo`; a permissão da intenção; repassar `cursor` e `hasMore`                                                        |
| `DynamoChangedSuggestionsTest`        | o `continue` do item igual ao cursor; o `hasMore`; o índice; `REFUSALS`                                                               |
| `DynamoWorkspaceClosuresTest`         | a condição de `markClosed`; o `recoverWithNull`; o `consistentRead`                                                                   |
| `CloseWorkspaceSuggestionsTest`       | o `markClosed`; o `select().where(concluded)`; o laço de `conclude`                                                                   |
| `AnswerStorageTest`                   | o `onFailure(RecordTooLarge.class)`; a soma de `overrunMicros`                                                                        |
| `PartRecordTest`                      | qualquer campo de `toValues`; o `EXPLAINED`                                                                                           |
| `DynamoSuggestionsTest` (2 novos)     | `gsi1pk`/`gsi1sk` no `create`; `revision` e `changedNow` no `conclude`                                                                |
| `DynamoSuggestionProgressTest` (novo) | `ADD #revision :one` ou `#changed` em `advanced`                                                                                      |
| `DynamoSpendingTest` (2 disputas)     | `retryingConflicts` em `disputed`; o `RETRIES`                                                                                        |

Nos itens da seção do backend, `record_too_large` e `overrunMicros` estão em `AnswerStorageTest`, e a falha de 400 KB
segue em `DynamoItemSizeTest`.

## Arquivos

Núcleo (`apps/backend/assistance/core/src`):

- `testFixtures`, novos: `InMemoryOpenRequests`, `InMemoryClosures`. Alterados: `Scenario` (`openRequests`, `closures`),
  `InMemoryAssistance` (`add` sem `@Override`, falhando), `InMemoryReservations` (o reservado entra no gasto do mês).
- `test`, novos: `OpenRequestsTest`, `PartRecordTest`, `RequestSlotWiringTest`, `RequestSlotsTest`, `StopSuggestionTest`,
  `ReadSuggestionPartsTest`, `ListSuggestionChangesTest`, `CloseWorkspaceSuggestionsTest`, `AnswerStorageTest`.
- `test`, alterados (só a construção): `RequestSuggestionTest`, `CancelSuggestionTest`, `SuggestionPermissionTest`,
  `AnswerBench`.

Persistência (`packages/assistance-persistence/src/test`):

- Novos: `DynamoClosedWorkspaceTest`, `DynamoOpenRequestsTest`, `DynamoOpenRequestsDisputeTest`,
  `DynamoWorkspaceClosuresTest`, `DynamoSuggestionStopsTest`, `DynamoChangedSuggestionsTest`.
- Alterados: `MockedDynamo` (`written()`, `refusesInTransaction`), `DynamoSpendingTest`, `DynamoSpendReservationsTest`,
  `DynamoSuggestionsTest`, `DynamoSettingsTest`, `DynamoSuggestionProgressTest`.

`DynamoSuggestionsTest` e `DynamoSettingsTest` passaram a ler o item gravado por `written()`, que aceita `PutItem` ou
transação: seguem verdes antes e depois. Saíram os 4 testes de `add`; os casos deles estão em
`DynamoSpendReservationsTest` (grava junto, não soma duas vezes, disputa) e em 2 testes novos de `DynamoSpendingTest`
(disputa que não termina, na reserva; conflito na liquidação).

## Decisões

| #   | Questão                           | Opções                                                                                                                                                                                 | Escolhida                                                            | Porquê e fonte                                                                                                                                                 |
| --- | --------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Onde nasce a linha das 5 disputas | a) porta `gaveUp`, adaptador grava; b) o laço desce para o adaptador (muda `save` e os dois casos de uso); c) o caso de uso devolve o fato e o entrypoint registra (não há entrypoint) | a                                                                    | o laço está no núcleo e o `WriteDisputeLines` é da lib `outbox`, usada no adaptador; relatório, entrada 91                                                     |
| 2   | Quando a linha sai                | só na liberação; na reserva e na liberação                                                                                                                                             | nas duas                                                             | o pedido diz "a vaga que perde cinco disputas", sem restringir                                                                                                 |
| 3   | Onde o `committed`/`spent` vale   | só os atributos da tabela; renomear também `MonthlySpend`                                                                                                                              | só os atributos                                                      | a decisão da entrada 91 é sobre o atributo; desenho, linhas 221 e 266 a 268. `MonthlySpend.spentMicros` segue com o reservado dentro: **vale decidir se muda** |
| 4   | Vaga ao excluir o espaço          | liberar em `CloseWorkspaceSuggestions`; não liberar                                                                                                                                    | não testado                                                          | o espaço excluído não recebe pedido; o item vence pelo TTL                                                                                                     |
| 5   | Ordem na criação                  | reservar antes de tudo; depois das recusas                                                                                                                                             | depois: recusa por gasto não ocupa vaga, e falha ao gravar a devolve | evita vaga presa por pedido que não existiu                                                                                                                    |
| 6   | Prazo da vaga                     | prazo da sugestão; validade (1 h)                                                                                                                                                      | prazo da sugestão                                                    | o pedido diz que vencer libera                                                                                                                                 |
| 7   | `add` no fixture                  | tirar o método (não compila hoje); manter com `@Override` (quebra depois); sem `@Override`, falhando                                                                                   | a terceira                                                           | atravessa os dois momentos e prova que ninguém chama                                                                                                           |
| 8   | Recusa na transação               | posição fixa do `ConditionCheck`; escolher pelo tipo da escrita                                                                                                                        | pelo tipo                                                            | não impõe a ordem ao backend                                                                                                                                   |

## Sem teste

- A disputa (`TransactionConflict`) nas transações novas de `create` e `save`: o pedido não a cita.
- `OpenRequests` com o item gravado corrompido; a leitura eventual do índice (só no Floci).
- Nenhum teste de Floci: a tabela ainda não existe no Terraform.
