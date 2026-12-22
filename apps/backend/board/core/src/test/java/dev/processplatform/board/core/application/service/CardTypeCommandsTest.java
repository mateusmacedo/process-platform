package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER_FIELDS;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static dev.processplatform.board.core.application.service.PurchasesBoard.orderType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeAdded;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeFieldsDefined;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRecolored;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRemoved;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRenamed;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Revision;

class CardTypeCommandsTest {

  private static final CardTypeId ASSET = new CardTypeId("t-asset");
  private static final CardFields PAID = new CardFields(
      List.of(new CardField("paid", "Pago", CardFieldKind.BOOLEAN, List.of(),
          Optional.empty(), false)));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddCardType addCardType = new AddCardType(purchases.grants,
      purchases.boards, purchases.cardTypes, () -> ASSET, CLOCK);
  private final EditCardType editCardType = new EditCardType(purchases.grants,
      purchases.boards, purchases.cardTypes, CLOCK);
  private final DefineCardTypeFields defineFields = new DefineCardTypeFields(
      purchases.grants, purchases.boards, purchases.cardTypes, CLOCK);
  private final RemoveCardType removeCardType = new RemoveCardType(
      purchases.grants, purchases.boards, purchases.cardTypes, CLOCK);

  @BeforeEach
  void storeTheOrderType() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cardTypes.put(WORKSPACE, orderType(0));
  }

  private void touchOrder() {
    CardType current = purchases.cardTypes.get(WORKSPACE, ORDER);
    purchases.cardTypes.put(WORKSPACE, new CardType(current.id(),
        current.board(), current.name(), current.color(), current.fields(),
        current.usage(), current.createdAt(), current.revision().next()));
  }

  private AddCardType.Command adding(String name) {
    return new AddCardType.Command(WORKSPACE, ID, name, Color.SUCCESS, PAID,
        REQUEST);
  }

  private DefineCardTypeFields.Command defining(CardFields fields,
      Optional<Revision> expected) {
    return new DefineCardTypeFields.Command(WORKSPACE, ID, ORDER, expected,
        fields, REQUEST);
  }

  @Test
  void addsTheTypeWithItsFieldsToTheCatalog() {
    CardType added = await(addCardType.execute(adding(" Patrimônio ")));

    assertEquals(new CardType(ASSET, ID, "Patrimônio", Color.SUCCESS, PAID, 0,
        NOW, SAVED), added);
    assertEquals(added, purchases.cardTypes.get(WORKSPACE, ASSET));
    assertEquals(List.of(new CardTypeAdded(occurrence("t-asset"), ID.value(),
        "Patrimônio", "success", List.of("paid"))), purchases.log.facts());
  }

  @Test
  void refusesTheNameOfAnotherTypeAndOfTheStandardType() {
    assertFails(Code.CONFLICT, addCardType.execute(adding("PEDIDO")));
    assertFails(Code.CONFLICT, addCardType.execute(adding("Cartão")));
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesToAddWithoutTheUpdatePermissionOrOnAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, addCardType.execute(adding("Patrimônio")));
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);
    assertFails(Code.NOT_FOUND, addCardType.execute(new AddCardType.Command(
        OTHER_WORKSPACE, ID, "Patrimônio", Color.INFO, PAID, REQUEST)));
  }

  @Test
  void renamesAndRecolorsTheType() {
    CardType edited = await(editCardType.execute(new EditCardType.Command(
        WORKSPACE, ID, ORDER, SAVED, Optional.of("Compra"),
        Optional.of(Color.DANGER), REQUEST)));

    assertEquals("Compra", edited.name());
    assertEquals(Color.DANGER, edited.color());
    assertEquals(SAVED.next(), edited.revision());
    assertEquals(List.of(new CardTypeRenamed(occurrence("t-pedido"), "Compra"),
        new CardTypeRecolored(occurrence("t-pedido"), "danger")),
        purchases.log.facts());
  }

  @Test
  void editsNothingWhenNothingChanges() {
    CardType same = await(editCardType.execute(new EditCardType.Command(
        WORKSPACE, ID, ORDER, SAVED, Optional.of("Pedido"), Optional.empty(),
        REQUEST)));

    assertEquals(SAVED, same.revision());
    assertEquals(0, purchases.cardTypes.saves());
  }

  @Test
  void refusesAnEditOverAnOldRevisionOrWithATakenName() {
    purchases.cardTypes.put(WORKSPACE, new CardType(ASSET, ID, "Patrimônio",
        Color.INFO, CardFields.none(), 0, NOW, SAVED));

    assertFails(Code.PRECONDITION_FAILED,
        editCardType.execute(new EditCardType.Command(WORKSPACE, ID, ORDER,
            new Revision(4), Optional.of("Compra"), Optional.empty(),
            REQUEST)));
    assertFails(Code.CONFLICT,
        editCardType.execute(new EditCardType.Command(WORKSPACE, ID, ORDER,
            SAVED, Optional.of("patrimonio"), Optional.empty(), REQUEST)));
    assertFails(Code.NOT_FOUND,
        editCardType.execute(new EditCardType.Command(WORKSPACE, ID,
            new CardTypeId("t-x"), SAVED, Optional.empty(), Optional.empty(),
            REQUEST)));
  }

  @Test
  void definesTheFieldsOfTheType() {
    CardType defined = await(
        defineFields.execute(defining(PAID, Optional.of(SAVED))));

    assertEquals(PAID, defined.fields());
    assertEquals(List.of(new CardTypeFieldsDefined(occurrence("t-pedido"),
        List.of("paid"))), purchases.log.facts());
  }

  @Test
  void definesNothingWhenTheFieldsAreTheSame() {
    CardType same = await(
        defineFields.execute(defining(ORDER_FIELDS, Optional.empty())));

    assertEquals(SAVED, same.revision());
    assertEquals(0, purchases.cardTypes.saves());
  }

  @Test
  void definesTheFieldsEvenWhenAnotherRequestChangedTheTypeAfterTheRead() {
    purchases.cardTypes.interfere(() -> {
      touchOrder();
      purchases.cardTypes.interfere(() -> {
      });
    });

    CardType defined = await(
        defineFields.execute(defining(PAID, Optional.empty())));

    assertEquals(PAID, defined.fields());
    assertEquals(2, purchases.cardTypes.saves());
  }

  @Test
  void answersConflictAfterTheLastAttemptToDefineTheFields() {
    purchases.cardTypes.interfere(this::touchOrder);

    assertFails(Code.CONFLICT,
        defineFields.execute(defining(PAID, Optional.empty())));
    assertEquals(WriteAttempts.ATTEMPTS, purchases.cardTypes.saves());
  }

  @Test
  void refusesFieldsOverARevisionThatIsNotTheStoredOne() {
    assertFails(Code.PRECONDITION_FAILED,
        defineFields.execute(defining(PAID, Optional.of(new Revision(4)))));
  }

  @Test
  void removesTheTypeThatNoCardUses() {
    await(removeCardType.execute(new RemoveCardType.Command(WORKSPACE, ID,
        ORDER, SAVED, REQUEST)));

    assertNull(purchases.cardTypes.get(WORKSPACE, ORDER));
    assertEquals(List.of(new CardTypeRemoved(occurrence("t-pedido"))),
        purchases.log.facts());
  }

  @Test
  void refusesToRemoveATypeInUseOrOverAnOldRevision() {
    purchases.cardTypes.put(WORKSPACE, orderType(2));

    assertFails(Code.CARD_TYPE_IN_USE, removeCardType.execute(
        new RemoveCardType.Command(WORKSPACE, ID, ORDER, SAVED, REQUEST)));
    assertFails(Code.PRECONDITION_FAILED,
        removeCardType.execute(new RemoveCardType.Command(WORKSPACE, ID,
            ORDER, new Revision(4), REQUEST)));
    assertFails(Code.NOT_FOUND,
        removeCardType.execute(new RemoveCardType.Command(WORKSPACE,
            new BoardId("b-x"), ORDER, SAVED, REQUEST)));
  }
}
