package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.COFFEE;
import static dev.processplatform.board.persistence.CardSamples.EVERY_CARD;
import static dev.processplatform.board.persistence.CardSamples.IN_TODO;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.card;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.lastKey;
import static dev.processplatform.board.persistence.CardSamples.listing;
import static dev.processplatform.board.persistence.CardSamples.page;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.port.out.Cards;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoCardListsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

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
    QueryResponse[] pages = new QueryResponse[CardReads.MAX_READS];
    for (int read = 0; read < pages.length; read++) {
      pages[read] = page(List.of(coffee()), lastKey(coffee()));
    }
    dynamo.queryPages(pages);
    CardSearch nothing = CardSearch.of("boleto", CodePrefix.standard());

    Cards.Results found = await(
        cards.list(WORKSPACE, listing(nothing, null, 20)));

    assertEquals(List.of(), found.cards());
    assertNotNull(found.nextCursor());
    assertEquals(CardReads.MAX_READS, dynamo.queries().size());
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
}
