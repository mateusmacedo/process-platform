package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static dev.processplatform.board.core.application.service.PurchasesBoard.orderType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardTypeChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardTypeCleared;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

class CardTypeChoiceTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final CardTypeId ASSET = new CardTypeId("t-asset");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ChangeCardType changeCardType = new ChangeCardType(
      purchases.grants, purchases.boards, purchases.cards,
      purchases.cardTypes, purchases.validator, CLOCK);
  private final ClearCardType clearCardType = new ClearCardType(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCardAndTheTypes() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cardTypes.put(WORKSPACE, orderType(0));
    purchases.cardTypes.put(WORKSPACE, new CardType(ASSET, ID, "Patrimônio",
        Color.SUCCESS, CardFields.none(), 0, NOW, SAVED));
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private ChangeCardType.Command choosing(CardTypeId type,
      Map<String, Object> values, Optional<Revision> expected) {
    return new ChangeCardType.Command(WORKSPACE, COFFEE, type, values,
        expected, REQUEST);
  }

  private void storeOrdered(Map<String, Object> values) {
    Card stored = purchases.cards.get(WORKSPACE, COFFEE);
    purchases.cards.put(WORKSPACE, new Card(stored.id(), stored.board(),
        stored.column(), stored.number(), stored.position(), stored.title(),
        stored.description(), Optional.of(ORDER), new CardFieldValues(values),
        List.of(), Optional.empty(), Checklist.none(),
        stored.assignee(), stored.parent(), stored.blockers(),
        stored.children(), stored.attachments(),
        stored.revision()));
    purchases.cardTypes.count(WORKSPACE, ORDER, 1);
  }

  private void touchCard() {
    Card stored = purchases.cards.get(WORKSPACE, COFFEE);
    purchases.cards.put(WORKSPACE, new Card(stored.id(), stored.board(),
        stored.column(), stored.number(), stored.position(), stored.title(),
        stored.description(), stored.type(), stored.fields(), stored.labels(),
        stored.due(), stored.checklist(),
        stored.assignee(), stored.parent(), stored.blockers(),
        stored.children(), stored.attachments(),
        stored.revision().next()));
  }

  @Test
  void putsTheCardInTheTypeWithTheValuesOfItsFields() {
    CardView view = await(changeCardType.execute(choosing(ORDER,
        Map.of("invoice", "NF-1", "amount", new BigDecimal("12.50")),
        Optional.of(SAVED))));

    assertEquals(Optional.of(ORDER), view.card().type());
    assertEquals(new CardFieldValues(Map.of("invoice", "NF-1", "amount",
        new BigDecimal("12.5"))), view.card().fields());
    assertEquals("QD-7", view.code());
    assertEquals(1, purchases.cardTypes.get(WORKSPACE, ORDER).usage());
    assertEquals(List.of(new CardTypeChanged(occurrence("card-7"),
        "t-pedido")), purchases.log.facts());
  }

  @Test
  void movesTheCountFromThePreviousTypeToTheNewOne() {
    storeOrdered(Map.of("invoice", "NF-1"));

    CardView view = await(
        changeCardType.execute(choosing(ASSET, Map.of(), Optional.empty())));

    assertEquals(Optional.of(ASSET), view.card().type());
    assertEquals(CardFieldValues.none(), view.card().fields());
    assertEquals(0, purchases.cardTypes.get(WORKSPACE, ORDER).usage());
    assertEquals(1, purchases.cardTypes.get(WORKSPACE, ASSET).usage());
  }

  @Test
  void changesOnlyTheValuesWhenTheTypeIsTheSame() {
    storeOrdered(Map.of("invoice", "NF-1"));

    await(changeCardType.execute(choosing(ORDER,
        Map.of("invoice", "NF-2"), Optional.empty())));

    assertEquals(1, purchases.cardTypes.get(WORKSPACE, ORDER).usage());
    assertEquals(List.of(new CardFieldsChanged(occurrence("card-7"),
        List.of("invoice"))), purchases.log.facts());
  }

  @Test
  void writesNothingWhenTheTypeAndTheValuesAreTheSame() {
    storeOrdered(Map.of("invoice", "NF-1"));

    CardView view = await(changeCardType.execute(choosing(ORDER,
        Map.of("invoice", "NF-1"), Optional.empty())));

    assertEquals(SAVED, view.card().revision());
    assertEquals(0, purchases.cards.retypes());
  }

  @Test
  void refusesTheValuesThatDoNotFitTheType() {
    BoardError refused = assertThrows(BoardError.class,
        () -> await(changeCardType.execute(choosing(ORDER,
            Map.of("amount", "dez"), Optional.empty()))));

    assertEquals(Code.INVALID_CARD_FIELDS, refused.code());
    assertEquals(List.of(new FieldRefusal("amount", "fora do tipo"),
        new FieldRefusal("invoice", "obrigatório")), refused.fields());
    assertEquals(0, purchases.cards.retypes());
  }

  @Test
  void refusesATypeThatIsNotOfTheBoardOfTheCard() {
    purchases.cardTypes.put(WORKSPACE, new CardType(new CardTypeId("t-other"),
        new BoardId("b-other"), "Outro", Color.INFO, CardFields.none(), 0, NOW,
        SAVED));

    assertFails(Code.INVALID_INPUT, changeCardType.execute(choosing(
        new CardTypeId("t-other"), Map.of(), Optional.empty())));
    assertFails(Code.INVALID_INPUT, changeCardType.execute(
        choosing(new CardTypeId("t-x"), Map.of(), Optional.empty())));
  }

  @Test
  void readsAgainWhenTheTypeLeavesTheCatalogDuringTheWrite() {
    purchases.cards.interfereWithRetypes(() -> {
      purchases.cardTypes.remove(WORKSPACE, ORDER);
      purchases.cards.interfereWithRetypes(() -> {
      });
    });

    assertFails(Code.INVALID_INPUT, changeCardType.execute(choosing(ORDER,
        Map.of("invoice", "NF-1"), Optional.empty())));
    assertEquals(1, purchases.cards.retypes());
  }

  @Test
  void retriesWhenTheCardChangesAndAnswersConflictAfterTheLastAttempt() {
    purchases.cards.interfereWithRetypes(this::touchCard);

    assertFails(Code.CONFLICT, changeCardType.execute(
        choosing(ASSET, Map.of(), Optional.empty())));
    assertEquals(WriteAttempts.ATTEMPTS, purchases.cards.retypes());
  }

  @Test
  void refusesARevisionThatIsNotTheStoredOneOrWithoutPermission() {
    assertFails(Code.PRECONDITION_FAILED, changeCardType.execute(
        choosing(ASSET, Map.of(), Optional.of(new Revision(4)))));
    assertFails(Code.PRECONDITION_FAILED, clearCardType.execute(
        new ClearCardType.Command(WORKSPACE, COFFEE,
            Optional.of(new Revision(4)), REQUEST)));
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    assertFails(Code.FORBIDDEN, changeCardType.execute(
        choosing(ASSET, Map.of(), Optional.empty())));
    assertFails(Code.FORBIDDEN, clearCardType.execute(
        new ClearCardType.Command(WORKSPACE, COFFEE, Optional.empty(),
            REQUEST)));
  }

  @Test
  void takesTheCardBackToTheStandardType() {
    storeOrdered(Map.of("invoice", "NF-1"));

    CardView view = await(clearCardType.execute(new ClearCardType.Command(
        WORKSPACE, COFFEE, Optional.of(SAVED), REQUEST)));

    assertEquals(Optional.empty(), view.card().type());
    assertEquals(CardFieldValues.none(), view.card().fields());
    assertEquals(0, purchases.cardTypes.get(WORKSPACE, ORDER).usage());
    assertEquals(List.of(new CardTypeCleared(occurrence("card-7"))),
        purchases.log.facts());
  }

  @Test
  void clearsNothingWhenTheCardHasNoType() {
    CardView view = await(clearCardType.execute(new ClearCardType.Command(
        WORKSPACE, COFFEE, Optional.empty(), REQUEST)));

    assertEquals(SAVED, view.card().revision());
    assertEquals(0, purchases.cards.retypes());
  }
}
