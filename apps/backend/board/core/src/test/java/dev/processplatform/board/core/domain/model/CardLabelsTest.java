package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardLabelsChanged;
import dev.processplatform.board.core.domain.model.CardFact.LabelRef;

class CardLabelsTest {

  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final LabelId LATER = new LabelId("l-depois");
  private static final LabelId GONE = new LabelId("l-removida");
  private static final BoardLabels CATALOG = new BoardLabels(
      List.of(new Label(URGENT, "Urgente", Color.DANGER),
          new Label(LATER, "Depois", Color.SECONDARY)));

  static Card cardWith(List<LabelId> labels) {
    return new Card(new CardId("card-1"), new BoardId("b-1"),
        new ColumnId("c-todo"), 1, Position.first(), "Comprar café", "",
        Optional.empty(), CardFieldValues.none(), labels, Optional.empty(),
        Checklist.none(), Optional.empty(), Optional.empty(), 0,
        new Revision(1));
  }

  @Test
  void addsALabelOfTheCatalogAtTheEndWithItsName() {
    Change<Card> change = cardWith(List.of(LATER)).addLabel(URGENT, CATALOG,
        BY);

    assertEquals(List.of(LATER, URGENT), change.state().labels());
    assertEquals(List.of(new CardLabelsChanged(BY.occurrence("card-1"),
        List.of(new LabelRef("l-urgente", "Urgente")), List.of())),
        change.facts());
  }

  @Test
  void refusesALabelOutsideTheCatalogOfTheBoard() {
    Card card = cardWith(List.of());

    LabelId unknown = new LabelId("l-outro");
    BoardError error = assertThrows(BoardError.class,
        () -> card.addLabel(unknown, CATALOG, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void keepsTheCardThatAlreadyHasTheLabel() {
    Change<Card> change = cardWith(List.of(URGENT)).addLabel(URGENT, CATALOG,
        BY);

    assertTrue(change.isEmpty());
  }

  @Test
  void dropsTheLabelsTheCatalogLostWhenTheLabelsChange() {
    Change<Card> change = cardWith(List.of(GONE, LATER)).addLabel(URGENT,
        CATALOG, BY);

    assertEquals(List.of(LATER, URGENT), change.state().labels());
  }

  @Test
  void showsOnlyTheLabelsTheCatalogStillHas() {
    Card card = cardWith(List.of(GONE, URGENT));

    assertEquals(List.of(URGENT), card.labelsIn(CATALOG));
  }

  @Test
  void removesTheLabelWithItsName() {
    Change<Card> change = cardWith(List.of(URGENT, LATER)).removeLabel(URGENT,
        CATALOG, BY);

    assertEquals(List.of(LATER), change.state().labels());
    assertEquals(List.of(new CardLabelsChanged(BY.occurrence("card-1"),
        List.of(), List.of(new LabelRef("l-urgente", "Urgente")))),
        change.facts());
  }

  @Test
  void keepsTheCardWithoutTheLabelToRemove() {
    assertTrue(cardWith(List.of(LATER)).removeLabel(URGENT, CATALOG, BY)
        .isEmpty());
    assertTrue(
        cardWith(List.of(GONE)).removeLabel(GONE, CATALOG, BY).isEmpty());
  }

  @Test
  void refusesARepeatedLabel() {
    List<LabelId> repeated = List.of(URGENT, URGENT);

    assertThrows(IllegalArgumentException.class, () -> cardWith(repeated));
  }

  @Test
  void keepsTheLabelsInTheOtherChangesOfTheCard() {
    Card card = cardWith(List.of(URGENT));

    assertEquals(List.of(URGENT),
        card.retitle("Comprar chá", BY).state().labels());
    assertEquals(List.of(URGENT),
        card.shiftedTo(Position.after(Position.first()).orElseThrow())
            .labels());
  }
}
