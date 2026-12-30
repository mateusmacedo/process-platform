package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BOARD;
import static dev.processplatform.board.persistence.CardSamples.BY;
import static dev.processplatform.board.persistence.CardSamples.CARD_ITEMS;
import static dev.processplatform.board.persistence.CardSamples.COFFEE;
import static dev.processplatform.board.persistence.CardSamples.DOING;
import static dev.processplatform.board.persistence.CardSamples.IN_TODO;
import static dev.processplatform.board.persistence.CardSamples.SAVED;
import static dev.processplatform.board.persistence.CardSamples.TODO;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.creation;
import static dev.processplatform.board.persistence.CardSamples.ordered;
import static dev.processplatform.board.persistence.CardSamples.parentOf;
import static dev.processplatform.board.persistence.CardSamples.stored;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardChecklist;
import dev.processplatform.board.core.domain.model.CardDue;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFact.ChecklistItemConverted;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardScheduling;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChecklistItem;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoCardsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  @Test
  void findsTheCardWithAStrongRead() {
    dynamo.reads(stored(coffee()));

    Card found = await(cards.find(WORKSPACE, COFFEE));

    assertEquals(coffee(), found);
    assertTrue(dynamo.get().consistentRead());
    assertEquals("WS#w-1#CARD#card-1", dynamo.get().key().get("pk").s());
    assertEquals("CARD", dynamo.get().key().get("sk").s());
  }

  @Test
  void answersNullForAMissingCard() {
    dynamo.reads(null);

    assertNull(await(cards.find(WORKSPACE, COFFEE)));
  }

  @Test
  void keepsTheOptionalFieldsOfTheCard() {
    Card full = new Card(COFFEE, BOARD, TODO, 7, Position.first(),
        "Comprar café", "Do mês", Optional.of(new CardTypeId("t-1")),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.of(new PersonId("p-ana")), Optional.of(new CardId("card-0")),
        3, SAVED);

    dynamo.reads(stored(full));

    assertEquals(full, await(cards.find(WORKSPACE, COFFEE)));
    assertEquals("Do mês", stored(full).get("description").s());
    assertEquals("3", stored(full).get("attachments").n());
    assertFalse(stored(coffee()).containsKey("description"));
    assertFalse(stored(coffee()).containsKey("parentId"));
    assertFalse(stored(coffee()).containsKey("attachments"));
  }

  @Test
  void createsTheCardTheBoardAndTheColumnInOneTransaction() {
    dynamo.acceptsWrites();

    Card created = await(cards.create(creation(), MockedDynamo.CONTEXT));

    assertEquals(new Revision(1), created.revision());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(7, actions.size());
    assertEquals(actions.get(0).put().item(),
        actions.get(3).put().item().get("result").m());
    assertEquals("card.created.v1",
        actions.get(4).put().item().get("type").s());
    assertEquals("WS#w-1#CARD#card-1",
        actions.get(5).put().item().get("pk").s());
    Map<String, AttributeValue> card = actions.get(0).put().item();
    assertEquals("WS#w-1#CARD#card-1", card.get("pk").s());
    assertEquals(IN_TODO, card.get("gsi1pk").s());
    assertEquals(Position.first().value() + "#card-1",
        card.get("gsi1sk").s());
    assertEquals("1", card.get("revision").n());
    assertEquals("attribute_not_exists(pk)",
        actions.get(0).put().conditionExpression());
    assertFalse(actions.get(0).put().hasExpressionAttributeNames());
    assertFalse(actions.get(0).put().hasExpressionAttributeValues());
  }

  @Test
  void numbersTheCardOnTheBoardWithoutTouchingItsRevision() {
    dynamo.acceptsWrites();

    await(cards.create(creation(), MockedDynamo.CONTEXT));

    Update board = dynamo.transaction().transactItems().get(1).update();
    assertEquals("WS#w-1#BOARD#b-1", board.key().get("pk").s());
    assertEquals("SET #nextNumber = :next ADD #cardCount :count",
        board.updateExpression());
    assertEquals("1", board.expressionAttributeValues().get(":count").n());
    assertEquals("#nextNumber = :number", board.conditionExpression());
    assertEquals("7", board.expressionAttributeValues().get(":number").n());
    assertEquals("8", board.expressionAttributeValues().get(":next").n());
    assertFalse(board.expressionAttributeNames().containsValue("revision"));
  }

  @Test
  void writesTheWholeColumnOverTheRevisionRead() {
    dynamo.acceptsWrites();

    await(cards.create(creation(), MockedDynamo.CONTEXT));

    TransactWriteItem column = dynamo.transaction().transactItems().get(2);
    Map<String, AttributeValue> item = column.put().item();
    assertEquals("1", item.get("occupancy").n());
    assertEquals(Position.first().value(), item.get("cardsEnd").s());
    assertEquals("3", item.get("revision").n());
    assertTrue(column.put().conditionExpression().contains("= :revision"));
    assertEquals("2",
        column.put().expressionAttributeValues().get(":revision").n());
  }

  @Test
  void refusesTheCreationWhenTheBoardOrTheColumnChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError error = assertFails(
        cards.create(creation(), MockedDynamo.CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void answersTheCardOfTheSameRequestThatCreatedFirst() {
    Card winner = coffee();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CREATED,
        row(CardItem.class, CardItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    Card created = await(cards.create(creation(), MockedDynamo.CONTEXT));

    assertEquals(winner, created);
  }

  @Test
  void savesTheWholeCardOverTheRevisionRead() {
    dynamo.acceptsWrites();

    Card saved = await(cards.save(WORKSPACE,
        coffee().retitle("Comprar chá", BY), MockedDynamo.CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    Map<String, AttributeValue> item = actions.get(0).put().item();
    assertEquals("Comprar chá", item.get("title").s());
    assertEquals("3", item.get("revision").n());
    assertTrue(actions.get(0).put().conditionExpression()
        .contains("= :revision"));
    assertEquals("card.retitled.v1",
        actions.get(2).put().item().get("type").s());
    assertTrue(actions.get(3).put().item().get("sk").s()
        .startsWith("ACTIVITY#"));
  }

  @Test
  void answersTheCardOfTheSameRequestThatSavedFirst() {
    Card winner = coffee();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED,
        row(CardItem.class, CardItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    Card saved = await(cards.save(WORKSPACE,
        coffee().retitle("Comprar chá", BY), MockedDynamo.CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void refusesASaveOverAStaleRevision() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.CONDITION_FAILED,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError error = assertFails(cards.save(WORKSPACE,
        coffee().retitle("Chá", BY), MockedDynamo.CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);
    Uni<Card> saving = cards.save(WORKSPACE, coffee().retitle("Chá", BY),
        MockedDynamo.CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(saving));

    assertSame(busy, kept);
  }

  @Test
  void keepsTheValuesOfTheFieldsAsJsonInTheCard() {
    Card card = ordered(new CardFieldValues(Map.of("invoice", "NF-1",
        "amount", new BigDecimal("12.5"), "paid", true)));

    Map<String, AttributeValue> item = stored(card);

    assertEquals("t-order", item.get("typeId").s());
    assertEquals("{\"amount\":12.5,\"invoice\":\"NF-1\",\"paid\":true}",
        item.get("fields").s());
    assertEquals(card,
        TableSchema.fromBean(CardItem.class).mapToItem(item).toCard());
    assertFalse(stored(coffee()).containsKey("fields"));
  }

  @Test
  void keepsTheLabelsTheDueAndTheChecklistOfTheCard() {
    dynamo.acceptsWrites();
    Card plain = coffee();
    Card extras = new Card(plain.id(), plain.board(), plain.column(),
        plain.number(), plain.position(), plain.title(), plain.description(),
        plain.type(), plain.fields(),
        List.of(new LabelId("l-1"), new LabelId("l-2")),
        Optional.of(new CardDue(LocalDate.parse("2026-12-10"), true)),
        new Checklist(List.of(
            new ChecklistItem(new ChecklistItemId("i-1"), "Cotar", true),
            new ChecklistItem(new ChecklistItemId("i-2"), "Pagar", false))),
        plain.assignee(), plain.parent(), plain.blockers(), plain.children(),
        plain.attachments(),
        plain.revision());

    Card saved = await(cards.save(WORKSPACE,
        CardChecklist.addChecklistItem(extras, new ChecklistItemId("i-3"),
            "Guardar", BY),
        MockedDynamo.CONTEXT));

    Map<String, AttributeValue> item = dynamo.transaction().transactItems()
        .get(0).put().item();
    assertEquals(List.of(AttributeValue.fromS("l-1"),
        AttributeValue.fromS("l-2")), item.get("labelIds").l());
    assertEquals("2026-12-10", item.get("due").s());
    assertTrue(item.get("dueDone").bool());
    assertEquals(saved.checklist(),
        ChecklistJson.read(item.get("checklist").s()));
    assertEquals(saved, CARD_ITEMS.mapToItem(item).toCard());
  }

  @Test
  void leavesOutOfTheItemTheExtrasTheCardDoesNotHave() {
    Map<String, AttributeValue> item = stored(coffee());

    assertNull(item.get("labelIds"));
    assertNull(item.get("due"));
    assertNull(item.get("dueDone"));
    assertNull(item.get("checklist"));
  }

  @Test
  void keepsAPendingDueWithoutTheDoneMark() {
    Card plain = coffee();
    Card pending = CardScheduling
        .scheduleDue(plain, LocalDate.parse("2026-12-10"), BY).state();

    Map<String, AttributeValue> item = stored(pending);

    assertNull(item.get("dueDone"));
    assertEquals(pending.due(), CARD_ITEMS.mapToItem(item).toCard().due());
  }

  @Test
  void refusesChecklistJsonThatCannotBeRead() {
    assertThrows(IllegalStateException.class,
        () -> ChecklistJson.read("{not json"));
  }

  @Test
  void keepsTheBlockersAndTheChildCountsOfTheCard() {
    Card linked = new Card(COFFEE, BOARD, TODO, 7, Position.first(),
        "Comprar café", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), List.of(new CardId("card-8"), new CardId("card-9")),
        ChildCounts.none().entered(TODO).entered(DOING), 0, SAVED);

    dynamo.reads(stored(linked));

    assertEquals(linked, await(cards.find(WORKSPACE, COFFEE)));
    assertEquals(List.of("card-8", "card-9"), stored(linked).get("blockedBy")
        .l().stream().map(AttributeValue::s).toList());
    assertEquals("1", stored(linked).get("children").m().get("c-doing").n());
    assertFalse(stored(coffee()).containsKey("blockedBy"));
    assertFalse(stored(coffee()).containsKey("children"));
  }

  @Test
  void createsTheChildWithTheParentAndItsFactsVersions() {
    dynamo.acceptsWrites();
    Cards.NewCard plain = creation();
    Card parent = parentOf("card-9", ChildCounts.none().entered(TODO));
    ChecklistItemConverted converted = new ChecklistItemConverted(
        BY.occurrence("card-9"), "i-1", "Comprar café",
        new CardRef("card-1", "Comprar café"));
    Cards.NewCard child = new Cards.NewCard(plain.board(), plain.column(),
        plain.card(), Optional.of(new Change<>(parent, List.of(converted))));

    await(cards.create(child, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(11, actions.size());
    Map<String, AttributeValue> stored = actions.get(3).put().item();
    assertEquals("WS#w-1#CARD#card-9", stored.get("pk").s());
    assertEquals("3", stored.get("revision").n());
    assertEquals("1", stored.get("children").m().get("c-todo").n());
    assertEquals("2",
        actions.get(3).put().expressionAttributeValues().get(":revision").n());
    Map<String, AttributeValue> link = actions.get(4).put().item();
    assertEquals("WS#w-1#CARD#card-9", link.get("pk").s());
    assertEquals("CHILD#card-1", link.get("sk").s());
    Map<String, AttributeValue> created = actions.get(6).put().item();
    Map<String, AttributeValue> fromParent = actions.get(8).put().item();
    assertEquals("card.created.v1", created.get("type").s());
    assertEquals("1", created.get("aggregateVersion").n());
    assertEquals("card.checklist-item-converted.v1",
        fromParent.get("type").s());
    assertEquals("3", fromParent.get("aggregateVersion").n());
    assertEquals("WS#w-1#CARD#card-9",
        actions.get(9).put().item().get("pk").s());
  }

  @Test
  void checksTheMarkOfTheWorkspaceWhenItCreatesTheCard() {
    dynamo.acceptsWrites();

    await(cards.create(creation(), MockedDynamo.CONTEXT));

    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo.client).transactWriteItems(sent.capture());
    assertTrue(
        MockedDynamo.markCheckOf(sent.getValue().transactItems()) >= 0);
  }

  @Test
  void createsNoCardForAWorkspaceMarkedBeforeTheWrite() {
    dynamo.answersTheMarkCheck("ConditionalCheckFailed", 1);

    Uni<Card> creating = cards.create(creation(), MockedDynamo.CONTEXT);

    BoardError error = assertThrows(BoardError.class, () -> await(creating));

    assertEquals(BoardError.Code.WORKSPACE_DELETED, error.code());
    dynamo.sent(1);
  }

  @Test
  void repeatsTheCardCreationThatDisputedTheMark() {
    dynamo.answersTheMarkCheck("TransactionConflict", 2);

    Card created = await(cards.create(creation(), MockedDynamo.CONTEXT));

    assertEquals(new Revision(1), created.revision());
    dynamo.sent(3);
  }

  @Test
  void givesUpTheCardCreationAfterThreeRepetitions() {
    dynamo.answersTheMarkCheck("TransactionConflict", Integer.MAX_VALUE);

    Uni<Card> creating = cards.create(creation(), MockedDynamo.CONTEXT);

    assertThrows(RuntimeException.class, () -> await(creating));

    dynamo.sent(4);
  }
}
