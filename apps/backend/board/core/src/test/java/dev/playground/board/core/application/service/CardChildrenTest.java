package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.playground.board.core.application.service.PurchasesBoard.DOING;
import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.TODO;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static dev.playground.board.core.application.service.PurchasesBoard.linked;
import static dev.playground.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardLabels;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardParentChanged;
import dev.playground.board.core.domain.model.CardFact.CardRef;
import dev.playground.board.core.domain.model.CardFact.ChecklistItemConverted;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Checklist;
import dev.playground.board.core.domain.model.ChecklistItem;
import dev.playground.board.core.domain.model.ChecklistItemId;
import dev.playground.board.core.domain.model.ChildCounts;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Color;
import dev.playground.board.core.domain.model.Label;
import dev.playground.board.core.domain.model.LabelId;
import dev.playground.board.core.domain.model.PersonId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** O cartão que nasce filho: criado sob um pai ou de um item do checklist. */
class CardChildrenTest {

  private static final CardId MOVE = new CardId("card-1");
  private static final CardId CHILD = new CardId("card-9");
  private static final ChecklistItemId BOXES = new ChecklistItemId("i-1");
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final PersonId ANA = new PersonId("p-ana");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final Deque<CardId> ids = new ArrayDeque<>(List.of(CHILD));
  private final CreateCard createCard = new CreateCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      ids::removeFirst, CLOCK);
  private final ConvertChecklistItem convertChecklistItem = new ConvertChecklistItem(
      purchases.grants, purchases.boards, purchases.columns, purchases.cards,
      () -> CHILD, CLOCK);

  @BeforeEach
  void storeTheParent() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, new Card(MOVE, ID, DOING, 1,
        Position.first(), "Mudança",
        "", Optional.empty(),
        CardFieldValues.none(),
        List.of(URGENT), Optional.empty(),
        new Checklist(List.of(new ChecklistItem(BOXES, "Caixas", false))),
        Optional.of(ANA), Optional.empty(), List.of(), ChildCounts.none(), 0,
        SAVED));
  }

  private void storeBoard(BoardRules rules) {
    purchases.boards.put(new Board(ID, WORKSPACE, "Compras",
        CodePrefix.standard(), rules, Optional.empty(),
        new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER))),
        1, 0, SAVED));
  }

  private Card stored(CardId id) {
    return purchases.cards.get(WORKSPACE, id);
  }

  private CardView createUnder(CardId parent) {
    return await(createCard.execute(new CreateCard.Command(WORKSPACE, ID, TODO,
        "Caixas", null, Optional.of(parent), REQUEST)));
  }

  private CardView convert(Optional<Revision> expected) {
    return await(convertChecklistItem.execute(new ConvertChecklistItem.Command(
        new CardTarget(WORKSPACE, MOVE, expected, REQUEST), BOXES)));
  }

  @Test
  void createsTheCardUnderTheParentAndCountsIt() {
    CardView view = createUnder(MOVE);

    assertEquals(Optional.of(MOVE), view.card().parent());
    assertEquals(List.of(), view.card().labels());
    assertEquals(1, stored(MOVE).children().in(TODO));
    assertEquals(SAVED.next(), stored(MOVE).revision());
    assertEquals(List.of(
        new CardCreated(occurrence("card-9"), "b-compras", "c-todo", 1,
            "Caixas"),
        new CardParentChanged(occurrence("card-9"), null,
            new CardRef("card-1", "Mudança"))),
        purchases.log.facts());
  }

  @Test
  void inheritsTheAssigneeAndTheLabelsWithTheRule() {
    storeBoard(new BoardRules(Set.of(BoardRule.CHILD_INHERITS)));

    CardView view = createUnder(MOVE);

    assertEquals(List.of(URGENT), view.card().labels());
    assertEquals(Optional.of(ANA), view.card().assignee());
  }

  @Test
  void refusesAParentThatIsMissingOrFromAnotherBoard() {
    assertFails(Code.INVALID_INPUT,
        createCard.execute(new CreateCard.Command(WORKSPACE, ID, TODO,
            "Caixas", null, Optional.of(new CardId("card-x")), REQUEST)));
  }

  @Test
  void convertsTheItemIntoAChildAtTheEndOfTheColumnOfTheParent() {
    CardView view = convert(Optional.empty());

    Card parent = stored(MOVE);
    assertEquals(CHILD, view.card().id());
    assertEquals("Caixas", view.card().title());
    assertEquals(DOING, view.card().column());
    assertEquals(Optional.of(MOVE), view.card().parent());
    assertEquals("QD-1", view.code());
    assertTrue(parent.checklist().isEmpty());
    assertEquals(1, parent.children().in(DOING));
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
    assertEquals(List.of(
        new CardCreated(occurrence("card-9"), "b-compras", "c-doing", 1,
            "Caixas"),
        new CardParentChanged(occurrence("card-9"), null,
            new CardRef("card-1", "Mudança")),
        new ChecklistItemConverted(occurrence("card-1"), "i-1", "Caixas",
            new CardRef("card-9", "Caixas"))),
        purchases.log.facts());
  }

  @Test
  void convertsWithTheInheritanceOfTheRule() {
    storeBoard(new BoardRules(Set.of(BoardRule.CHILD_INHERITS)));

    CardView view = convert(Optional.of(SAVED));

    assertEquals(List.of(URGENT), view.card().labels());
  }

  @Test
  void refusesTheLockedColumnAStaleRevisionAndAMissingItem() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);

    assertFails(Code.COLUMN_LOCKED,
        convertChecklistItem.execute(new ConvertChecklistItem.Command(
            new CardTarget(WORKSPACE, MOVE, Optional.empty(), REQUEST),
            BOXES)));
    assertFails(Code.PRECONDITION_FAILED,
        convertChecklistItem.execute(new ConvertChecklistItem.Command(
            new CardTarget(WORKSPACE, MOVE, Optional.of(new Revision(9)),
                REQUEST),
            BOXES)));
    assertFails(Code.NOT_FOUND,
        convertChecklistItem.execute(new ConvertChecklistItem.Command(
            new CardTarget(WORKSPACE, MOVE, Optional.empty(), REQUEST),
            new ChecklistItemId("i-x"))));
  }

  @Test
  void triesTheConversionAgainWhenTheParentChangesBeforeTheWrite() {
    purchases.cards.interfere(() -> {
      purchases.touchCard(MOVE);
      purchases.cards.interfere(() -> {
      });
    });

    CardView view = convert(Optional.empty());

    assertEquals(2, purchases.cards.creations());
    assertEquals(CHILD, view.card().id());
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN,
        convertChecklistItem.execute(new ConvertChecklistItem.Command(
            new CardTarget(WORKSPACE, MOVE, Optional.empty(), REQUEST),
            BOXES)));
  }
}
