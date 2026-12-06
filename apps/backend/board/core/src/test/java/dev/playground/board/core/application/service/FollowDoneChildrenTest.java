package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.playground.board.core.application.service.PurchasesBoard.DOING;
import static dev.playground.board.core.application.service.PurchasesBoard.DONE;
import static dev.playground.board.core.application.service.PurchasesBoard.NOW;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.TODO;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static dev.playground.board.core.application.service.PurchasesBoard.linked;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.Archival;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Checklist;
import dev.playground.board.core.domain.model.ChildCounts;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.Position;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A política "o pai acompanha os filhos", acionada pelo fato de um filho. */
class FollowDoneChildrenTest {

  private static final CardId PARENT = new CardId("card-p");
  private static final CardId CHILD = new CardId("card-c");
  private static final CardId SIBLING = new CardId("card-s");
  private static final CardId GRANDPARENT = new CardId("card-g");
  private static final CardId BLOCKER = new CardId("card-b");
  private static final IdempotencyKey EVENT = new IdempotencyKey("event-1");
  private static final String CORRELATION = "correlation-9";

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FollowDoneChildren follow = new FollowDoneChildren(
      purchases.boards, purchases.columns, purchases.cards, CLOCK);

  private Reaction react(CardId child) {
    return await(follow.execute(command(child)));
  }

  private static FollowDoneChildren.Command command(CardId child) {
    return new FollowDoneChildren.Command(WORKSPACE, child, EVENT,
        CORRELATION);
  }

  /** Grava o cartão no fim da coluna, que passa a contá-lo. */
  private void place(Card card) {
    purchases.cards.put(WORKSPACE, card);
    Column current = purchases.columns.get(WORKSPACE, card.column());
    purchases.columns.put(WORKSPACE, new Column(current.id(), current.board(),
        current.name(), current.position(), current.wip(), current.hidden(),
        current.locked(), current.occupancy() + 1,
        Optional.of(card.position()), current.revision()));
  }

  private static Card parent(ColumnId column, Optional<CardId> above,
      Map<ColumnId, Integer> children) {
    return linked(PARENT, column, 1, "Mudança", above, List.of(),
        new ChildCounts(children));
  }

  private static Card child(CardId id, ColumnId column) {
    return linked(id, column, 2, "Caixas", Optional.of(PARENT), List.of(),
        ChildCounts.none());
  }

