package dev.playground.board.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertSame;
import static dev.playground.board.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.board.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardLabels;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardDue;
import dev.playground.board.core.domain.model.CardFact.CardRef;
import dev.playground.board.core.domain.model.CardFact.ChecklistItemConverted;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMove;
import dev.playground.board.core.domain.model.CardSearch;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.Checklist;
import dev.playground.board.core.domain.model.ChecklistItem;
import dev.playground.board.core.domain.model.ChecklistItemId;
import dev.playground.board.core.domain.model.ChildCounts;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.LabelId;
import dev.playground.board.core.domain.model.PersonId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.Slot;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionCheck;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoCardsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final CardId COFFEE = new CardId("card-1");
  private static final String IN_TODO = "WS#w-1#BOARD#b-1#COLUMN#c-todo";
  private static final Revision SAVED = new Revision(2);
  private static final CardSearch EVERY_CARD = CardSearch.of(null,
      CodePrefix.standard());

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);

  private static final TableSchema<CardItem> CARD_ITEMS = TableSchema
      .fromBean(CardItem.class);

  private static Card card(CardId id, String title, Position position,
      long number) {
    return new Card(id, BOARD, TODO, number, position, title, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(),
        Optional.empty(), 0, SAVED);
  }

  private static Card coffee() {
    return card(COFFEE, "Comprar café", Position.first(), 7);
  }

  private static Map<String, AttributeValue> stored(Card card) {
    return row(CardItem.class, CardItem.of(WORKSPACE, card, card.revision()));
  }

  private static Map<String, AttributeValue> lastKey(Card card) {
    return Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#" + card.id().value()),
        "sk", AttributeValue.fromS("CARD"), "gsi1pk",
        AttributeValue.fromS(IN_TODO), "gsi1sk", AttributeValue.fromS(
            card.position().value() + "#" + card.id().value()));
  }

  private static QueryResponse page(List<Card> found,
      Map<String, AttributeValue> last) {
    List<Map<String, AttributeValue>> rows = new ArrayList<>();
    for (Card card : found) {
      rows.add(stored(card));
    }
    QueryResponse.Builder page = QueryResponse.builder().items(rows);
    if (last != null) {
      page.lastEvaluatedKey(last);
    }
    return page.build();
  }

  private static Cards.Listing listing(CardSearch search, String cursor,
      int limit) {
    return new Cards.Listing(BOARD, TODO, search, cursor, limit);
  }

  private static Cards.NewCard creation() {
    Board counted = new Board(BOARD, WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 8, 7,
        new Revision(5));
    Column column = new Column(TODO, BOARD, "A fazer", Position.first(),
        Optional.empty(), false, false, 1, Optional.of(Position.first()),
        SAVED);
    Change<Card> fresh = Card.create(COFFEE, BOARD, TODO, 7,
        Position.first(), "Comprar café", "", BY);
    return new Cards.NewCard(counted, column, fresh);
  }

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
    assertEquals(6, actions.size());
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

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.create(creation(), MockedDynamo.CONTEXT)));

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

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.save(WORKSPACE, coffee().retitle("Chá", BY),
            MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class,
        () -> await(cards.save(WORKSPACE, coffee().retitle("Chá", BY),
            MockedDynamo.CONTEXT)));

    assertSame(busy, kept);
  }

  @Test
  void listsTheCardsOfTheColumnFromTheIndex() {
    Card tea = card(new CardId("card-2"), "Comprar chá",
        Position.after(Position.first()).orElseThrow(), 8);
    dynamo.queryPages(page(List.of(coffee(), tea), null));

    Cards.Results found = await(
        cards.list(WORKSPACE, listing(EVERY_CARD, null, 20)));

    assertEquals(List.of(coffee(), tea), found.cards());
    assertNull(found.nextCursor());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi1", sent.indexName());
    assertEquals(20, sent.limit());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS(IN_TODO)));
  }

  @Test
  void continuesFromTheCursorOfThePreviousPage() {
    dynamo.queryPages(page(List.of(coffee()), lastKey(coffee())),
        page(List.of(), null));
    String cursor = await(cards.list(WORKSPACE, listing(EVERY_CARD, null, 1)))
        .nextCursor();

    await(cards.list(WORKSPACE, listing(EVERY_CARD, cursor, 1)));

    assertNotNull(cursor);
    assertEquals(lastKey(coffee()),
        dynamo.queries().get(1).exclusiveStartKey());
  }

  @Test
  void readsPageAfterPageUntilTheSearchFillsThePage() {
    Card bill = card(new CardId("card-2"), "Pagar boleto",
        Position.after(Position.first()).orElseThrow(), 8);
    Card latte = card(new CardId("card-3"), "Café com leite",
        Position.after(bill.position()).orElseThrow(), 9);
    dynamo.queryPages(page(List.of(bill), lastKey(bill)),
        page(List.of(coffee(), latte), lastKey(latte)));
    CardSearch coffeeSearch = CardSearch.of("café", CodePrefix.standard());

    Cards.Results found = await(
        cards.list(WORKSPACE, listing(coffeeSearch, null, 2)));

    assertEquals(List.of(coffee(), latte), found.cards());
    assertEquals(2, dynamo.queries().size());
    assertEquals(CardsCursor.encode(lastKey(latte)), found.nextCursor());
  }

  @Test
  void stopsAfterTheLastReadWithACursor() {
    QueryResponse[] pages = new QueryResponse[DynamoCards.MAX_READS];
    for (int read = 0; read < pages.length; read++) {
      pages[read] = page(List.of(coffee()), lastKey(coffee()));
    }
    dynamo.queryPages(pages);
    CardSearch nothing = CardSearch.of("boleto", CodePrefix.standard());

    Cards.Results found = await(
        cards.list(WORKSPACE, listing(nothing, null, 20)));

    assertEquals(List.of(), found.cards());
    assertNotNull(found.nextCursor());
    assertEquals(DynamoCards.MAX_READS, dynamo.queries().size());
  }

  @Test
  void refusesACursorItDidNotIssue() {
    BoardError notBase64 = assertThrows(BoardError.class, () -> await(
        cards.list(WORKSPACE, listing(EVERY_CARD, "%%%", 20))));
    String withoutId = Base64.getUrlEncoder()
        .encodeToString("a0#".getBytes(StandardCharsets.UTF_8));
    BoardError malformed = assertThrows(BoardError.class, () -> await(
        cards.list(WORKSPACE, listing(EVERY_CARD, withoutId, 20))));
    String withoutPosition = Base64.getUrlEncoder()
        .encodeToString("card-1".getBytes(StandardCharsets.UTF_8));
    BoardError unordered = assertThrows(BoardError.class, () -> await(
        cards.list(WORKSPACE, listing(EVERY_CARD, withoutPosition, 20))));

    assertEquals(Code.INVALID_INPUT, notBase64.code());
    assertEquals(Code.INVALID_INPUT, malformed.code());
    assertEquals(Code.INVALID_INPUT, unordered.code());
  }

  @Test
  void startsFromTheTopWithABlankCursor() {
    dynamo.queryPages(
        QueryResponse.builder().items(List.of()).lastEvaluatedKey(Map.of())
            .build());

    Cards.Results found = await(
        cards.list(WORKSPACE, listing(EVERY_CARD, " ", 20)));

    assertNull(found.nextCursor());
    assertFalse(dynamo.queries().get(0).hasExclusiveStartKey());
  }

  private static Column column(ColumnId id, Position position, int occupancy,
      Optional<Position> cardsEnd) {
    return new Column(id, BOARD, "Coluna " + id.value(), position,
        Optional.empty(), false, false, occupancy, cardsEnd, SAVED);
  }

  private static CardMove toDoing() {
    Column todo = column(TODO, Position.first(), 1,
        Optional.of(Position.first()));
    Column doing = column(DOING, Position.after(Position.first()).orElseThrow(),
        0, Optional.empty());
    return CardMove.of(coffee(), todo, Slot.atEnd(doing), BY);
  }

  @Test
  void readsTheCardsBeforeTheAnchorClosestFirstFromTheIndex() {
    Card tea = card(new CardId("card-0"), "Comprar chá", Position.first(), 6);
    Card anchor = card(COFFEE, "Comprar café",
        Position.after(Position.first()).orElseThrow(), 7);
    dynamo.queryPages(page(List.of(tea), null));

    List<Card> before = await(cards.preceding(WORKSPACE, anchor, 3));

    assertEquals(List.of(tea), before);
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi1", sent.indexName());
    assertFalse(sent.scanIndexForward());
    assertEquals(3, sent.limit());
    assertTrue(sent.keyConditionExpression().contains(" < "));
    assertTrue(sent.expressionAttributeValues().containsValue(
        AttributeValue.fromS(anchor.position().value() + "#card-1")));
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS(IN_TODO)));
  }

  @Test
  void readsTheCardsAfterTheAnchorClosestFirstFromTheIndex() {
    Card tea = card(new CardId("card-2"), "Comprar chá",
        Position.after(Position.first()).orElseThrow(), 8);
    dynamo.queryPages(page(List.of(tea), null));

    List<Card> after = await(cards.following(WORKSPACE, coffee(), 1));

    assertEquals(List.of(tea), after);
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi1", sent.indexName());
    assertTrue(sent.scanIndexForward() == null || sent.scanIndexForward());
    assertEquals(1, sent.limit());
    assertTrue(sent.keyConditionExpression().contains(" > "));
  }

  @Test
  void movesTheCardAndBothColumnsInOneTransaction() {
    dynamo.acceptsWrites();
    CardMove move = toDoing();

    Card moved = await(cards.move(WORKSPACE, move, MockedDynamo.CONTEXT));

    assertEquals(SAVED.next(), moved.revision());
    assertTrue(moved.isIn(DOING));
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(6, actions.size());
    Map<String, AttributeValue> card = actions.get(0).put().item();
    assertEquals("WS#w-1#CARD#card-1", card.get("pk").s());
    assertEquals("WS#w-1#BOARD#b-1#COLUMN#c-doing", card.get("gsi1pk").s());
    assertEquals("3", card.get("revision").n());
    assertEquals("2",
        actions.get(0).put().expressionAttributeValues().get(":revision").n());
    Map<String, AttributeValue> source = actions.get(1).put().item();
    assertEquals("COLUMN#c-todo", source.get("sk").s());
    assertEquals("0", source.get("occupancy").n());
    assertEquals("3", source.get("revision").n());
    Map<String, AttributeValue> target = actions.get(2).put().item();
    assertEquals("COLUMN#c-doing", target.get("sk").s());
    assertEquals("1", target.get("occupancy").n());
    assertEquals(move.card().state().position().value(),
        target.get("cardsEnd").s());
    assertEquals(card, actions.get(3).put().item().get("result").m());
    assertEquals("card.moved.v1", actions.get(4).put().item().get("type").s());
    assertTrue(actions.get(5).put().item().get("sk").s()
        .startsWith("ACTIVITY#"));
  }

  @Test
  void writesTheShiftedNeighborsOverTheirRevisions() {
    dynamo.acceptsWrites();
    Position later = Position.after(Position.first()).orElseThrow();
    Card tea = card(new CardId("card-2"), "Comprar chá", later, 8);
    Card shifted = tea
        .shiftedTo(Position.after(later).orElseThrow());
    CardMove move = new CardMove(coffee().moveTo(TODO, later, BY), List.of(),
        List.of(shifted));

    await(cards.move(WORKSPACE, move, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(5, actions.size());
    Map<String, AttributeValue> neighbor = actions.get(1).put().item();
    assertEquals("WS#w-1#CARD#card-2", neighbor.get("pk").s());
    assertEquals(shifted.position().value(), neighbor.get("position").s());
    assertEquals("3", neighbor.get("revision").n());
    assertEquals("2",
        actions.get(1).put().expressionAttributeValues().get(":revision").n());
  }

  @Test
  void refusesTheMoveWhenAColumnChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.move(WORKSPACE, toDoing(), MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheMoveForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class,
        () -> await(cards.move(WORKSPACE, toDoing(), MockedDynamo.CONTEXT)));

    assertSame(busy, kept);
  }

  @Test
  void answersTheCardOfTheSameRequestThatMovedFirst() {
    Card winner = coffee();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED,
        row(CardItem.class, CardItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    Card moved = await(cards.move(WORKSPACE, toDoing(), MockedDynamo.CONTEXT));

    assertEquals(winner, moved);
  }
  private static final CardTypeId ORDER = new CardTypeId("t-order");
  private static final CardTypeId ASSET = new CardTypeId("t-asset");

  private static Card ordered(CardFieldValues values) {
    Card plain = coffee();
    return new Card(plain.id(), plain.board(), plain.column(), plain.number(),
        plain.position(), plain.title(), plain.description(),
        Optional.of(ORDER), values, List.of(), Optional.empty(),
        Checklist.none(), plain.assignee(), plain.parent(), plain.blockers(),
        plain.children(), plain.attachments(),
        plain.revision());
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
  void movesTheCountFromThePreviousTypeToTheNewOneWithTheCard() {
    dynamo.acceptsWrites();
    Card asset = coffee().retype(ASSET, CardFieldValues.none(), BY).state();

    Card saved = await(cards.retype(WORKSPACE,
        ordered(CardFieldValues.none()).retype(ASSET, CardFieldValues.none(),
            BY),
        Optional.of(ORDER), MockedDynamo.CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertEquals(Optional.of(ASSET), saved.type());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(stored(asset).get("typeId"),
        actions.get(0).put().item().get("typeId"));
    assertTrue(actions.get(0).put().conditionExpression()
        .contains("= :revision"));
    Update added = actions.get(1).update();
    assertEquals("TYPE#t-asset", added.key().get("sk").s());
    assertEquals("WS#w-1#BOARD#b-1", added.key().get("pk").s());
    assertEquals("ADD #usage :delta", added.updateExpression());
    assertEquals("attribute_exists(pk)", added.conditionExpression());
    assertEquals("1", added.expressionAttributeValues().get(":delta").n());
    Update removed = actions.get(2).update();
    assertEquals("TYPE#t-order", removed.key().get("sk").s());
    assertEquals("-1", removed.expressionAttributeValues().get(":delta").n());
    assertEquals("card.type-changed.v1",
        actions.get(4).put().item().get("type").s());
  }

  @Test
  void writesOnlyTheCardWhenTheTypeStaysTheSame() {
    dynamo.acceptsWrites();
    Card card = ordered(CardFieldValues.none());

    await(cards.retype(WORKSPACE,
        card.retype(ORDER, new CardFieldValues(Map.of("invoice", "NF-1")), BY),
        Optional.of(ORDER), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertNotNull(actions.get(0).put());
    assertEquals("RECEIPT", actions.get(1).put().item().get("sk").s());
  }

  @Test
  void takesOneCardFromTheTypeThatTheCardLeaves() {
    dynamo.acceptsWrites();

    await(cards.retype(WORKSPACE,
        ordered(CardFieldValues.none()).clearType(BY), Optional.of(ORDER),
        MockedDynamo.CONTEXT));

    Update removed = dynamo.transaction().transactItems().get(1).update();
    assertEquals("TYPE#t-order", removed.key().get("sk").s());
    assertEquals("-1", removed.expressionAttributeValues().get(":delta").n());
  }

  @Test
  void refusesTheRetypeWhenTheCardOrTheTypeChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.retype(WORKSPACE,
            coffee().retype(ASSET, CardFieldValues.none(), BY),
            Optional.empty(), MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheRetypeForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class,
        () -> await(cards.retype(WORKSPACE,
            coffee().retype(ASSET, CardFieldValues.none(), BY),
            Optional.empty(), MockedDynamo.CONTEXT)));

    assertSame(busy, kept);
  }

  @Test
  void treatsAMoveDisputedByATransactionInCourseAsStale() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        "TransactionConflict", MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.move(WORKSPACE, toDoing(), MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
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
        extras.addChecklistItem(new ChecklistItemId("i-3"), "Guardar", BY),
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
    Card pending = plain
        .scheduleDue(LocalDate.parse("2026-12-10"), BY).state();

    Map<String, AttributeValue> item = stored(pending);

    assertNull(item.get("dueDone"));
    assertEquals(pending.due(), CARD_ITEMS.mapToItem(item).toCard().due());
  }

  @Test
  void refusesChecklistJsonThatCannotBeRead() {
    assertThrows(IllegalStateException.class,
        () -> ChecklistJson.read("{not json"));
  }

  private static Card parentOf(String id, ChildCounts children) {
    return new Card(new CardId(id), BOARD, TODO, 9, Position.first(),
        "Mudança", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        List.of(), children, 0, SAVED);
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
    assertEquals(10, actions.size());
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
  void movesTheChildWithItsParentAndChecksTheGuards() {
    dynamo.acceptsWrites();
    Card parent = parentOf("card-9", ChildCounts.none().entered(TODO));
    Card blocker = card(new CardId("card-8"), "Caixas", Position.first(), 8);
    CardMove move = toDoing().countedBy(parent, TODO)
        .guardedBy(List.of(blocker));

    await(cards.move(WORKSPACE, move, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(8, actions.size());
    Map<String, AttributeValue> counted = actions.get(3).put().item();
    assertEquals("WS#w-1#CARD#card-9", counted.get("pk").s());
    assertEquals("1", counted.get("children").m().get("c-doing").n());
    ConditionCheck guard = actions.get(4).conditionCheck();
    assertEquals("WS#w-1#CARD#card-8", guard.key().get("pk").s());
    assertEquals("CARD", guard.key().get("sk").s());
    assertEquals("#revision = :revision", guard.conditionExpression());
    assertEquals("2", guard.expressionAttributeValues().get(":revision").n());
  }

  @Test
  void refusesTheMoveWhenAGuardChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE));
    CardMove move = toDoing().guardedBy(
        List.of(card(new CardId("card-8"), "Caixas", Position.first(), 8)));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.move(WORKSPACE, move, MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void reparentsTheCardWithBothParentsInOneTransaction() {
    dynamo.acceptsWrites();
    Card previous = parentOf("card-8", ChildCounts.none());
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = coffee().nestUnder(next, Optional.empty(), BY);

    Card saved = await(cards.reparent(WORKSPACE, nested,
        Optional.of(previous.id()), List.of(previous, next),
        MockedDynamo.CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertEquals(Optional.of(next.id()), saved.parent());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(8, actions.size());
    assertEquals("card-9", actions.get(0).put().item().get("parentId").s());
    assertEquals("WS#w-1#CARD#card-8",
        actions.get(1).put().item().get("pk").s());
    assertEquals("WS#w-1#CARD#card-9",
        actions.get(2).put().item().get("pk").s());
    assertEquals("WS#w-1#CARD#card-8", actions.get(3).delete().key()
        .get("pk").s());
    assertEquals("CHILD#card-1", actions.get(3).delete().key().get("sk").s());
    Map<String, AttributeValue> link = actions.get(4).put().item();
    assertEquals("WS#w-1#CARD#card-9", link.get("pk").s());
    assertEquals("CHILD#card-1", link.get("sk").s());
    assertEquals("card-1", link.get("childId").s());
    assertEquals("card.parent-changed.v1",
        actions.get(6).put().item().get("type").s());
  }

  @Test
  void refusesTheReparentWhenTheCardOrAParentChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE));
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = coffee().nestUnder(next, Optional.empty(), BY);

    BoardError error = assertThrows(BoardError.class, () -> await(cards
        .reparent(WORKSPACE, nested, Optional.empty(), List.of(next),
            MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheReparentForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = coffee().nestUnder(next, Optional.empty(), BY);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(cards
            .reparent(WORKSPACE, nested, Optional.empty(), List.of(next),
                MockedDynamo.CONTEXT)));

    assertSame(busy, kept);
  }

  @Test
  void answersTheCardOfTheSameRequestThatReparentedFirst() {
    Card winner = coffee();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED,
        row(CardItem.class, CardItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = coffee().nestUnder(next, Optional.empty(), BY);

    Card saved = await(cards.reparent(WORKSPACE, nested, Optional.empty(),
        List.of(next), MockedDynamo.CONTEXT));

    assertEquals(winner, saved);
  }
}
