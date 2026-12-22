# Casos a portar para testes de modelos (rodada 10.10-B)

Anotado antes de remover do código, na rodada 10.10-A. Cada caso diz o que verificava e de onde saiu (caminho do arquivo no estado atual da árvore, antes da remoção). A descrição vem do nome do método e do contexto da regra retirada; o corpo desses casos não foi relido linha a linha, e a portagem deve reler o corpo antes de escrever o modelo.

Regra de origem: `P39` do plano (as três reações viram modelos de automação; as barreiras ficam).

## Arquivos inteiros removidos

### `apps/backend/board/core/src/test/java/dev/processplatform/board/core/domain/model/ParentFollowsChildrenTest.java` (8 casos)

Regra antiga `parentFollowsChildren` (classe `ParentFollowsChildren`, retirada). O modelo novo é `parentFollowsChildren` (gatilho `card.moved`), e o caso de arquivado vai para o modelo `parentFollowsArchivedChildren`.

1. `sendsTheParentToTheDoneColumnWhenEveryChildIsThere`: o pai vai para a coluna de conclusão quando todos os filhos estão nela.
2. `keepsTheParentWhileAChildIsOutsideTheDoneColumn`: o pai fica enquanto um filho está fora da conclusão.
3. `keepsTheParentWithoutChildren`: pai sem filhos não se move (condição `irmaos.total > 0`).
4. `keepsTheParentThatIsAlreadyInTheDoneColumn`: pai já na conclusão não se move.
5. `keepsTheArchivedParent`: pai arquivado não se move (no modelo novo, resultado `ignorada`).
6. `keepsTheParentWhenTheRuleIsOff`: com a regra desligada, o pai não se move (não existe mais no modelo; a ligação é a automação, ligada ou desligada).
7. `keepsTheParentWhenTheBoardHasNoDoneColumn`: quadro sem coluna de conclusão não move o pai.
8. `requiresTheBoardAndTheParent`: a regra exige quadro e pai carregados.

### `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/FollowDoneChildrenTest.java` (13 casos de teste; helpers `place` e `bothChildrenDone` saem junto)

Regra antiga `FollowDoneChildren` (classe retirada), que reagia a `card.moved` e a `card.archived`. Portar para os modelos `parentFollowsChildren` (`card.moved`) e `parentFollowsArchivedChildren` (`card.archived`, novo).

9. `movesTheParentToTheEndOfTheDoneColumnWithTheLastChild`: o pai vai ao fim da coluna de conclusão com o último filho (posição no fim da coluna).
10. `movesAsTheSystemWithTheCauseAndTheCorrelationOfTheFact`: o movimento sai como sistema, com a causa e a correlação do fato (ator `system`, `causationId` = evento).
11. `leavesTheParentWhileAChildIsOutsideTheDoneColumn`: o pai fica enquanto um filho está fora da conclusão.
12. `followsTheLastPendingChildThatWasArchived`: arquivar o último filho pendente leva o pai (caso do `card.archived`; no modelo novo, contagem só de filhos não arquivados).
13. `climbsTheHierarchyOneFactAtATime`: a reação sobe a hierarquia um fato por vez (o pai dos pais só reage no fato seguinte).
14. `doesNothingWhenTheFactIsRepeatedAfterTheParentMoved`: fato repetido depois do movimento não age (idempotência por recibo).
15. `doesNothingWhenTheRuleIsOff`: regra desligada não age.
16. `doesNothingForTheChildThatIsGoneOrHasNoParent`: filho removido ou sem pai não age.
17. `doesNothingWhenTheParentOrItsBoardIsGone`: pai ou quadro ausente não age.
18. `endsRefusedWhenABlockerHoldsTheParent`: o movimento do pai é recusado por bloqueador (barreira `doneWaitsBlockers`; a barreira fica no movimento, então esta asserção volta pelo caminho da barreira, não pelo modelo).
19. `endsRefusedWhenTheDoneColumnIsLocked`: coluna de conclusão travada recusa o movimento.
20. `answersConflictWhenEveryAttemptIsDisputed`: tentativas em disputa respondem conflito.
21. `requiresEveryPartOfTheCommand`: o comando exige todas as partes.

