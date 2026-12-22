package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BY;
import static dev.processplatform.board.persistence.CardSamples.DOING;
import static dev.processplatform.board.persistence.CardSamples.SAVED;
import static dev.processplatform.board.persistence.CardSamples.TODO;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.card;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.parentOf;
import static dev.processplatform.board.persistence.CardSamples.toDoing;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.Position;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionCheck;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoCardMovesTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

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
    Uni<Card> moving = cards.move(WORKSPACE, toDoing(), MockedDynamo.CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(moving));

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
}
