package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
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
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardRetitled;
import dev.processplatform.board.core.domain.model.CardFieldChanges;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

class EditCardTest {

  private static final CardId COFFEE = new CardId("card-7");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final EditCard editCard = new EditCard(purchases.grants,
      purchases.boards, purchases.cards, purchases.cardTypes,
      purchases.validator, CLOCK);

  EditCardTest() {
    Card stored = PurchasesBoard.card(COFFEE, TODO, 7, Position.first(),
        "Comprar café");
    purchases.cards.put(WORKSPACE, new Card(stored.id(), stored.board(),
        stored.column(), stored.number(), stored.position(), stored.title(),
        "Do mês", stored.type(), stored.fields(), stored.labels(), stored.due(),
        stored.checklist(), stored.assignee(),
        stored.parent(), stored.blockers(), stored.children(),
        stored.attachments(),
        stored.revision()));
  }

  private CardView edit(Optional<String> title, Optional<String> description) {
    return await(editCard.execute(new EditCard.Command(WORKSPACE, COFFEE,
        SAVED, title, description, Optional.empty(), REQUEST)));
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
    assertEquals(List.of(new CardRetitled(occurrence("card-7"), "Comprar chá"),
        new CardDescriptionChanged(occurrence("card-7"))),
        purchases.log.facts());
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
            new Revision(2), Optional.of("Comprar chá"), Optional.empty(),
            Optional.empty(),
            REQUEST)));
  }

  @Test
  void refusesABlankTitle() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.INVALID_INPUT, editCard.execute(new EditCard.Command(
        WORKSPACE, COFFEE, SAVED, Optional.of(" "), Optional.empty(),
        Optional.empty(),
        REQUEST)));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, editCard.execute(new EditCard.Command(
        WORKSPACE, COFFEE, SAVED, Optional.of("Comprar chá"),
        Optional.empty(), Optional.empty(), REQUEST)));

    Card stored = purchases.cards.get(WORKSPACE, COFFEE);
    assertEquals("Comprar café", stored.title());
  }

  @Test
  void answersNotFoundForACardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, editCard.execute(new EditCard.Command(
        OTHER_WORKSPACE, COFFEE, SAVED, Optional.of("Comprar chá"),
        Optional.empty(), Optional.empty(), REQUEST)));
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
    purchases.cardTypes.put(WORKSPACE, orderType(1));
  }

  private CardView fill(CardFieldChanges changes) {
    return await(editCard.execute(new EditCard.Command(WORKSPACE, COFFEE,
        SAVED, Optional.empty(), Optional.empty(), Optional.of(changes),
        REQUEST)));
  }

  @Test
  void fillsTheFieldsOfTheTypeOfTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeOrdered(Map.of("invoice", "NF-1", "amount", 10));

    CardView edited = fill(new CardFieldChanges(
        Map.of("urgency", "alta"), Set.of("amount")));

    assertEquals(new CardFieldValues(Map.of("invoice", "NF-1", "urgency",
        "alta")), edited.card().fields());
    assertEquals(List.of(new CardFieldsChanged(occurrence("card-7"),
        List.of("amount", "urgency"))), purchases.log.facts());
  }

  @Test
  void dropsTheValuesOfFieldsThatTheTypeNoLongerHas() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeOrdered(Map.of("invoice", "NF-1", "gone", "x"));

    CardView edited = fill(new CardFieldChanges(
        Map.of("amount", new BigDecimal("3")), Set.of()));

    assertEquals(new CardFieldValues(Map.of("invoice", "NF-1", "amount", 3)),
        edited.card().fields());
    assertEquals(List.of(new CardFieldsChanged(occurrence("card-7"),
        List.of("amount", "gone"))), purchases.log.facts());
  }

  @Test
  void refusesTheValuesThatDoNotFitTheTypeOfTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeOrdered(Map.of("invoice", "NF-1"));

    CardFieldChanges changes = new CardFieldChanges(Map.of("amount", "dez"),
        Set.of("invoice"));
    BoardError refused = assertThrows(BoardError.class, () -> fill(changes));

    assertEquals(Code.INVALID_CARD_FIELDS, refused.code());
    assertEquals(List.of(new FieldRefusal("amount", "fora do tipo"),
        new FieldRefusal("invoice", "obrigatório")), refused.fields());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesValuesForACardWithoutAType() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardFieldChanges changes = new CardFieldChanges(Map.of("invoice", "NF-1"),
        Set.of());
    BoardError refused = assertThrows(BoardError.class, () -> fill(changes));

    assertEquals(List.of(new FieldRefusal("invoice", "desconhecido")),
        refused.fields());
    assertEquals(SAVED, fill(new CardFieldChanges(Map.of(), Set.of("x")))
        .card().revision());
  }

  @Test
  void treatsATypeThatLeftTheCatalogAsATypeWithoutFields() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeOrdered(Map.of("invoice", "NF-1"));
    purchases.cardTypes.remove(WORKSPACE, ORDER);

    CardView edited = fill(new CardFieldChanges(Map.of(), Set.of()));

    assertEquals(CardFieldValues.none(), edited.card().fields());
  }
}