Obs.: os casos 18 e 19 (recusas por barreira) testam a barreira, que fica; a portagem pode levá-los para `DoneEntryTest` se já não cobrirem o mesmo caminho. Conferir antes de portar.

## Casos parciais removidos ou ajustados

### `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/CloseCardRunTest.java` (linhas 104 a 201)

Regra antiga `processEndMovesCard` (ramo de conclusão de `CloseCardRun`, retirado). O modelo novo é `processEndMovesCard` (gatilho `run.closed`, condição `entrada.evento.causa == "completed"`, ação `MoveCard(EVENT_CARD, Done)`).

22. `movesTheCardToTheDoneColumnWhenTheProcessCompletes` (linha 104): fim da execução concluída move o cartão para a conclusão.
23. `onlyReleasesTheCardWhenTheRuleIsOff` (linha 128): regra desligada só libera a reserva (no modelo novo, sem regra; o caso vira "sem automação, só libera").
24. `releasesTheCardEvenWhenTheDoneColumnRefusesIt` (linha 138): a conclusão recusada não impede a liberação da reserva (a liberação FICA; o caso passa a testar só a liberação quando a automação falha).
25. `onlyReleasesTheCardAlreadyInTheDoneColumn` (linha 151): cartão já na conclusão só libera a reserva (no modelo: resultado `ignorada` ou sem efeito).
26. `endsTheWaitWhenTheEndOfTheProcessMovesTheCard` (linha 200): o fim do processo que move o cartão encerra a espera. Parte do movimento sai; a parte de encerrar a espera FICA (a espera é do `CloseCardRun`). Conferir o corpo antes de portar.

Ficam no `CloseCardRunTest`: `storeTheRunningContract`, `releasesTheRunOfTheCard`, `keepsTheRunOfANewerExecution`, `ignoresACardThatDoesNotExist`, `onlyReleasesTheCardOfACancelledRun`, `onlyReleasesTheCardOfABoardThatDoesNotExist`, `endsTheWaitOfTheClosedRunAndTakesItOutOfTheQueue`, `clearsTheExpiredWaitThatIsNoLongerQueued`. Essas são da liberação e da espera, não da regra retirada.

### `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/CardChildrenTest.java`

27. `inheritsTheAssigneeAndTheLabelsWithTheRule` (linha 119): herança síncrona do responsável e das etiquetas pela regra `childInherits` na criação. Retirada (a herança passa a ser o modelo `childInherits`, assíncrono, depois do `card.created`).
28. `convertsWithTheInheritanceOfTheRule` (linha 159): conversão de item de checklist em filho herda pela regra. Retirada pelo mesmo motivo.

### `apps/backend/board/core/src/test/java/dev/processplatform/board/core/domain/model/CardHierarchyTest.java`

29. `inheritsTheAssigneeAndTheLabelsTheCatalogStillHas` (linha 214): `Card.inheritFrom` com o catálogo de etiquetas. Retirado com `Card.inheritFrom`.
30. `inheritsOnlyWithTheRuleOfTheBoard` (linha 235): `Board.inherited` só com a regra ligada. Retirado com `Board.inherited`.

### `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/OutboxFactsTest.java`

Parte de política (`FollowDoneChildren` e `ParentFollowsChildren`, linhas de 95 a 115 e 209). A parte de admissão de vagas (`admitsTheWaitsOf...`, `leavesToTheReconcilerTheFactWithoutTheBoardOrTheColumn`, `goesOnWhenTheAdmissionIsDisputedOrApplied`, `failsTheRecordWhenTheAdmissionFailsForAnotherReason`, `requiresThePolicyTheAdmissionAndTheReader`) FICA e precisa só de construtor novo.

31. `sendsTheChildThatChangedColumnToThePolicyWithTheFactCause` (linha 112): o filho que muda de coluna chega à política com a causa do fato. Retirado (o gatilho de política vira `card.moved` de automação).
32. `sendsTheArchivedCardThatWasChosenButNotItsDescendants` (linha 130): cartão arquivado escolhido vai à política, não os descendentes. Retirado; o caso novo fica em `card.archived` com contagem de não arquivados.
33. `ignoresWhatIsNotTheInsertOfAFactThePolicyFollows` (linha 141): fato que a política não segue é ignorado. Retirado (a lista de gatilhos mudou).
34. `completesAfterThePolicyMovedOrWasRefused` (linha 180): a conclusão depois de a política mover ou recusar. Retirado com a política.
35. `failsTheRecordWhenThePolicyFails` (linha 195): falha da política marca o registro como falho. Retirado com a política.
36. `answerWithNothingToDo` (linha 56): nada a fazer responde sem efeito. Conferir: pode ficar se só usa o caminho de admissão.

