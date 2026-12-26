package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.TaskId;

class RunProtectionsTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(TODO));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ArchiveCard archiveCard = new ArchiveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards, CLOCK);
  private final RemoveColumn removeColumn = new RemoveColumn(purchases.grants,
      purchases.boards, purchases.columns, purchases.bindings, CLOCK);
  private final MoveCard moveCard = new MoveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      purchases.tasks, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static Card contract(ColumnId column) {
    return PurchasesBoard.card(CONTRACT, column, 1, Position.first(),
        "Contrato");
  }

  private CardView archive() {
    return await(archiveCard.execute(new ArchiveCard.Command(new CardTarget(
        WORKSPACE, CONTRACT, Optional.empty(), REQUEST))));
  }

  private void remove(ColumnId column) {
    await(removeColumn.execute(new RemoveColumn.Command(WORKSPACE, ID, column,
        SAVED, REQUEST)));
  }

  private static BoardBindingVersion citing(ColumnId trigger,
      List<MilestoneColumn> milestones, List<ColumnId> guarded) {
    return BindingSamples.version(ID, BindingSamples.REVIEW, 1,
        new BindingTerms(
            new BindingTrigger.ByColumn(trigger, CardTypeMatch.any()),
            BindingSamples.PROCESS, milestones, guarded,
            ManualColumnChanges.ALLOWED));
  }

  @Test
  void refusesToArchiveACardWithARunInProgress() {
    ExecutionSamples.store(purchases,
        ExecutionSamples.running(contract(TODO), REVIEW, "run-1"));

    assertFails(Code.CARD_HAS_ACTIVE_RUN, archiveCard.execute(
        new ArchiveCard.Command(new CardTarget(WORKSPACE, CONTRACT,
            Optional.empty(), REQUEST))));
  }

  @Test
  void archivesTheChildAndUndoesTheDelegationLink() {
    ExecutionSamples.store(purchases, ExecutionSamples.delegated(
        contract(TODO), new TaskId(
            "run-7.token-1"),
        new CardId("card-0"), "run-7"));

    CardView archived = archive();

    assertEquals(Optional.empty(), archived.card().delegation());
  }

  @Test
  void refusesToRemoveTheTriggerColumnOfABindingInUse() {
    purchases.bindings.put(WORKSPACE, citing(DOING, List.of(), List.of()));

    assertFails(Code.COLUMN_IN_USE, removeColumn.execute(
        new RemoveColumn.Command(WORKSPACE, ID, DOING, SAVED, REQUEST)));
  }

  @Test
  void refusesToRemoveTheColumnOfAMilestone() {
    purchases.bindings.put(WORKSPACE, citing(TODO,
        List.of(new MilestoneColumn("Em análise", DOING)), List.of()));

    assertFails(Code.COLUMN_IN_USE, removeColumn.execute(
        new RemoveColumn.Command(WORKSPACE, ID, DOING, SAVED, REQUEST)));
  }

  @Test
  void refusesToRemoveAGuardedColumn() {
    purchases.bindings.put(WORKSPACE,
        citing(TODO, List.of(), List.of(DOING)));

    assertFails(Code.COLUMN_IN_USE, removeColumn.execute(
        new RemoveColumn.Command(WORKSPACE, ID, DOING, SAVED, REQUEST)));
  }

  @Test
  void removesAColumnThatNoBindingCites() {
    purchases.bindings.put(WORKSPACE, citing(TODO,
        List.of(new MilestoneColumn("Aprovado", DONE)), List.of(DONE)));

    remove(DOING);

    assertNull(purchases.columns.get(WORKSPACE, DOING));
  }

  @Test
  void keepsTheRunningCardOutOfTheDoneColumnWhileTheProcessWaits() {
    purchases.storeRules(BoardRule.DONE_WAITS_PROCESS);
    purchases.bindings.put(WORKSPACE, REVIEW);
    ExecutionSamples.store(purchases,
        ExecutionSamples.running(contract(DOING), REVIEW, "run-1"));

    assertFails(Code.CARD_BLOCKED, moveCard.execute(new MoveCard.Command(
        WORKSPACE, CONTRACT, DONE, Optional.empty(), Optional.empty(),
        REQUEST)));
  }

  @Test
  void letsTheFreeCardIntoTheDoneColumnThatWaitsForProcesses() {
    purchases.storeRules(BoardRule.DONE_WAITS_PROCESS);
    ExecutionSamples.store(purchases, contract(DOING));

    CardView moved = await(moveCard.execute(new MoveCard.Command(WORKSPACE,
        CONTRACT, DONE, Optional.empty(), Optional.empty(), REQUEST)));

    assertEquals(DONE, moved.card().column());
  }
}
