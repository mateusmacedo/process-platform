package dev.playground.board.persistence;

import static dev.playground.board.persistence.CardSamples.ASSET;
import static dev.playground.board.persistence.CardSamples.BOARD;
import static dev.playground.board.persistence.CardSamples.BY;
import static dev.playground.board.persistence.CardSamples.ORDER;
import static dev.playground.board.persistence.CardSamples.SAVED;
import static dev.playground.board.persistence.CardSamples.WORKSPACE;
import static dev.playground.board.persistence.CardSamples.card;
import static dev.playground.board.persistence.CardSamples.coffee;
import static dev.playground.board.persistence.CardSamples.ordered;
import static dev.playground.board.persistence.CardSamples.stored;
import static dev.playground.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardTyping;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoCardRetypesTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  @Test
  void movesTheCountFromThePreviousTypeToTheNewOneWithTheCard() {
    dynamo.acceptsWrites();
    Card asset = CardTyping.retype(coffee(), ASSET, CardFieldValues.none(), BY)
        .state();

    Card saved = await(cards.retype(WORKSPACE,
        CardTyping.retype(ordered(CardFieldValues.none()), ASSET,
            CardFieldValues.none(),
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
        CardTyping.retype(card, ORDER,
            new CardFieldValues(Map.of("invoice", "NF-1")), BY),
        Optional.of(ORDER), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertNotNull(actions.get(0).put());
    assertEquals("RECEIPT", actions.get(1).put().item().get("sk").s());
  }

  @Test
  void takesOneCardFromTheTypeThatTheCardLeaves() {
    dynamo.acceptsWrites();

    await(cards.retype(WORKSPACE,
        CardTyping.clearType(ordered(CardFieldValues.none()), BY),
        Optional.of(ORDER),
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
            CardTyping.retype(coffee(), ASSET, CardFieldValues.none(), BY),
            Optional.empty(), MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheRetypeForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);
    Uni<Card> retyping = cards.retype(WORKSPACE,
        CardTyping.retype(coffee(), ASSET, CardFieldValues.none(), BY),
        Optional.empty(),
        MockedDynamo.CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(retyping));

    assertSame(busy, kept);
  }
}