Observações: o caso `ignoresTheMoveInsideTheSameColumn` (linha 123) e `discardsTheMalformedFact` (linha 161) ficam como casos de leitura do fato; confirmar no corpo antes de remover. `admitsNothingForTheMoveInsideTheSameColumn` (232) fica.

### `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/FlociFollowChildrenTest.java`

37. Casos Floci que exercitam `FollowDoneChildren`, `ParentFollowsChildren` e a herança síncrona. A lista exata dos métodos ainda não foi levantada nesta rodada; cada caso entra aqui antes da remoção (ver anotação a completar na próxima rodada).

## Contagem até agora

- Arquivos inteiros: 2, com 21 casos (13 em FollowDoneChildrenTest e 8 em ParentFollowsChildrenTest).
- Casos parciais anotados: 5 (CloseCardRunTest) + 2 (CardChildrenTest) + 2 (CardHierarchyTest) + 6 (OutboxFactsTest) = 15.
- Pendente da contagem anterior: resolvido nesta rodada (FlociFollowChildrenTest removido e anotado no adendo 2).

## Adendo da rodada 10.10-A (remoções feitas depois da lista acima)

Confirmado pelo uso do mock `follow` (`verify(follow...)`, `when(follow.execute...)`) no arquivo antes da remoção. Caminho de origem: `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/OutboxFactsTest.java`.

- 36 (era "conferir"): o `@BeforeEach` `answerWithNothingToDo` (linha 56) tinha dois stubs: o do `follow` (só política, removido) e o do `admit` (IGNORED, padrão da admissão). Restaurado como `@BeforeEach` só com o stub de admissão; não é caso de teste, então não entra na contagem.
- 33 e 34: `ignoresTheMoveInsideTheSameColumn` (linha 123, `verify(follow, never())`) e `discardsTheMalformedFact` (linha 161, `verify(follow, never())`). Removidos. Portagem: o caso "mover dentro da mesma coluna não dispara a regra" vira teste do gatilho `card.moved` (modelo `parentFollowsChildren`); o caso do fato malformado vira teste do `OutboxFacts` na leitura, sem política.
- `ignoresWhatIsNotTheInsertOfAFactThePolicyFollows` (linha 141): removido (era o item 33 da lista, nome corrigido).
- Admissão mantida. Removidas só duas asserções `verify(follow, never())` dos casos `admitsTheWaitsOfTheColumnOfEveryArchivedCard` e `admitsTheWaitsOfTheWaitThatWentBackToTheQueue` (o mock não existe mais). O caso `requiresThePolicyTheAdmissionAndTheReader` foi renomeado para `requiresTheAdmissionAndTheReader` e perdeu a checagem de nulo do mock de política.
- Construtor do teste: `OutboxFacts(admit, AutomationRunsStub.none(), JSON)`, o construtor de produção de três argumentos.

Contagem atualizada dos casos retirados neste arquivo: 7 casos de teste (sendsTheChildThatChangedColumnToThePolicyWithTheFactCause, sendsTheArchivedCardThatWasChosenButNotItsDescendants, ignoresWhatIsNotTheInsertOfAFactThePolicyFollows, completesAfterThePolicyMovedOrWasRefused, failsTheRecordWhenThePolicyFails, ignoresTheMoveInsideTheSameColumn, discardsTheMalformedFact), mais os helpers sentCommand e movedParent.

## Adendo 2: `FlociFollowChildrenTest` (removido inteiro)

Caminho de origem: `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/FlociFollowChildrenTest.java`. Versão íntegra no HEAD: `git show HEAD:apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/FlociFollowChildrenTest.java` (o arquivo tem alteração não commitada desta entrega, então o HEAD é a versão de referência; os helpers que a portagem reaproveita estão lá).

Os três casos de teste verificavam o pai seguindo os filhos pelo stream contra o Floci, todos da regra retirada:

