package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardDue;
import dev.processplatform.board.core.domain.model.CardFact.CardDueChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardDueCleared;
import dev.processplatform.board.core.domain.model.CardFact.CardDueCompleted;
import dev.processplatform.board.core.domain.model.CardFact.CardDueReopened;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Position;

class CardDueCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final LocalDate DAY = LocalDate.parse("2026-12-10");
  private static final CardTarget TARGET = new CardTarget(WORKSPACE, COFFEE,
      Optional.empty(), REQUEST);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final SetCardDue setCardDue = new SetCardDue(purchases.grants,
      purchases.boards, purchases.cards, CLOCK);
  private final ClearCardDue clearCardDue = new ClearCardDue(purchases.grants,
      purchases.boards, purchases.cards, CLOCK);
  private final CompleteCardDue completeCardDue = new CompleteCardDue(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final ReopenCardDue reopenCardDue = new ReopenCardDue(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  @Test
  void schedulesTheDue() {
    CardView view = await(
        setCardDue.execute(new SetCardDue.Command(TARGET, DAY)));

    assertEquals(Optional.of(new CardDue(DAY, false)), view.card().due());
    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(
        List.of(new CardDueChanged(occurrence("card-7"), "2026-12-10")),
        purchases.log.facts());
  }

  @Test
  void completesReopensAndClearsTheDue() {
    await(setCardDue.execute(new SetCardDue.Command(TARGET, DAY)));

    CardView completed = await(completeCardDue.execute(TARGET));
    CardView reopened = await(reopenCardDue.execute(TARGET));
    CardView cleared = await(clearCardDue.execute(TARGET));

    assertEquals(Optional.of(new CardDue(DAY, true)), completed.card().due());
    assertEquals(Optional.of(new CardDue(DAY, false)), reopened.card().due());
    assertEquals(Optional.empty(), cleared.card().due());
    assertEquals(List.of(new CardDueCompleted(occurrence("card-7")),
        new CardDueReopened(occurrence("card-7")),
        new CardDueCleared(occurrence("card-7"))),
        purchases.log.facts().subList(1, 4));
  }

  @Test
  void refusesToCompleteACardWithoutDue() {
    assertFails(Code.CONFLICT, completeCardDue.execute(TARGET));
  }

  @Test
  void writesNothingWhenTheDueIsAlreadyAsAsked() {
    CardView reopened = await(reopenCardDue.execute(TARGET));
    CardView cleared = await(clearCardDue.execute(TARGET));

    assertEquals(SAVED, reopened.card().revision());
    assertEquals(SAVED, cleared.card().revision());
    assertEquals(0, purchases.cards.saves());
  }
}