  private static Card archived(Card card) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(),
        card.attachments(), Optional.of(new Archival(NOW, card.id())),
        card.revision());
  }

  /** O pai em "Fazendo" e os dois filhos em "Feito", com a regra ligada. */
  private void bothChildrenDone() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN);
    place(parent(DOING, Optional.empty(), Map.of(DONE, 2)));
    place(child(CHILD, DONE));
    place(child(SIBLING, DONE));
  }

  @Test
  void movesTheParentToTheEndOfTheDoneColumnWithTheLastChild() {
    bothChildrenDone();

    Reaction reaction = react(CHILD);

    assertEquals(Reaction.Kind.MOVED, reaction.kind());
    Card moved = purchases.cards.get(WORKSPACE, PARENT);
    assertEquals(DONE, moved.column());
    assertEquals(moved, reaction.moved().orElseThrow().card());
    assertTrue(moved.position()
        .compareTo(purchases.cards.get(WORKSPACE, SIBLING).position()) > 0);
  }

  @Test
  void movesAsTheSystemWithTheCauseAndTheCorrelationOfTheFact() {
    bothChildrenDone();

    react(CHILD);

    CommandContext context = purchases.log.contexts().get(0);
    assertTrue(context.actor().isSystem());
    assertEquals(EVENT, context.idempotencyKey());
    assertEquals(CORRELATION, context.correlationId());
    assertEquals("parent-follows-children#card-p", context.requestHash());
    CardMoved fact = (CardMoved) purchases.log.facts().get(0);
    assertEquals("system", fact.occurrence().actor());
    assertEquals(PARENT.value(), fact.occurrence().aggregateId());
    assertEquals(DONE.value(), fact.toColumnId());
  }

  @Test
  void leavesTheParentWhileAChildIsOutsideTheDoneColumn() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN);
    place(parent(DOING, Optional.empty(), Map.of(DONE, 1, TODO, 1)));
    place(child(CHILD, DONE));
    place(child(SIBLING, TODO));

    Reaction reaction = react(CHILD);

    assertEquals(Reaction.Kind.NONE, reaction.kind());
    assertEquals(DOING, purchases.cards.get(WORKSPACE, PARENT).column());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void followsTheLastPendingChildThatWasArchived() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN);
    place(parent(DOING, Optional.empty(), Map.of(DONE, 1)));
    place(child(SIBLING, DONE));
    purchases.cards.put(WORKSPACE, archived(child(CHILD, TODO)));

    Reaction reaction = react(CHILD);

    assertEquals(Reaction.Kind.MOVED, reaction.kind());
    assertEquals(DONE, purchases.cards.get(WORKSPACE, PARENT).column());
  }

  @Test
  void climbsTheHierarchyOneFactAtATime() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN);
    place(linked(GRANDPARENT, TODO, 3, "Casa", Optional.empty(), List.of(),
        new ChildCounts(Map.of(DOING, 1))));
    place(parent(DOING, Optional.of(GRANDPARENT), Map.of(DONE, 1)));
    place(child(CHILD, DONE));

    react(CHILD);
    Reaction reaction = react(PARENT);

    assertEquals(Reaction.Kind.MOVED, reaction.kind());
    assertEquals(DONE, purchases.cards.get(WORKSPACE, GRANDPARENT).column());
  }

  @Test
  void doesNothingWhenTheFactIsRepeatedAfterTheParentMoved() {
    bothChildrenDone();
    react(CHILD);

    Reaction repeated = react(CHILD);

    assertEquals(Reaction.Kind.NONE, repeated.kind());
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void doesNothingWhenTheRuleIsOff() {
    purchases.storeRules(BoardRule.PARENT_WAITS_CHILDREN);
    place(parent(DOING, Optional.empty(), Map.of(DONE, 1)));
    place(child(CHILD, DONE));

    assertEquals(Reaction.Kind.NONE, react(CHILD).kind());
    assertEquals(DOING, purchases.cards.get(WORKSPACE, PARENT).column());
  }

  @Test
  void doesNothingForTheChildThatIsGoneOrHasNoParent() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN);
    place(linked(CHILD, DONE, 2, "Solto", Optional.empty(), List.of(),
        ChildCounts.none()));

    assertEquals(Reaction.Kind.NONE, react(CHILD).kind());
    assertEquals(Reaction.Kind.NONE, react(new CardId("card-x")).kind());
  }

  @Test
  void doesNothingWhenTheParentOrItsBoardIsGone() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN);
    place(child(CHILD, DONE));

    assertEquals(Reaction.Kind.NONE, react(CHILD).kind());

    purchases.cards.put(WORKSPACE, new Card(PARENT, new BoardId("b-gone"),
        DOING, 1, Position.first(), "Mudança", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), List.of(),
        new ChildCounts(Map.of(DONE, 1)), 0, SAVED));

    assertEquals(Reaction.Kind.NONE, react(CHILD).kind());
  }

  @Test
  void endsRefusedWhenABlockerHoldsTheParent() {
    purchases.storeRules(BoardRule.PARENT_FOLLOWS_CHILDREN,
        BoardRule.DONE_WAITS_BLOCKERS);
    place(linked(BLOCKER, TODO, 4, "Fita", Optional.empty(), List.of(),
        ChildCounts.none()));
    place(linked(PARENT, DOING, 1, "Mudança", Optional.empty(),
        List.of(BLOCKER), new ChildCounts(Map.of(DONE, 1))));
    place(child(CHILD, DONE));

    Reaction reaction = react(CHILD);

    assertEquals(Reaction.Kind.REFUSED, reaction.kind());
    assertEquals(Code.CARD_BLOCKED, reaction.refusal().orElseThrow().code());
    assertEquals(DOING, purchases.cards.get(WORKSPACE, PARENT).column());
  }

  @Test
  void endsRefusedWhenTheDoneColumnIsLocked() {
    bothChildrenDone();
    Column done = purchases.columns.get(WORKSPACE, DONE);
    purchases.storeColumn(DONE, done.wip(), false, true, done.occupancy());

    Reaction reaction = react(CHILD);

    assertEquals(Code.COLUMN_LOCKED, reaction.refusal().orElseThrow().code());
  }

  @Test
  void answersConflictWhenEveryAttemptIsDisputed() {
    bothChildrenDone();
    purchases.cards.interfereWithMoves(() -> purchases.touchColumn(DOING));

    assertFails(Code.CONFLICT, follow.execute(command(CHILD)));
    assertEquals(DOING, purchases.cards.get(WORKSPACE, PARENT).column());
  }

  @Test
  void requiresEveryPartOfTheCommand() {
    assertThrows(NullPointerException.class, () -> follow.execute(null));
    assertThrows(NullPointerException.class,
        () -> new FollowDoneChildren.Command(null, CHILD, EVENT, CORRELATION));
    assertThrows(NullPointerException.class,
        () -> new FollowDoneChildren.Command(WORKSPACE, null, EVENT,
            CORRELATION));
    assertThrows(NullPointerException.class,
        () -> new FollowDoneChildren.Command(WORKSPACE, CHILD, null,
            CORRELATION));
    assertThrows(NullPointerException.class,
        () -> new FollowDoneChildren.Command(WORKSPACE, CHILD, EVENT, null));
    assertThrows(NullPointerException.class,
        () -> new Reaction(null, Optional.empty(), Optional.empty()));
    assertThrows(NullPointerException.class,
        () -> new Reaction(Reaction.Kind.NONE, null, Optional.empty()));
    assertThrows(NullPointerException.class,
        () -> new Reaction(Reaction.Kind.NONE, Optional.empty(), null));
  }
}