38. `movesTheParentAfterTheLastChildOnceEvenWithTheRecordRepeated`: o pai vai para a conclusão depois do último filho, uma vez, mesmo com o registro repetido (idempotência). Portagem: Floci do modelo `parentFollowsChildren` (gatilho `card.moved`).
39. `theDeployedConsumerMovesTheParentFromTheStream`: o consumidor implantado move o pai a partir do stream. Portagem: mesmo teste de ponta a ponta, agora pelo `RunAutomations`.
40. `leavesTheParentWhileAChildIsPending`: o pai fica enquanto um filho está pendente. Portagem: caso negativo do modelo `parentFollowsChildren`.

Helpers que saem junto (infraestrutura Floci de leitura do stream e do workspace): `purchases`, `target`, `card`, `move`, `request`, `columnOf`, `columnWithin`, `awaitTheParentMove`, `parentMoveLanded`, `latestIterators`, `recordsUntilMoved`, `movedEventOf`, `movedEventIn`, `text`, `handle`, `causedBy`, `systemMoves`, `itemsOfTheWorkspace`, `scan`, `awaited`, e `removeTheWorkspace` (limpeza do workspace, que a portagem reaproveita). A classe interna `Purchases` e `DynamoJson` também saem.

Contagem: 3 casos Floci anotados (38 a 40), mais os helpers listados.

## Adendo 3: correções da revisão do advisor (rodada 10.10-A)

- **Voltaram ao `OutboxFactsTest`** (eram remoção indevida, porque testam comportamento que continua no `OutboxFacts`): `discardsTheMalformedFact` e `ignoresWhatIsNotTheInsertOfAFactThePolicyFollows`, restaurados do HEAD com a asserção trocada por `verify(admit, never())` e `verify(runs, never())`. Do segundo saiu a linha `card.created.v1` com corpo `{}`, porque `card.created` agora é fato de automação (`AUTOMATED`) e a premissa do caso deixou de valer; o caso de criação fica no `OutboxFactsAutomationTest`. A contagem de casos removidos cai para 5 (sendsTheChild..., sendsTheArchived..., completesAfter..., failsTheRecord..., ignoresTheMoveInsideTheSameColumn) e 0 do `@BeforeEach`.
- **Perda de aspecto em `CloseCardRunTest.onlyReleasesTheCardOfACancelledRun`** (HEAD: `storeRules(PROCESS_END_MOVES_CARD)` antes de `close(RunCause.CANCELLED)`): o caso prova que uma execução cancelada não move o cartão mesmo com a regra ligada. Sai o aspecto "com a regra ligada", e o caso fica com a liberação e o cartão na coluna de origem. Portagem (10.10-B): o modelo `processEndMovesCard` com `run.closed` de causa `cancelled` (ou qualquer causa diferente de `completed`) não age; o caso equivalente é um teste do modelo.
- **Perda de aspecto em `FinishDelegatedCardTest.onlyReleasesTheLinkOfAChildAlreadyInTheDoneColumn`** (HEAD: `storeRules(PARENT_FOLLOWS_CHILDREN)` com o filho já na conclusão): o caso prova que concluir uma etapa com o filho na conclusão libera o vínculo e não mexe no pai. Sai o aspecto "o pai não é movido pela conclusão", porque esse movimento agora é do modelo `parentFollowsChildren`, em automação. Portagem: caso de modelo (o pai não move quando o filho chega à conclusão pela tarefa; a regra do modelo age por `card.moved`, a tarefa só libera o vínculo).
- **Verificação do `FinishDelegatedCard`**: `git diff HEAD` não mostra alteração em `FinishDelegatedCard.java`; a única mudança em `CardPolicy.java` são adições para o caminho de sistema (`forSystem`, `systemApply`, `systemPlanned`). O comportamento do `FinishDelegatedCard` é o de HEAD.
- **`ignoresTheMoveInsideTheSameColumn` continua removido, com decisão pendente**: o HEAD afirmava que a política de filhos não reage a movimento dentro da mesma coluna (`verify(follow, never())`). No código atual, `OutboxFacts.automated` não filtra coluna igual: todo `card.moved` roda as automações do quadro, e o modelo age pelo estado (pai já na conclusão). Restaurar o caso pede decidir se o gatilho de movimento só vale para troca de coluna. Pendente no relatório; a portagem (10.10-B) fica com o caso.
