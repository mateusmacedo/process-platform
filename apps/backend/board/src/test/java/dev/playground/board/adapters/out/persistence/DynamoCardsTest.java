package dev.playground.board.adapters.out.persistence;

import static dev.playground.board.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.board.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardSearch;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.PersonId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoCardsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final CardId COFFEE = new CardId("card-1");
  private static final String IN_TODO = "WS#w-1#BOARD#b-1#COLUMN#c-todo";
  private static final Revision SAVED = new Revision(2);
  private static final CardSearch EVERY_CARD = CardSearch.of(null,
      CodePrefix.standard());

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      dynamo.client, MockedDynamo.CONFIG);

  private static Card card(CardId id, String title, Position position,
      long number) {
    return new Card(id, BOARD, TODO, number, position, title, "",
        Optional.empty(), Optional.empty(), Optional.empty(), SAVED);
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
        CodePrefix.standard(), BoardRules.none(), Optional.empty(), 8, 7,
        new Revision(5));
    Column column = new Column(TODO, BOARD, "A fazer", Position.first(),
        Optional.empty(), false, false, 1, Optional.of(Position.first()),
        SAVED);
    Card fresh = Card.create(COFFEE, BOARD, TODO, 7, Position.first(),
        "Comprar café");
    return new Cards.NewCard(counted, column, fresh);
  }

  private void acceptsPuts() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
  }

  private PutItemRequest put() {
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    return sent.getValue();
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
        Optional.of(new PersonId("p-ana")), Optional.of(new CardId("card-0")),
        SAVED);

    dynamo.reads(stored(full));

    assertEquals(full, await(cards.find(WORKSPACE, COFFEE)));
    assertEquals("Do mês", stored(full).get("description").s());
    assertFalse(stored(coffee()).containsKey("description"));
    assertFalse(stored(coffee()).containsKey("parentId"));
  }

  @Test
  void createsTheCardTheBoardAndTheColumnInOneTransaction() {
    dynamo.acceptsWrites();

    Card created = await(cards.create(creation()));

    assertEquals(new Revision(1), created.revision());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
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

    await(cards.create(creation()));

    Update board = dynamo.transaction().transactItems().get(1).update();
    assertEquals("WS#w-1#BOARD#b-1", board.key().get("pk").s());
    assertEquals("SET #nextNumber = :next ADD #cardCount :one",
        board.updateExpression());
    assertEquals("#nextNumber = :number", board.conditionExpression());
    assertEquals("7", board.expressionAttributeValues().get(":number").n());
    assertEquals("8", board.expressionAttributeValues().get(":next").n());
    assertFalse(board.expressionAttributeNames().containsValue("revision"));
  }

  @Test
  void writesTheWholeColumnOverTheRevisionRead() {
    dynamo.acceptsWrites();

    await(cards.create(creation()));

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
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.create(creation())));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void savesTheWholeCardOverTheRevisionRead() {
    acceptsPuts();

    Card saved = await(
        cards.save(WORKSPACE, coffee().retitled("Comprar chá")));

    assertEquals(SAVED.next(), saved.revision());
    Map<String, AttributeValue> item = put().item();
    assertEquals("Comprar chá", item.get("title").s());
    assertEquals("3", item.get("revision").n());
    assertTrue(put().conditionExpression().contains("= :revision"));
  }

  @Test
  void refusesASaveOverAStaleRevision() {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("stale")
                .build()));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.save(WORKSPACE, coffee())));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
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
}
