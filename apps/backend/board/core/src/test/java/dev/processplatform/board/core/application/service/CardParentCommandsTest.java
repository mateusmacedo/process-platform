package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.linked;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardParentChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

class CardParentCommandsTest {

  private static final CardId MOVE = new CardId("card-1");
  private static final CardId BOXES = new CardId("card-2");
  private static final CardId TAPE = new CardId("card-3");
  private static final CardId RENOVATION = new CardId("card-4");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final SetCardParent setCardParent = new SetCardParent(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final ClearCardParent clearCardParent = new ClearCardParent(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    store(linked(MOVE, TODO, 1, "Mudança", Optional.empty(), List.of(),
        ChildCounts.none()));
    store(linked(BOXES, DOING, 2, "Caixas", Optional.empty(), List.of(),
        ChildCounts.none()));
    store(linked(RENOVATION, TODO, 4, "Reforma", Optional.empty(), List.of(),
        ChildCounts.none()));
  }

  private void store(Card card) {
    purchases.cards.put(WORKSPACE, card);
  }

  private Card stored(CardId id) {
    return purchases.cards.get(WORKSPACE, id);
  }

  private static CardTarget target(CardId card) {
    return new CardTarget(WORKSPACE, card, Optional.empty(), REQUEST);
  }

  private CardView nest(CardId card, CardId parent) {
    return await(setCardParent
        .execute(new SetCardParent.Command(target(card), parent)));
  }

  private CardView unnest(CardId card) {
    return await(
        clearCardParent.execute(new ClearCardParent.Command(target(card))));
  }

  @Test
  void nestsTheCardAndCountsItInTheParent() {
    CardView view = nest(BOXES, MOVE);

    assertEquals(Optional.of(MOVE), view.card().parent());
    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(1, stored(MOVE).children().in(DOING));
    assertEquals(SAVED.next(), stored(MOVE).revision());
    assertEquals(List.of(new CardParentChanged(occurrence("card-2"), null,
        new CardRef("card-1", "Mudança"))), purchases.log.facts());
  }

  @Test
  void movesTheCardFromTheCountOfThePreviousParent() {
    nest(BOXES, MOVE);

    nest(BOXES, RENOVATION);

    assertEquals(ChildCounts.none(), stored(MOVE).children());
    assertEquals(1, stored(RENOVATION).children().in(DOING));
    assertEquals(new CardParentChanged(occurrence("card-2"),
        new CardRef("card-1", "Mudança"), new CardRef("card-4", "Reforma")),
        purchases.log.facts().get(1));
  }

  @Test
  void keepsTheSameParentWithoutWriting() {
    nest(BOXES, MOVE);

    CardView view = nest(BOXES, MOVE);

    assertEquals(new Revision(2), view.card().revision());
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void refusesAParentThatDescendsFromTheCard() {
    nest(BOXES, MOVE);
    store(linked(TAPE, TODO, 3, "Fita", Optional.of(BOXES), List.of(),
        ChildCounts.none()));

    assertFails(Code.CONFLICT, setCardParent
        .execute(new SetCardParent.Command(target(MOVE), TAPE)));
    assertFails(Code.CONFLICT, setCardParent
        .execute(new SetCardParent.Command(target(MOVE), BOXES)));
  }

  @Test
  void stopsClimbingAtAParentThatIsGoneOrAlreadySeen() {
    store(linked(TAPE, TODO, 3, "Fita", Optional.of(new CardId("card-x")),
        List.of(), ChildCounts.none()));
    store(linked(new CardId("card-5"), TODO, 5, "Laço",
        Optional.of(new CardId("card-6")), List.of(), ChildCounts.none()));
    store(linked(new CardId("card-6"), TODO, 6, "Nó",
        Optional.of(new CardId("card-5")), List.of(), ChildCounts.none()));

    nest(MOVE, TAPE);
    nest(BOXES, new CardId("card-5"));

    assertEquals(Optional.of(TAPE), stored(MOVE).parent());
    assertEquals(Optional.of(new CardId("card-5")), stored(BOXES).parent());
  }

  @Test
  void refusesAParentThatIsMissingOrFromAnotherBoardAndItself() {
    store(new Card(new CardId("card-9"), new BoardId("b-outro"), TODO, 9,
        Position.first(), "Outro", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, SAVED));

    assertFails(Code.INVALID_INPUT, setCardParent.execute(
        new SetCardParent.Command(target(BOXES), new CardId("card-x"))));
    assertFails(Code.INVALID_INPUT, setCardParent.execute(
        new SetCardParent.Command(target(BOXES), new CardId("card-9"))));
    assertFails(Code.INVALID_INPUT, setCardParent
        .execute(new SetCardParent.Command(target(BOXES), BOXES)));
  }

  @Test
  void triesAgainWhenTheParentChangesBeforeTheWrite() {
    purchases.cards.interfereWithSaves(() -> {
      purchases.touchCard(MOVE);
      purchases.cards.interfereWithSaves(() -> {
      });
    });

    CardView view = nest(BOXES, MOVE);

    assertEquals(Optional.of(MOVE), view.card().parent());
    assertEquals(2, purchases.cards.saves());
    assertEquals(1, stored(MOVE).children().total());
  }

  @Test
  void unnestsTheCardAndTakesItFromTheCountOfTheParent() {
    nest(BOXES, MOVE);

    CardView view = unnest(BOXES);

    assertEquals(Optional.empty(), view.card().parent());
    assertEquals(ChildCounts.none(), stored(MOVE).children());
    assertEquals(new CardParentChanged(occurrence("card-2"),
        new CardRef("card-1", "Mudança"), null),
        purchases.log.facts().get(1));
  }

  @Test
  void unnestsACardWhoseParentIsGoneWritingOnlyTheCard() {
    store(linked(TAPE, TODO, 3, "Fita", Optional.of(new CardId("card-x")),
        List.of(), ChildCounts.none()));

    CardView view = unnest(TAPE);

    assertEquals(Optional.empty(), view.card().parent());
    assertEquals(List.of(new CardParentChanged(occurrence("card-3"),
        new CardRef("card-x", null), null)), purchases.log.facts());
  }

  @Test
  void leavesACardWithoutParentAsItIs() {
    CardView view = unnest(BOXES);

    assertEquals(SAVED, view.card().revision());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, setCardParent
        .execute(new SetCardParent.Command(target(BOXES), MOVE)));
    assertFails(Code.FORBIDDEN,
        clearCardParent.execute(new ClearCardParent.Command(target(BOXES))));
  }

  @Test
  void refusesTheSecondOfTwoNestingsThatWouldCloseACycleTogether() {
    store(linked(BOXES, DOING, 2, "Caixas", Optional.of(MOVE), List.of(),
        ChildCounts.none()));
    store(linked(TAPE, TODO, 3, "Fita", Optional.of(RENOVATION), List.of(),
        ChildCounts.none()));
    purchases.cards.interfereWithSaves(() -> {
      purchases.cards.interfereWithSaves(() -> {
      });
      nest(RENOVATION, BOXES);
    });

    assertFails(Code.CONFLICT, setCardParent
        .execute(new SetCardParent.Command(target(MOVE), TAPE)));

    assertEquals(Optional.empty(), stored(MOVE).parent());
  }
}
