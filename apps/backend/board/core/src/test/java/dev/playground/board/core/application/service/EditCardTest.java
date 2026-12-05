package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.TODO;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EditCardTest {

  private static final CardId COFFEE = new CardId("card-7");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final EditCard editCard = new EditCard(purchases.grants,
      purchases.boards, purchases.cards);

  EditCardTest() {
    purchases.cards.put(WORKSPACE, PurchasesBoard
        .card(COFFEE, TODO, 7, Position.first(), "Comprar café")
        .withDescription("Do mês"));
  }

  private CardView edit(Optional<String> title, Optional<String> description) {
    return await(editCard.execute(new EditCard.Command(WORKSPACE, COFFEE,
        SAVED, title, description)));
  }

  @Test
  void changesTheTitleAndTheDescription() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardView edited = edit(Optional.of(" Comprar chá "),
        Optional.of("Da semana"));

    assertEquals("Comprar chá", edited.card().title());
    assertEquals("Da semana", edited.card().description());
    assertEquals("QD-7", edited.code());
    assertEquals(SAVED.next(), edited.card().revision());
    assertEquals(edited.card(), purchases.cards.get(WORKSPACE, COFFEE));
  }

  @Test
  void keepsWhatDoesNotCome() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardView edited = edit(Optional.of("Comprar chá"), Optional.empty());

    assertEquals("Do mês", edited.card().description());
  }

  @Test
  void dropsTheDescriptionWithBlankText() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardView edited = edit(Optional.empty(), Optional.of("  "));

    assertEquals("", edited.card().description());
  }

  @Test
  void writesNothingWithoutChanges() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardView edited = edit(Optional.of("Comprar café"), Optional.empty());

    assertEquals(SAVED, edited.card().revision());
    assertEquals(SAVED, purchases.cards.get(WORKSPACE, COFFEE).revision());
  }

  @Test
  void refusesAnOldRevision() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.PRECONDITION_FAILED,
        editCard.execute(new EditCard.Command(WORKSPACE, COFFEE,
            new Revision(2), Optional.of("Comprar chá"), Optional.empty())));
  }

  @Test
  void refusesABlankTitle() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.INVALID_INPUT, editCard.execute(new EditCard.Command(
        WORKSPACE, COFFEE, SAVED, Optional.of(" "), Optional.empty())));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, editCard.execute(new EditCard.Command(
        WORKSPACE, COFFEE, SAVED, Optional.of("Comprar chá"),
        Optional.empty())));

    Card stored = purchases.cards.get(WORKSPACE, COFFEE);
    assertEquals("Comprar café", stored.title());
  }

  @Test
  void answersNotFoundForACardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, editCard.execute(new EditCard.Command(
        OTHER_WORKSPACE, COFFEE, SAVED, Optional.of("Comprar chá"),
        Optional.empty())));
  }
}
