package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.CardFact.BlockerAdded;
import dev.playground.board.core.domain.model.CardFact.BlockerRemoved;
import dev.playground.board.core.domain.model.CardFact.CardParentChanged;
import dev.playground.board.core.domain.model.CardFact.CardRef;
import dev.playground.board.core.domain.model.CardFact.ChecklistItemConverted;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** O pai, os filhos, os bloqueadores e a herança do cartão. */
class CardHierarchyTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final LabelId URGENT = new LabelId("l-urgente");

  private static Occurrence at(String cardId) {
    return new Occurrence("w-1", cardId, "p-ana", "2026-12-05T12:00:00Z");
  }

  private static Card card(String id, String title, BoardId board,
      Optional<CardId> parent, List<CardId> blockers) {
    return new Card(new CardId(id), board, TODO, 1, Position.first(), title,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), parent, blockers,
        ChildCounts.none(), 0, new Revision(1));
  }

  private static Card card(String id, String title) {
    return card(id, title, BOARD, Optional.empty(), List.of());
  }

  @Test
  void nestsTheCardUnderAParentOfTheSameBoard() {
    Card move = card("card-1", "Mudança");

    Change<Card> nested = CardNesting.nestUnder(card("card-2", "Caixas"), move,
        Optional.empty(), BY);

    assertEquals(Optional.of(move.id()), nested.state().parent());
    assertEquals(List.of(new CardParentChanged(at("card-2"), null,
        new CardRef("card-1", "Mudança"))), nested.facts());
  }

  @Test
  void changesTheParentWithTheCurrentOneInTheFact() {
    Card previous = card("card-1", "Mudança");
    Card next = card("card-3", "Reforma");
    Card child = card("card-2", "Caixas", BOARD, Optional.of(previous.id()),
        List.of());

    Change<Card> nested = CardNesting.nestUnder(child, next,
        Optional.of(previous), BY);

    assertEquals(Optional.of(next.id()), nested.state().parent());
    assertEquals(List.of(new CardParentChanged(at("card-2"),
        new CardRef("card-1", "Mudança"), new CardRef("card-3", "Reforma"))),
        nested.facts());
  }

  @Test
  void keepsTheSameParentWithoutAFact() {
    Card move = card("card-1", "Mudança");
    Card child = card("card-2", "Caixas", BOARD, Optional.of(move.id()),
        List.of());

    assertTrue(
        CardNesting.nestUnder(child, move, Optional.of(move), BY).isEmpty());
  }

  @Test
  void refusesItselfAndAParentOfAnotherBoardAsParent() {
    Card child = card("card-2", "Caixas");
    Card elsewhere = card("card-9", "Outro", new BoardId("b-2"),
        Optional.empty(), List.of());

    BoardError self = assertThrows(BoardError.class,
        () -> CardNesting.nestUnder(child, child, Optional.empty(), BY));
    BoardError other = assertThrows(BoardError.class,
        () -> CardNesting.nestUnder(child, elsewhere, Optional.empty(), BY));

    assertEquals(Code.INVALID_INPUT, self.code());
    assertEquals(Code.INVALID_INPUT, other.code());
  }

  @Test
  void unnestsTheCardWithTheParentInTheFact() {
    Card move = card("card-1", "Mudança");
    Card child = card("card-2", "Caixas", BOARD, Optional.of(move.id()),
        List.of());

    Change<Card> known = CardNesting.unnest(child, Optional.of(move), BY);
    Change<Card> gone = CardNesting.unnest(child, Optional.empty(), BY);

    assertEquals(Optional.empty(), known.state().parent());
    assertEquals(List.of(new CardParentChanged(at("card-2"),
        new CardRef("card-1", "Mudança"), null)), known.facts());
    assertEquals(List.of(new CardParentChanged(at("card-2"),
        new CardRef("card-1", null), null)), gone.facts());
    assertTrue(CardNesting.unnest(card("card-3", "Solto"), Optional.empty(), BY)
        .isEmpty());
  }

  @Test
  void explainsTheCyclesItRefuses() {
    Card move = card("card-1", "Mudança");
    Card boxes = card("card-2", "Caixas");

    BoardError parent = CardNesting.refuseParentCycle(move, boxes);
    BoardError blocker = CardBlocking.refuseBlockerCycle(move, boxes);

    assertEquals(Code.CONFLICT, parent.code());
    assertEquals("O cartão Caixas descende de Mudança: o pai fecharia um"
        + " ciclo.", parent.getMessage());
    assertEquals(Code.CONFLICT, blocker.code());
    assertEquals("O cartão Caixas já depende de Mudança: a dependência"
        + " fecharia um ciclo.", blocker.getMessage());
  }

  @Test
  void countsTheChildrenWithoutAFact() {
    Card move = card("card-1", "Mudança").childEntered(TODO).childEntered(TODO)
        .childMoved(TODO, DONE).childLeft(TODO);

    assertEquals(1, move.children().total());
    assertEquals(1, move.children().in(DONE));
    assertEquals(new Revision(1), move.revision());
  }

  @Test
  void addsAndRemovesTheBlockersOfTheCard() {
    Card boxes = card("card-2", "Caixas");
    Card truck = card("card-3", "Caminhão");

    Change<Card> added = CardBlocking.addBlocker(card("card-1", "Mudança"),
        boxes, BY);
    Change<Card> removed = CardBlocking.removeBlocker(added.state(), boxes.id(),
        Optional.of(boxes), BY);

    assertEquals(List.of(boxes.id()), added.state().blockers());
    assertEquals(List.of(new BlockerAdded(at("card-1"),
        new CardRef("card-2", "Caixas"))), added.facts());
    assertTrue(CardBlocking.addBlocker(added.state(), boxes, BY).isEmpty());
    assertEquals(List.of(), removed.state().blockers());
    assertEquals(List.of(new BlockerRemoved(at("card-1"),
        new CardRef("card-2", "Caixas"))), removed.facts());
    assertTrue(CardBlocking
        .removeBlocker(added.state(), truck.id(), Optional.of(truck), BY)
        .isEmpty());
  }

  @Test
  void removesABlockerWhoseCardIsGoneByItsId() {
    CardId gone = new CardId("card-9");
    Card blocked = card("card-1", "Mudança", BOARD, Optional.empty(),
        List.of(gone));

    Change<Card> removed = CardBlocking.removeBlocker(blocked, gone,
        Optional.empty(), BY);

    assertEquals(List.of(new BlockerRemoved(at("card-1"),
        new CardRef("card-9", null))), removed.facts());
  }

  @Test
  void refusesItselfABlockerOfAnotherBoardAndTooManyBlockers() {
    Card move = card("card-1", "Mudança");
    Card elsewhere = card("card-9", "Outro", new BoardId("b-2"),
        Optional.empty(), List.of());
    List<CardId> full = new ArrayList<>();
    for (int index = 0; index < CardBlocking.BLOCKERS_MAX; index++) {
      full.add(new CardId("blocker-" + index));
    }
    Card crowded = card("card-1", "Mudança", BOARD, Optional.empty(), full);

    assertEquals(Code.INVALID_INPUT, assertThrows(BoardError.class,
        () -> CardBlocking.addBlocker(move, move, BY)).code());
    assertEquals(Code.INVALID_INPUT, assertThrows(BoardError.class,
        () -> CardBlocking.addBlocker(move, elsewhere, BY)).code());
    assertEquals(Code.CONFLICT, assertThrows(BoardError.class,
        () -> CardBlocking.addBlocker(crowded, card("card-2", "Caixas"), BY))
        .code());
  }

  @Test
  void refusesRepeatedBlockersAndItselfAsBlocker() {
    CardId boxes = new CardId("card-2");
    Optional<CardId> noParent = Optional.empty();
    List<CardId> repeated = List.of(boxes, boxes);
    List<CardId> itself = List.of(new CardId("card-1"));

    assertThrows(IllegalArgumentException.class,
        () -> card("card-1", "Mudança", BOARD, noParent, repeated));
    assertThrows(IllegalArgumentException.class,
        () -> card("card-1", "Mudança", BOARD, noParent, itself));
  }

  @Test
  void inheritsTheAssigneeAndTheLabelsTheCatalogStillHas() {
    PersonId ana = new PersonId("p-ana");
    Card parent = new Card(new CardId("card-1"), BOARD, TODO, 1,
        Position.first(), "Mudança", "", Optional.empty(),
        CardFieldValues.none(), List.of(URGENT, new LabelId("l-sumiu")),
        Optional.empty(), Checklist.none(), Optional.of(ana), Optional.empty(),
        0, new Revision(1));
    BoardLabels catalog = new BoardLabels(
        List.of(new Label(URGENT, "Urgente", Color.DANGER)));
    Card child = card("card-2", "Caixas");

    Card inherited = child.inheritFrom(parent, catalog);
    Card bare = child.inheritFrom(card("card-3", "Sem nada"), catalog);

    assertEquals(List.of(URGENT), inherited.labels());
    assertEquals(Optional.of(ana), inherited.assignee());
    assertEquals(List.of(), bare.labels());
    assertEquals(Optional.empty(), bare.assignee());
  }

  @Test
  void inheritsOnlyWithTheRuleOfTheBoard() {
    Card parent = card("card-1", "Mudança").addLabel(URGENT,
        new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER))),
        BY).state();
    Card child = card("card-2", "Caixas");
    BoardLabels catalog = new BoardLabels(
        List.of(new Label(URGENT, "Urgente", Color.DANGER)));
    Board plain = board(BoardRules.none(), catalog);
    Board inheriting = board(
        new BoardRules(Set.of(BoardRule.CHILD_INHERITS)), catalog);

    assertSame(child, plain.inherited(child, parent));
    assertEquals(List.of(URGENT),
        inheriting.inherited(child, parent).labels());
  }

  @Test
  void convertsAChecklistItemIntoTheFactOfTheChild() {
    ChecklistItemId item = new ChecklistItemId("i-1");
    Card move = CardChecklist
        .addChecklistItem(card("card-1", "Mudança"), item, " Caixas ", BY)
        .state();

    Change<Card> converted = CardChecklist.convertChecklistItem(move, item,
        new CardId("card-2"), BY);

    assertTrue(converted.state().checklist().isEmpty());
    assertEquals(List.of(new ChecklistItemConverted(at("card-1"), "i-1",
        "Caixas", new CardRef("card-2", "Caixas"))), converted.facts());
    assertEquals(Code.NOT_FOUND, assertThrows(BoardError.class,
        () -> CardChecklist.convertChecklistItem(move,
            new ChecklistItemId("i-x"),
            new CardId("card-2"), BY))
        .code());
  }

  private static Board board(BoardRules rules, BoardLabels labels) {
    return new Board(BOARD, new WorkspaceId("w-1"), "Compras",
        CodePrefix.standard(), rules, Optional.empty(), labels, 1, 0,
        new Revision(1));
  }
}
