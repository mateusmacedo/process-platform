package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.WipLimitExceeded;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WipLimit;

class MoveCardTest {

  private static final CardId A = new CardId("card-a");
  private static final CardId B = new CardId("card-b");
  private static final CardId C = new CardId("card-c");
  private static final CardId D = new CardId("card-d");
  private static final Position FIRST = Position.first();
  private static final Position SECOND = Position.after(FIRST).orElseThrow();
  private static final int MAX_BISECTIONS = 10_000;

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final MoveCard moveCard = new MoveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      purchases.tasks, CLOCK);

  private CardView move(CardId card, ColumnId target, Optional<CardId> before,
      Optional<Revision> expected) {
    return await(moveCard.execute(new MoveCard.Command(WORKSPACE, card, target,
        before, expected, REQUEST)));
  }

  private CardView move(CardId card, ColumnId target, CardId before) {
    return move(card, target, Optional.of(before), Optional.empty());
  }

  private CardView moveToEnd(CardId card, ColumnId target) {
    return move(card, target, Optional.empty(), Optional.empty());
  }

  private void assertMoveFails(Code code, CardId card, ColumnId target,
      Optional<CardId> before, Optional<Revision> expected) {
    assertFails(code, moveCard.execute(new MoveCard.Command(WORKSPACE, card,
        target, before, expected, REQUEST)));
  }

  private static Card card(CardId id, ColumnId column, long number,
      Position position) {
    return PurchasesBoard.card(id, column, number, position,
        "Cartão " + id.value());
  }

  /** Grava os cartões na coluna, com a ocupação e o fim que eles dão a ela. */
  private void fill(ColumnId id, Card... placed) {
    Column current = purchases.columns.get(WORKSPACE, id);
    Position end = null;
    for (Card card : placed) {
      purchases.cards.put(WORKSPACE, card);
      if (end == null || card.position().compareTo(end) > 0) {
        end = card.position();
      }
    }
    purchases.columns.put(WORKSPACE,
        new Column(current.id(), current.board(), current.name(),
            current.position(), current.wip(), current.hidden(),
            current.locked(), placed.length, Optional.ofNullable(end),
            current.revision()));
  }

  private void fillBoth() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    fill(TODO, card(A, TODO, 1, FIRST), card(B, TODO, 2, SECOND));
    fill(DOING, card(C, DOING, 3, FIRST));
  }

  private Column stored(ColumnId id) {
    return purchases.columns.get(WORKSPACE, id);
  }

  private Card stored(CardId id) {
    return purchases.cards.get(WORKSPACE, id);
  }

  private static Position[] crowded(Position low, Position high) {
    Position top = high;
    for (int bisection = 0; bisection < MAX_BISECTIONS; bisection++) {
      Optional<Position> middle = Position.between(low, top);
      if (middle.isEmpty()) {
        return new Position[]{low, top};
      }
      top = middle.get();
    }
    throw new AssertionError("as posições não se esgotaram");
  }

  @Test
  void movesTheCardToTheEndOfAnotherColumn() {
    fillBoth();

    CardView moved = moveToEnd(A, DOING);

    Card card = moved.card();
    assertTrue(card.isIn(DOING));
    assertEquals(SECOND, card.position());
    assertEquals(SAVED.next(), card.revision());
    assertEquals("QD-1", moved.code());
    assertEquals(card, stored(A));
    assertEquals(1, stored(TODO).occupancy());
    assertEquals(SAVED.next(), stored(TODO).revision());
    assertEquals(2, stored(DOING).occupancy());
    assertEquals(Optional.of(SECOND), stored(DOING).cardsEnd());
    assertEquals(SAVED.next(), stored(DOING).revision());
    assertEquals(List.of(new CardMoved(occurrence(A.value()), "c-todo",
        "c-doing", SECOND.value())), purchases.log.facts());
    assertEquals(List.of(REQUEST.by(Actor.of(FixedGrants.ANA))),
        purchases.log.contexts());
  }

  @Test
  void movesTheCardBeforeTheFirstOfTheTargetColumn() {
    fillBoth();

    Card card = move(A, DOING, C).card();

    assertTrue(card.isIn(DOING));
    assertTrue(card.position().compareTo(FIRST) < 0);
    assertEquals(FIRST, stored(C).position());
    assertEquals(Optional.of(FIRST), stored(DOING).cardsEnd());
  }

  @Test
  void movesTheCardBetweenTwoCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    fill(TODO, card(A, TODO, 1, FIRST));
    fill(DOING, card(C, DOING, 3, FIRST), card(D, DOING, 4, SECOND));

    Card card = move(A, DOING, D).card();

    assertTrue(card.position().compareTo(FIRST) > 0);
    assertTrue(card.position().compareTo(SECOND) < 0);
    assertEquals(0, stored(TODO).occupancy());
    assertEquals(3, stored(DOING).occupancy());
  }

  @Test
  void changesPlaceInsideTheColumnWithoutWritingIt() {
    fillBoth();

    Card card = move(B, TODO, A).card();

    assertTrue(card.position().compareTo(FIRST) < 0);
    assertEquals(SAVED, stored(TODO).revision());
    assertEquals(2, stored(TODO).occupancy());
    assertEquals(List.of(new CardMoved(occurrence(B.value()), "c-todo",
        "c-todo", card.position().value())), purchases.log.facts());
  }

  @Test
  void movesTheCardToTheEndOfItsColumnAdvancingTheEnd() {
    fillBoth();

    Card card = moveToEnd(A, TODO).card();

    assertTrue(card.position().compareTo(SECOND) > 0);
    assertEquals(Optional.of(card.position()), stored(TODO).cardsEnd());
    assertEquals(SAVED.next(), stored(TODO).revision());
    assertEquals(2, stored(TODO).occupancy());
  }

  @Test
  void leavesTheLastCardWhereItIsWhenMovedToTheEnd() {
    fillBoth();

    CardView unmoved = moveToEnd(B, TODO);

    assertEquals(stored(B), unmoved.card());
    assertEquals(SAVED, unmoved.card().revision());
    assertEquals(0, purchases.cards.moves());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void leavesTheCardWhereItIsWhenItIsAlreadyRightBeforeTheReference() {
    fillBoth();

    CardView unmoved = move(A, TODO, B);

    assertEquals(SAVED, unmoved.card().revision());
    assertEquals(0, purchases.cards.moves());
  }

  @Test
  void refusesAReferenceOutsideTheTargetColumn() {
    fillBoth();

    assertMoveFails(Code.INVALID_INPUT, A, DOING, Optional.of(B),
        Optional.empty());
  }

  @Test
  void refusesAReferenceOfAnotherBoard() {
    fillBoth();
    Card elsewhere = new Card(D, new BoardId("b-other"), DOING, 9, SECOND,
        "Outro quadro", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(),
        Optional.empty(),
        Optional.empty(), 0, SAVED);
    purchases.cards.put(WORKSPACE, elsewhere);

    assertMoveFails(Code.INVALID_INPUT, A, DOING, Optional.of(D),
        Optional.empty());
  }

  @Test
  void refusesTheCardItselfAsTheReference() {
    fillBoth();

    assertMoveFails(Code.INVALID_INPUT, A, TODO, Optional.of(A),
        Optional.empty());
  }

  @Test
  void refusesAReferenceThatDoesNotExist() {
    fillBoth();

    assertMoveFails(Code.INVALID_INPUT, A, DOING,
        Optional.of(new CardId("card-x")), Optional.empty());
  }

  @Test
  void refusesATargetColumnOutsideTheBoard() {
    fillBoth();

    assertMoveFails(Code.INVALID_INPUT, A, new ColumnId("c-other"),
        Optional.empty(), Optional.empty());
  }

  @Test
  void refusesAnOldRevisionWithoutTryingAgain() {
    fillBoth();

    assertMoveFails(Code.PRECONDITION_FAILED, A, DOING, Optional.empty(),
        Optional.of(new Revision(9)));
    assertEquals(0, purchases.cards.moves());
  }

  @Test
  void acceptsTheCurrentRevision() {
    fillBoth();

    Card card = move(A, DOING, Optional.empty(), Optional.of(SAVED)).card();

    assertTrue(card.isIn(DOING));
  }

  @Test
  void triesAgainWhenTheTargetColumnChangesBeforeTheWrite() {
    fillBoth();
    int[] disputes = {1};
    purchases.cards.interfereWithMoves(() -> {
      if (disputes[0] > 0) {
        disputes[0]--;
        purchases.touchColumn(DOING);
      }
    });

    Card card = moveToEnd(A, DOING).card();

    assertTrue(card.isIn(DOING));
    assertEquals(2, purchases.cards.moves());
    assertEquals(SAVED.next().next(), stored(DOING).revision());
  }

  @Test
  void answersConflictWhenTheDisputeGoesOn() {
    fillBoth();
    purchases.cards.interfereWithMoves(() -> purchases.touchColumn(DOING));

    assertMoveFails(Code.CONFLICT, A, DOING, Optional.empty(),
        Optional.empty());
    assertEquals(WriteAttempts.ATTEMPTS, purchases.cards.moves());
  }

  @Test
  void warnsWhenTheCardGoesOverTheSoftLimit() {
    fillBoth();
    purchases.storeColumn(DOING, Optional.of(new WipLimit(1, false)), false,
        false, 1);

    moveToEnd(A, DOING);

    assertEquals(new WipLimitExceeded(occurrence(A.value()), "c-doing", 2, 1),
        purchases.log.facts().get(1));
  }

  @Test
  void refusesTheFullStrictLimit() {
    fillBoth();
    purchases.storeColumn(DOING, Optional.of(new WipLimit(1, true)), false,
        false, 1);

    assertMoveFails(Code.COLUMN_WIP_LIMIT, A, DOING, Optional.empty(),
        Optional.empty());
    assertEquals(0, purchases.cards.moves());
  }

  @Test
  void refusesALockedColumn() {
    fillBoth();
    purchases.storeColumn(TODO, Optional.empty(), false, true, 2);

    assertMoveFails(Code.COLUMN_LOCKED, B, TODO, Optional.of(A),
        Optional.empty());
  }

  @Test
  void requiresThePermissionToUpdateBoards() {
    fill(TODO, card(A, TODO, 1, FIRST));

    assertMoveFails(Code.FORBIDDEN, A, DOING, Optional.empty(),
        Optional.empty());
  }

  @Test
  void hidesTheCardOfAnotherWorkspace() {
    fillBoth();
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND,
        moveCard.execute(new MoveCard.Command(OTHER_WORKSPACE, A, DOING,
            Optional.empty(), Optional.empty(), REQUEST)));
  }

  @Test
  void spreadsTheNeighborsWhenNoKeyFitsBetweenThem() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    Position[] pair = crowded(SECOND, Position.after(SECOND).orElseThrow());
    fill(TODO, card(A, TODO, 1, pair[0]), card(B, TODO, 2, pair[1]));
    fill(DOING, card(C, DOING, 3, FIRST));

    Card card = move(C, TODO, B).card();

    Card previous = stored(A);
    Card next = stored(B);
    assertTrue(previous.position().compareTo(card.position()) < 0);
    assertTrue(card.position().compareTo(next.position()) < 0);
    assertEquals(SAVED.next(), previous.revision());
    assertEquals(SAVED.next(), next.revision());
    assertEquals(3, stored(TODO).occupancy());
    assertTrue(stored(TODO).cardsEnd().orElseThrow()
        .compareTo(next.position()) >= 0);
  }
}
