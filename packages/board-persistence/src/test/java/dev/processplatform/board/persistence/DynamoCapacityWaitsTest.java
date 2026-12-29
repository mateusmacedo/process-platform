package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BOARD;
import static dev.processplatform.board.persistence.CardSamples.BY;
import static dev.processplatform.board.persistence.CardSamples.DOING;
import static dev.processplatform.board.persistence.CardSamples.SAVED;
import static dev.processplatform.board.persistence.CardSamples.TODO;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.column;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.Slot;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoCapacityWaitsTest {

  private static final CardMilestones.Target TARGET = new CardMilestones.Target(
      new RunId("run-1"), "Em análise", DOING);
  private static final CommandContext ADMISSION = new CommandContext(
      Actor.system(), new IdempotencyKey("capacity-admission:card-1:1"),
      "capacity-admission:card-1:1", "correlation-run", "evt-1");
  private static final CardMilestones.Request SECOND = new CardMilestones.Request(
      "Conferido", new IdempotencyKey("evt-2"), "correlation-branch");
  private static final String ANSWER = "card.milestone-applied.v1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCapacityWaits waits = new DynamoCapacityWaits(
      dynamo.client, dynamo.enhanced, MockedDynamo.CONFIG, dynamo.records());

  private static Change<Card> started(Card card) {
    return CardCapacityWaits.start(card, TARGET, new IdempotencyKey("evt-1"),
        "correlation-run", Duration.ofHours(24), BY);
  }

  private static Card waiting() {
    return started(coffee()).state();
  }

  private static Card joined() {
    return CardCapacityWaits.join(waiting(), SECOND, BY).state();
  }

  private static CapacityWait waitOf(Card card) {
    return card.capacityWait().orElseThrow();
  }

  private static Column fullDoing() {
    return column(DOING, Position.after(Position.first()).orElseThrow(), 1,
        Optional.empty());
  }

  @Test
  void savesTheWaitingCardAndPutsTheWaitInTheQueueOfTheColumn() {
    dynamo.acceptsWrites();

    Card saved = await(waits.save(WORKSPACE, started(coffee()),
        Optional.empty(), Optional.of(fullDoing()), MockedDynamo.CONTEXT));

    assertEquals(waitOf(waiting()), waitOf(saved));
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(6, actions.size());
    assertTrue(actions.get(0).put().item().get("capacityWait").s()
        .contains("\"state\":\"waiting\""));
    assertEquals("COLUMN#c-doing",
        actions.get(1).conditionCheck().key().get("sk").s());
    Map<String, AttributeValue> queued = actions.get(2).put().item();
    assertEquals("WS#w-1#BOARD#b-1", queued.get("pk").s());
    assertTrue(queued.get("sk").s().startsWith("WAIT#c-doing#2026-12-05T"));
    assertEquals("WS#w-1#CAPACITYWAITS", queued.get("gsi2pk").s());
    assertTrue(queued.get("gsi2sk").s().startsWith("WAIT#"));
    assertEquals("attribute_not_exists(pk)",
        actions.get(2).put().conditionExpression());
  }

  @Test
  void movesTheAdmittedCardAndTakesTheWaitOutOfTheQueue() {
    dynamo.acceptsWrites();
    Card waiting = waiting();
    Column todo = column(TODO, Position.first(), 1,
        Optional.of(Position.first()));
    CardMove admitted = CardMove
        .of(waiting, todo, Slot.atEnd(doingWithRoom()), BY)
        .andThen(card -> CardCapacityWaits.end(card,
            CardCapacityWaits.ADMITTED, BY));

    Card moved = await(
        waits.move(WORKSPACE, admitted, waiting.capacityWait(), ADMISSION));

    assertEquals(DOING, moved.column());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    TransactWriteItem dequeued = actions.get(3);
    assertTrue(
        dequeued.delete().key().get("sk").s().startsWith("WAIT#c-doing#"));
    assertEquals("attribute_exists(pk)",
        dequeued.delete().conditionExpression());
    assertEquals("evt-1", actions.get(5).put().item().get("causationId").s());
  }

  private static Column doingWithRoom() {
    return column(DOING, Position.after(Position.first()).orElseThrow(), 0,
        Optional.empty());
  }

  @Test
  void leavesTheQueueAloneWhenTheWaitDoesNotChange() {
    dynamo.acceptsWrites();
    Card waiting = waiting();

    await(waits.save(WORKSPACE, waiting.retitle("Comprar chá", BY),
        waiting.capacityWait(), Optional.empty(), MockedDynamo.CONTEXT));

    assertEquals(4, dynamo.transaction().transactItems().size());
  }

  @Test
  void rewritesTheQueueItemInPlaceWhenARequestJoinsTheWait() {
    dynamo.acceptsWrites();
    Card waiting = waiting();

    await(waits.save(WORKSPACE, CardCapacityWaits.join(waiting, SECOND, BY),
        waiting.capacityWait(), Optional.empty(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(5, actions.size());
    TransactWriteItem rewritten = actions.get(1);
    assertTrue(rewritten.put().item().get("sk").s()
        .startsWith("WAIT#c-doing#"));
    assertEquals("attribute_exists(pk)",
        rewritten.put().conditionExpression());
    assertTrue(rewritten.put().item().get("wait").s()
        .contains("\"joined\":[{\"milestone\":\"Conferido\""));
    assertTrue(actions.stream().noneMatch(action -> action.delete() != null));
  }

  @Test
  void writesEachAnswerWithTheCauseAndCorrelationOfItsOwnRequest() {
    dynamo.acceptsWrites();
    Card joined = joined();

    await(waits.save(WORKSPACE, CardCapacityWaits.supersede(joined, BY),
        joined.capacityWait(), Optional.empty(), MockedDynamo.CONTEXT));

    List<String> answers = new ArrayList<>();
    List<String> others = new ArrayList<>();
    for (TransactWriteItem action : dynamo.transaction().transactItems()) {
      Map<String, AttributeValue> item = action.put() == null
          ? Map.of()
          : action.put().item();
      if (!item.containsKey("causationId")) {
        continue;
      }
      String cause = item.get("causationId").s() + "/"
          + item.get("correlationId").s();
      if (ANSWER.equals(item.get("type").s())) {
        answers.add(cause);
      } else {
        others.add(cause);
      }
    }
    assertEquals(List.of("evt-1/correlation-run", "evt-1/correlation-run",
        "evt-2/correlation-branch", "evt-2/correlation-branch"), answers);
    assertEquals(List.of("key-1/req-1", "key-1/req-1"), others);
  }

  @Test
  void takesTheExpiredWaitOutOfTheQueueWithoutPuttingItBack() {
    dynamo.acceptsWrites();
    Card waiting = waiting();

    await(waits.save(WORKSPACE, CardCapacityWaits.expire(waiting, BY),
        waiting.capacityWait(), Optional.empty(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertNotNull(actions.get(1).delete());
    assertEquals(5, actions.size());
  }

  @Test
  void refusesAsStaleWhenTheQueueChangedSinceTheRead() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError refusal = assertFails(waits.save(WORKSPACE, started(coffee()),
        Optional.empty(), Optional.empty(), MockedDynamo.CONTEXT));

    assertEquals(BoardError.Code.PRECONDITION_FAILED, refusal.code());
  }

  @Test
  void answersWithTheReceiptOfTheSameRequest() {
    Card saved = waiting();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE,
        MockedDynamo.NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED,
        CardActions.image(WORKSPACE, saved, SAVED.next()),
        MockedDynamo.NOW.plusSeconds(60)));

    Card replayed = await(waits.save(WORKSPACE, started(coffee()),
        Optional.empty(), Optional.empty(), MockedDynamo.CONTEXT));

    assertEquals(waitOf(saved), waitOf(replayed));
  }

  @Test
  void readsTheOldestWaitOfTheColumnWithAStrongRead() {
    CapacityWait wait = waitOf(waiting());
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(row(WaitItem.class,
            WaitItem.of(WORKSPACE, BOARD, wait))))
        .build());

    CapacityWait oldest = await(waits.oldest(WORKSPACE, BOARD, DOING));

    assertEquals(wait, oldest);
    QueryRequest query = dynamo.queries().get(0);
    assertTrue(query.consistentRead());
    assertEquals(1, query.limit());
    assertTrue(query.keyConditionExpression().contains("begins_with"));
    assertTrue(query.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("WAIT#c-doing#")));
  }

  @Test
  void readsNothingFromAnEmptyQueue() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    assertNull(await(waits.oldest(WORKSPACE, BOARD, DOING)));
  }

  @Test
  void listsTheWaitsOfEveryWorkspaceThroughTheBoardsIndex() {
    CapacityWait wait = waitOf(waiting());
    Map<String, AttributeValue> item = row(WaitItem.class,
        WaitItem.of(WORKSPACE, BOARD, wait));
    when(client().scan(any(ScanRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(ScanResponse.builder()
            .items(List.of(item)).lastEvaluatedKey(Map.of("pk", item.get("pk")))
            .build()))
        .thenReturn(CompletableFuture.completedFuture(
            ScanResponse.builder().items(List.of(item, item)).build()));

    List<CapacityWaits.Queued> all = await(waits.all());

    CapacityWaits.Queued queued = new CapacityWaits.Queued(WORKSPACE, BOARD,
        wait);
    assertEquals(List.of(queued, queued, queued), all);
    ArgumentCaptor<ScanRequest> sent = ArgumentCaptor
        .forClass(ScanRequest.class);
    verify(client(), times(2)).scan(sent.capture());
    assertEquals("gsi2", sent.getAllValues().get(0).indexName());
    assertEquals("begins_with(#arrival, :wait)",
        sent.getAllValues().get(0).filterExpression());
    assertEquals(item.get("pk"),
        sent.getAllValues().get(1).exclusiveStartKey().get("pk"));
  }

  @Test
  void stopsListingAtTheLastPage() {
    when(client().scan(any(ScanRequest.class))).thenReturn(
        CompletableFuture.completedFuture(ScanResponse.builder()
            .items(List.of()).lastEvaluatedKey(Map.of()).build()));

    assertTrue(await(waits.all()).isEmpty());
  }

  @Test
  void dropsTheWaitFromTheQueue() {
    CapacityWait wait = waitOf(waiting());
    when(client().deleteItem(any(DeleteItemRequest.class))).thenReturn(
        CompletableFuture
            .completedFuture(DeleteItemResponse.builder().build()));

    await(waits.drop(WORKSPACE, BOARD, wait));

    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(client()).deleteItem(sent.capture());
    assertEquals("WS#w-1#BOARD#b-1", sent.getValue().key().get("pk").s());
    assertTrue(sent.getValue().key().get("sk").s().startsWith("WAIT#c-doing#"));
  }

  @Test
  void keepsTheWaitInTheItemOfTheCard() {
    Card waiting = waiting();

    Card read = CardSamples.CARD_ITEMS
        .mapToItem(CardSamples.stored(waiting)).toCard();

    assertEquals(waiting.capacityWait(), read.capacityWait());
  }

  @Test
  void keepsTheJoinedRequestsInTheItemOfTheCardAndOfTheQueue() {
    Card joined = joined();

    Card read = CardSamples.CARD_ITEMS
        .mapToItem(CardSamples.stored(joined)).toCard();

    assertEquals(joined.capacityWait(), read.capacityWait());
    assertEquals(waitOf(joined),
        WaitItem.of(WORKSPACE, BOARD, waitOf(joined)).toWait());
  }

  @Test
  void readsTheWaitStoredBeforeTheJoinedRequests() {
    CardItem stored = CardItem.of(WORKSPACE, waiting(), SAVED);
    assertFalse(stored.getCapacityWait().contains("joined"));

    assertEquals(waitOf(waiting()),
        stored.toCard().capacityWait().orElseThrow());
  }

  @Test
  void refusesAWaitStoredOutsideJsonOrWithAnUnknownState() {
    CardItem broken = CardItem.of(WORKSPACE, waiting(), SAVED);
    broken.setCapacityWait("{");
    CardItem unknown = CardItem.of(WORKSPACE, waiting(), SAVED);
    unknown.setCapacityWait(
        unknown.getCapacityWait().replace("\"waiting\"", "\"lost\""));
    WaitItem empty = WaitItem.of(WORKSPACE, BOARD, waitOf(waiting()));
    empty.setWait(null);

    assertThrows(IllegalStateException.class, broken::toCard);
    assertThrows(IllegalStateException.class, unknown::toCard);
    assertThrows(IllegalStateException.class, empty::toWait);
  }

  private DynamoDbAsyncClient client() {
    return dynamo.client;
  }
}
