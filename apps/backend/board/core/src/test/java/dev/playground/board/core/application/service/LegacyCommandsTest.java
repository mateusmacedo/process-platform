package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.TODO;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static dev.playground.board.core.application.service.PurchasesBoard.boardTarget;
import static dev.playground.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardArchiving;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyStored;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyStored;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.core.domain.model.LegacyValue;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LegacyCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final CardTarget TARGET = new CardTarget(WORKSPACE, COFFEE,
      Optional.empty(), REQUEST);
  private static final LegacyValue RUN = new LegacyValue(LegacyField.PROCESS,
      "{\"definitionId\":\"d-1\",\"status\":\"running\"}");
  private static final LegacyValue BINDINGS = new LegacyValue(
      LegacyField.BINDINGS, "{\"startBindings\":[{\"id\":\"s-1\"}]}");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final StoreCardLegacy storeCardLegacy = new StoreCardLegacy(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final ClearCardLegacy clearCardLegacy = new ClearCardLegacy(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final StoreBoardLegacy storeBoardLegacy = new StoreBoardLegacy(
      purchases.grants, purchases.boards, CLOCK);
  private final ClearBoardLegacy clearBoardLegacy = new ClearBoardLegacy(
      purchases.grants, purchases.boards, CLOCK);

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private CardView store(LegacyValue value) {
    return await(storeCardLegacy
        .execute(new StoreCardLegacy.Command(TARGET, value)));
  }

  @Test
  void storesTheValueOnTheCardWithANewRevision() {
    CardView view = store(RUN);

    assertEquals(Optional.of(RUN.json()),
        view.card().legacy().value(LegacyField.PROCESS));
    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(List.of(new CardLegacyStored(occurrence("card-7"),
        "legacyProcess")), purchases.log.facts());
  }

  @Test
  void writesNothingWhenTheValueIsAlreadyStored() {
    store(RUN);

    CardView again = store(RUN);

    assertEquals(SAVED.next(), again.card().revision());
    assertEquals(1, purchases.cards.saves());
  }

  @Test
  void clearsTheFieldOfTheCard() {
    store(RUN);

    CardView view = await(clearCardLegacy.execute(
        new ClearCardLegacy.Command(TARGET, LegacyField.PROCESS)));

    assertEquals(Optional.empty(),
        view.card().legacy().value(LegacyField.PROCESS));
    assertEquals(new CardLegacyCleared(occurrence("card-7"), "legacyProcess"),
        purchases.log.facts().get(1));
  }

  @Test
  void refusesTheArchivedCardLikeAnyCommand() {
    Card read = purchases.cards.get(WORKSPACE, COFFEE);
    Authorship by = new Authorship(WORKSPACE,
        Actor.of(FixedGrants.ANA), PurchasesBoard.NOW);
    purchases.cards.put(WORKSPACE,
        CardArchiving.archiveWith(read, read, by).state());

    assertFails(Code.CONFLICT, storeCardLegacy
        .execute(new StoreCardLegacy.Command(TARGET, RUN)));
    assertEquals(0, purchases.cards.saves());
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, storeCardLegacy
        .execute(new StoreCardLegacy.Command(TARGET, RUN)));
    assertFails(Code.FORBIDDEN, storeBoardLegacy.execute(
        new StoreBoardLegacy.Command(boardTarget(Optional.empty()),
            BINDINGS)));
  }

  @Test
  void storesAndClearsTheBindingsOfTheBoard() {
    Board stored = await(storeBoardLegacy.execute(
        new StoreBoardLegacy.Command(boardTarget(Optional.empty()),
            BINDINGS)));
    Board cleared = await(clearBoardLegacy.execute(
        new ClearBoardLegacy.Command(boardTarget(Optional.of(SAVED.next())),
            LegacyField.BINDINGS)));

    assertEquals(Optional.of(BINDINGS.json()),
        stored.legacy().value(LegacyField.BINDINGS));
    assertEquals(new Revision(3), cleared.revision());
    assertEquals(Optional.empty(), purchases.boards.get(WORKSPACE, ID)
        .legacy().value(LegacyField.BINDINGS));
    assertEquals(List.of(
        new BoardLegacyStored(occurrence("b-compras"), "legacyBindings"),
        new BoardLegacyCleared(occurrence("b-compras"), "legacyBindings")),
        purchases.log.facts());
  }

  @Test
  void refusesTheBindingsOverAnOldRevision() {
    assertFails(Code.PRECONDITION_FAILED, storeBoardLegacy.execute(
        new StoreBoardLegacy.Command(boardTarget(Optional.of(new Revision(9))),
            BINDINGS)));
    assertEquals(0, purchases.boards.saves());
  }
}
