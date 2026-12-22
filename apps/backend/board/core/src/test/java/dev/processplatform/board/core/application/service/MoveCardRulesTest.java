package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.linked;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;

/** As barreiras da coluna de conclusão e a contagem dos filhos no movimento. */
class MoveCardRulesTest {

  private static final CardId MOVE = new CardId("card-1");
  private static final CardId BOXES = new CardId("card-2");
  private static final CardId TAPE = new CardId("card-3");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final MoveCard moveCard = new MoveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      purchases.tasks, CLOCK);

  @BeforeEach
  void allowTheUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  /** Grava o cartão na primeira posição da coluna, que passa a contá-lo. */
  private void place(Card card) {
    purchases.cards.put(WORKSPACE, card);
    Column current = purchases.columns.get(WORKSPACE, card.column());
    purchases.columns.put(WORKSPACE, new Column(current.id(), current.board(),
        current.name(), current.position(), current.wip(), current.hidden(),
        current.locked(), current.occupancy() + 1,
        Optional.of(Position.first()), current.revision()));
  }

  private static Card parentWith(ChildCounts children) {
    return linked(MOVE, DOING, 1, "Mudança", Optional.empty(), List.of(),
        children);
  }

  private static Card child(CardId id, ColumnId column, String title,
      Optional<CardId> parent) {
    return linked(id, column, 2, title, parent, List.of(), ChildCounts.none());
  }

  private CardView moveToEnd(CardId card, ColumnId target) {
    return await(moveCard.execute(new MoveCard.Command(WORKSPACE, card,
        target, Optional.empty(), Optional.empty(), REQUEST)));
  }

  private void assertBlocked(CardId card) {
    assertFails(Code.CARD_BLOCKED, moveCard.execute(new MoveCard.Command(
        WORKSPACE, card, DONE, Optional.empty(), Optional.empty(), REQUEST)));
  }

  private Card stored(CardId id) {
    return purchases.cards.get(WORKSPACE, id);
  }

  @Test
  void holdsTheParentWithChildrenOutsideTheDoneColumn() {
    purchases.storeRules(BoardRule.PARENT_WAITS_CHILDREN);
    place(parentWith(ChildCounts.none().entered(TODO)));

    assertBlocked(MOVE);
    assertEquals(0, purchases.cards.moves());
  }

  @Test
  void letsTheParentInWithEveryChildDone() {
    purchases.storeRules(BoardRule.PARENT_WAITS_CHILDREN);
    place(parentWith(ChildCounts.none().entered(DONE)));

    CardView view = moveToEnd(MOVE, DONE);

    assertTrue(view.card().isIn(DONE));
    assertEquals(1, view.doneChildren());
  }

  @Test
  void letsTheParentInWithoutTheRule() {
    purchases.storeRules();
    place(parentWith(ChildCounts.none().entered(TODO)));

    assertTrue(moveToEnd(MOVE, DONE).card().isIn(DONE));
  }

  @Test
  void holdsTheCardWithABlockerOutsideTheDoneColumn() {
    purchases.storeRules(BoardRule.DONE_WAITS_BLOCKERS);
    place(child(BOXES, TODO, "Caixas", Optional.empty()));
    place(linked(MOVE, DOING, 1, "Mudança", Optional.empty(),
        List.of(BOXES, new CardId("card-x")), ChildCounts.none()));

    assertBlocked(MOVE);
  }

  @Test
  void letsTheCardInWithItsBlockersDoneAndChecksThemAgain() {
    purchases.storeRules(BoardRule.DONE_WAITS_BLOCKERS);
    place(child(BOXES, DONE, "Caixas", Optional.empty()));
    place(linked(MOVE, DOING, 1, "Mudança", Optional.empty(), List.of(BOXES),
        ChildCounts.none()));
    purchases.cards.interfereWithMoves(() -> {
      purchases.touchCard(BOXES);
      purchases.cards.interfereWithMoves(() -> {
      });
    });

    CardView view = moveToEnd(MOVE, DONE);

    assertTrue(view.card().isIn(DONE));
    assertEquals(2, purchases.cards.moves());
  }

  @Test
  void holdsTheCardWhenABlockerLeavesTheDoneColumnBeforeTheWrite() {
    purchases.storeRules(BoardRule.DONE_WAITS_BLOCKERS);
    place(child(BOXES, DONE, "Caixas", Optional.empty()));
    place(linked(MOVE, DOING, 1, "Mudança", Optional.empty(), List.of(BOXES),
        ChildCounts.none()));
    purchases.cards.interfereWithMoves(() -> {
      purchases.cards.put(WORKSPACE, child(BOXES, TODO, "Caixas",
          Optional.empty()));
      purchases.touchCard(BOXES);
      purchases.cards.interfereWithMoves(() -> {
      });
    });

    assertBlocked(MOVE);
    assertEquals(1, purchases.cards.moves());
  }

  @Test
  void movesTheChildInTheCountOfItsParent() {
    place(parentWith(ChildCounts.none().entered(TODO)));
    place(child(BOXES, TODO, "Caixas", Optional.of(MOVE)));

    moveToEnd(BOXES, DOING);

    assertEquals(ChildCounts.none().entered(DOING), stored(MOVE).children());
    assertEquals(SAVED.next(), stored(MOVE).revision());
  }

  @Test
  void leavesTheParentAsItIsWhenTheChildStaysInTheColumn() {
    place(parentWith(ChildCounts.none().entered(TODO).entered(TODO)));
    place(child(BOXES, TODO, "Caixas", Optional.of(MOVE)));
    Card tape = child(TAPE, TODO, "Fita", Optional.of(MOVE));
    purchases.cards.put(WORKSPACE, tape.shiftedTo(
        Position.after(Position.first()).orElseThrow()));

    moveToEnd(BOXES, TODO);

    assertEquals(SAVED, stored(MOVE).revision());
    assertTrue(stored(BOXES).position().compareTo(Position.first()) > 0);
  }

  @Test
  void movesAChildWhoseParentIsGone() {
    place(child(BOXES, TODO, "Caixas", Optional.of(new CardId("card-x"))));

    assertTrue(moveToEnd(BOXES, DOING).card().isIn(DOING));
  }

  @Test
  void triesAgainWhenTheParentChangesBeforeTheWrite() {
    place(parentWith(ChildCounts.none().entered(TODO)));
    place(child(BOXES, TODO, "Caixas", Optional.of(MOVE)));
    purchases.cards.interfereWithMoves(() -> {
      purchases.touchCard(MOVE);
      purchases.cards.interfereWithMoves(() -> {
      });
    });

    moveToEnd(BOXES, DOING);

    assertEquals(2, purchases.cards.moves());
    assertEquals(1, stored(MOVE).children().in(DOING));
  }
}
