package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnGuard;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.TaskId;
import io.smallrye.mutiny.Uni;

class GuardedColumnsTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final List<String> DURING_RUN = List.of(
      ColumnGuard.DECIDE_TASK, ColumnGuard.CANCEL_RUN);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final MoveCard moveCard = new MoveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      purchases.tasks, CLOCK);
  private final CreateCard createCard = new CreateCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      () -> new CardId("card-new"), CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static BoardBindingVersion guarding(CardTypeMatch type,
      ManualColumnChanges manual, ColumnId... guarded) {
    return BindingSamples.version(ID, BindingSamples.REVIEW, 2,
        new BindingTerms(new BindingTrigger.ByColumn(TODO, type),
            BindingSamples.PROCESS, List.of(), List.of(guarded), manual));
  }

  private void storeContract(Card card) {
    ExecutionSamples.store(purchases, card);
  }

  private static Card contract() {
    return PurchasesBoard.card(CONTRACT, TODO, 1, Position.first(),
        "Contrato");
  }

  private Uni<CardView> moveTo(ColumnId target) {
    return moveCard.execute(new MoveCard.Command(WORKSPACE, CONTRACT, target,
        Optional.empty(), Optional.empty(), REQUEST));
  }

  private static BoardError refusal(Uni<?> pending) {
    return assertThrows(BoardError.class, () -> await(pending));
  }

  @Test
  void refusesTheRunningCardThatAPersonTakesToAGuardedColumn() {
    BoardBindingVersion binding = guarding(CardTypeMatch.any(),
        ManualColumnChanges.ALLOWED, DOING);
    purchases.bindings.put(WORKSPACE, binding);
    storeContract(ExecutionSamples.running(contract(), binding, "run-1"));

    BoardError error = refusal(moveTo(DOING));

    assertEquals(BoardError.Code.CARD_GUARDED_COLUMN, error.code());
    assertEquals(DURING_RUN, error.allowedActions());
  }

  @Test
  void letsTheRunningCardGoToAColumnTheBindingDoesNotGuard() {
    BoardBindingVersion binding = guarding(CardTypeMatch.any(),
        ManualColumnChanges.ALLOWED, DOING);
    purchases.bindings.put(WORKSPACE, binding);
    storeContract(ExecutionSamples.running(contract(), binding, "run-1"));

    assertEquals(DONE, await(moveTo(DONE)).card().column());
  }

  @Test
  void refusesAnyColumnChangeDuringARunThatBlocksManualChanges() {
    BoardBindingVersion binding = guarding(CardTypeMatch.any(),
        ManualColumnChanges.BLOCKED);
    purchases.bindings.put(WORKSPACE, binding);
    storeContract(ExecutionSamples.running(contract(), binding, "run-1"));

    BoardError error = refusal(moveTo(DONE));

    assertEquals(BoardError.Code.CARD_GUARDED_COLUMN, error.code());
    assertEquals(DURING_RUN, error.allowedActions());
  }

  @Test
  void letsTheRunningCardChangePlaceInsideItsColumn() {
    BoardBindingVersion binding = guarding(CardTypeMatch.any(),
        ManualColumnChanges.BLOCKED, TODO);
    purchases.bindings.put(WORKSPACE, binding);
    storeContract(ExecutionSamples.running(contract(), binding, "run-1"));

    assertEquals(TODO, await(moveTo(TODO)).card().column());
  }

  @Test
  void letsTheRunningCardMoveWhenThePinnedVersionIsGone() {
    BoardBindingVersion binding = guarding(CardTypeMatch.any(),
        ManualColumnChanges.BLOCKED);
    storeContract(ExecutionSamples.running(contract(), binding, "run-1"));

    assertEquals(DONE, await(moveTo(DONE)).card().column());
  }

  @Test
  void refusesTheFreeCardThatAPersonTakesToAColumnGuardedForItsType() {
    purchases.bindings.put(WORKSPACE,
        guarding(CardTypeMatch.any(), ManualColumnChanges.ALLOWED, DONE));
    storeContract(contract());

    BoardError error = refusal(moveTo(DONE));

    assertEquals(BoardError.Code.CARD_GUARDED_COLUMN, error.code());
    assertEquals(List.of(ColumnGuard.START_RUN), error.allowedActions());
  }

  @Test
  void letsACardOfAnotherTypeIntoTheGuardedColumn() {
    purchases.bindings.put(WORKSPACE,
        guarding(CardTypeMatch.of(ORDER), ManualColumnChanges.ALLOWED, DONE));
    storeContract(contract());

    assertEquals(DONE, await(moveTo(DONE)).card().column());
  }

  @Test
  void letsTheChildThatExecutesADelegatedStepIntoTheGuardedColumn() {
    purchases.bindings.put(WORKSPACE,
        guarding(CardTypeMatch.any(), ManualColumnChanges.ALLOWED, DONE));
    storeContract(ExecutionSamples.delegated(contract(),
        new TaskId("run-7.token-1"), new CardId("card-0"), "run-7"));

    CardView moved = await(moveTo(DONE));

    assertEquals(DONE, moved.card().column());
  }

  @Test
  void doesNotStartTheProcessForTheChildThatExecutesADelegatedStep() {
    purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
        BindingSamples.REVIEW, 2, BindingSamples.terms(DOING)));
    storeContract(ExecutionSamples.delegated(contract(),
        new TaskId("run-7.token-1"), new CardId("card-0"), "run-7"));

    CardView moved = await(moveTo(DOING));

    assertEquals(Optional.empty(), moved.card().run());
  }

  @Test
  void refusesTheCardThatAPersonCreatesInAGuardedColumn() {
    purchases.bindings.put(WORKSPACE,
        guarding(CardTypeMatch.any(), ManualColumnChanges.ALLOWED, DOING));

    BoardError error = refusal(createCard.execute(new CreateCard.Command(
        WORKSPACE, ID, DOING, "Novo", "", REQUEST)));

    assertEquals(BoardError.Code.CARD_GUARDED_COLUMN, error.code());
  }

  @Test
  void refusesTheCardCreatedInAGuardedDoneColumn() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));
    purchases.bindings.put(WORKSPACE,
        guarding(CardTypeMatch.any(), ManualColumnChanges.ALLOWED, DONE));

    BoardError error = refusal(createCard.execute(new CreateCard.Command(
        WORKSPACE, ID, DONE, "Novo", "", REQUEST)));

    assertEquals(BoardError.Code.CARD_GUARDED_COLUMN, error.code());
  }

  @Test
  void letsAPersonCreateTheCardInAColumnWithoutGuard() {
    purchases.bindings.put(WORKSPACE,
        guarding(CardTypeMatch.any(), ManualColumnChanges.ALLOWED, DOING));

    CardView created = await(createCard.execute(new CreateCard.Command(
        WORKSPACE, ID, DONE, "Novo", "", REQUEST)));

    assertEquals(DONE, created.card().column());
    assertEquals(Optional.empty(), created.card().run());
  }
}
