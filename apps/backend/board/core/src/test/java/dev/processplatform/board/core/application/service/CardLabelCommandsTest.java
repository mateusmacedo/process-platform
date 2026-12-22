package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFact.CardLabelsChanged;
import dev.processplatform.board.core.domain.model.CardFact.LabelRef;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

class CardLabelCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final LabelId URGENT = new LabelId("l-urgente");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddCardLabel addCardLabel = new AddCardLabel(purchases.grants,
      purchases.boards, purchases.cards, CLOCK);
  private final RemoveCardLabel removeCardLabel = new RemoveCardLabel(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCardAndTheCatalog() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    Board stored = purchases.boards.get(WORKSPACE, ID);
    purchases.boards.put(new Board(stored.id(), stored.workspace(),
        stored.name(), stored.codePrefix(), stored.rules(),
        stored.doneColumn(),
        new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER))),
        stored.nextNumber(), stored.cardCount(), stored.revision()));
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private static CardTarget target(Optional<Revision> expected) {
    return new CardTarget(WORKSPACE, COFFEE, expected, REQUEST);
  }

  @Test
  void putsTheLabelOnTheCardWithTheVisibleLabels() {
    CardView view = await(addCardLabel.execute(
        new AddCardLabel.Command(target(Optional.of(SAVED)), URGENT)));

    assertEquals(List.of(URGENT), view.labels());
    assertEquals("QD-7", view.code());
    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(List.of(new CardLabelsChanged(occurrence("card-7"),
        List.of(new LabelRef("l-urgente", "Urgente")), List.of())),
        purchases.log.facts());
  }

  @Test
  void refusesALabelOutsideTheCatalogOfTheBoard() {
    assertFails(Code.INVALID_INPUT,
        addCardLabel.execute(new AddCardLabel.Command(
            target(Optional.empty()), new LabelId("l-x"))));
  }

  @Test
  void writesNothingWhenTheCardAlreadyHasTheLabel() {
    await(addCardLabel.execute(
        new AddCardLabel.Command(target(Optional.empty()), URGENT)));

    CardView view = await(addCardLabel.execute(
        new AddCardLabel.Command(target(Optional.empty()), URGENT)));

    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(1, purchases.cards.saves());
  }

  @Test
  void retriesWhenTheCardChangesAndAnswersConflictAfterTheLastAttempt() {
    purchases.cards.interfereWithSaves(() -> purchases.touchCard(COFFEE));

    assertFails(Code.CONFLICT, addCardLabel.execute(
        new AddCardLabel.Command(target(Optional.empty()), URGENT)));
    assertEquals(WriteAttempts.ATTEMPTS, purchases.cards.saves());
  }

  @Test
  void refusesAnOldRevisionWhenTheCommandSendsOne() {
    assertFails(Code.PRECONDITION_FAILED,
        addCardLabel.execute(new AddCardLabel.Command(
            target(Optional.of(new Revision(9))), URGENT)));
  }

  @Test
  void refusesWithoutTheUpdatePermissionAndAnswersNotFoundForAnUnknownCard() {
    assertFails(Code.NOT_FOUND,
        addCardLabel.execute(new AddCardLabel.Command(new CardTarget(WORKSPACE,
            new CardId("card-x"), Optional.empty(), REQUEST), URGENT)));

    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, addCardLabel.execute(
        new AddCardLabel.Command(target(Optional.empty()), URGENT)));
  }

  @Test
  void takesTheLabelOffTheCard() {
    await(addCardLabel.execute(
        new AddCardLabel.Command(target(Optional.empty()), URGENT)));

    CardView view = await(removeCardLabel.execute(
        new RemoveCardLabel.Command(target(Optional.empty()), URGENT)));

    assertEquals(List.of(), view.labels());
    assertEquals(new CardLabelsChanged(occurrence("card-7"), List.of(),
        List.of(new LabelRef("l-urgente", "Urgente"))),
        purchases.log.facts().get(1));
  }
}
