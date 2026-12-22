package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.boardTarget;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRuleDisabled;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRuleEnabled;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.Revision;
import io.smallrye.mutiny.Uni;

class BoardRuleCommandsTest {

  private static final BoardRule RULE = BoardRule.DONE_WAITS_BLOCKERS;

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final EnableBoardRule enableRule = new EnableBoardRule(
      purchases.grants, purchases.boards, CLOCK);
  private final DisableBoardRule disableRule = new DisableBoardRule(
      purchases.grants, purchases.boards, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static EnableBoardRule.Command enable(Optional<Revision> expected) {
    return new EnableBoardRule.Command(boardTarget(expected), RULE);
  }

  @Test
  void enablesAndDisablesARuleWithTheFacts() {
    await(enableRule.execute(enable(Optional.of(SAVED))));
    Board disabled = await(disableRule.execute(new DisableBoardRule.Command(
        boardTarget(Optional.empty()), RULE)));

    assertFalse(disabled.rules().isOn(RULE));
    assertEquals(SAVED.next().next(), disabled.revision());
    assertEquals(List.of(
        new BoardRuleEnabled(occurrence("b-compras"), "DONE_WAITS_BLOCKERS"),
        new BoardRuleDisabled(occurrence("b-compras"), "DONE_WAITS_BLOCKERS")),
        purchases.log.facts());
  }

  @Test
  void enablingAnEnabledRuleSavesNothing() {
    Board enabled = await(enableRule.execute(enable(Optional.empty())));

    Board same = await(enableRule.execute(enable(Optional.empty())));

    assertTrue(same.rules().isOn(RULE));
    assertEquals(enabled.revision(), same.revision());
    assertEquals(1, purchases.boards.saves());
  }

  @Test
  void triesAgainWhenAnotherRequestSavesTheBoardFirst() {
    purchases.boards.interfere(() -> {
      purchases.touchBoard();
      purchases.boards.interfere(() -> {
      });
    });

    Board enabled = await(enableRule.execute(enable(Optional.empty())));

    assertTrue(enabled.rules().isOn(RULE));
    assertEquals(2, purchases.boards.saves());
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void answersConflictAfterTheLastAttempt() {
    purchases.boards.interfere(purchases::touchBoard);

    assertFails(Code.CONFLICT, enableRule.execute(enable(Optional.empty())));
    assertEquals(WriteAttempts.ATTEMPTS, purchases.boards.saves());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void passesOnAStorageFailureWithoutTryingAgain() {
    purchases.boards.interfere(() -> {
      throw new IllegalStateException("tabela fora do ar");
    });
    Uni<Board> enabling = enableRule.execute(enable(Optional.empty()));

    assertThrows(IllegalStateException.class, () -> await(enabling));
    assertEquals(1, purchases.boards.saves());
  }

  @Test
  void refusesARevisionThatIsNotTheStoredOneWithoutTryingAgain() {
    assertFails(Code.PRECONDITION_FAILED,
        enableRule.execute(enable(Optional.of(new Revision(9)))));
    assertEquals(0, purchases.boards.saves());
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, enableRule.execute(enable(Optional.empty())));
    assertFalse(purchases.boards.get(WORKSPACE, ID).rules().isOn(RULE));
  }
}
