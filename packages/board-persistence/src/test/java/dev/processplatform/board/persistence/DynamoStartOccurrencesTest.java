package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BOARD;
import static dev.processplatform.board.persistence.CardSamples.DOING;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.column;
import static dev.processplatform.board.persistence.CardSamples.creation;
import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoStartOccurrencesTest {

  private static final String SECRET = "valor-que-ninguem-ve";
  private static final BindingKey KEY = new BindingKey("purchases");
  private static final String PARTITION = "WS#w-1#BOARD#b-1#OCCURRENCES";
  private static final String QUEUED = "WAIT#c-doing#2026-12-05T";
  private static final CommandContext ARRIVAL = new CommandContext(
      Actor.system(), new IdempotencyKey("event-start:1"), "event-start:1",
      "correlation-1", "evt-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoStartOccurrences occurrences = new DynamoStartOccurrences(
      dynamo.client, dynamo.enhanced, MockedDynamo.CONFIG, dynamo.records());

  private static OccurrenceWait waiting(Map<String, Object> values,
      ChainLink chain) {
    RunStartPoint start = RunStartPoint.byEvent("order",
        ProcessStart.Kind.MESSAGE, "def-order", values);
    EventStartRequest request = new EventStartRequest(BOARD, KEY, 2,
        new RunId("run-1"), "Compras: Pedido chegou",
        new EventOccurrence("b-1/purchases/order/1", start));
    return new OccurrenceWait(request, DOING, NOW,
        new Causation("evt-1", "correlation-1"), chain);
  }

  private static OccurrenceWait waiting() {
    return waiting(Map.of("cliente", SECRET), ChainLink.person());
  }

  private static Column fullDoing() {
    return column(DOING, Position.after(Position.first()).orElseThrow(), 1,
        Optional.empty());
  }

  private static StartOccurrences.Refused refused(
      Optional<OccurrenceWait> left) {
    return new StartOccurrences.Refused(BOARD, KEY,
        OccurrenceRefusal.COLUMN_LOCKED, NOW, left);
  }

  private List<TransactWriteItem> written() {
    return dynamo.transaction().transactItems();
  }

  private static Map<String, AttributeValue> item(OccurrenceWait wait) {
    return row(OccurrenceWaitItem.class,
        OccurrenceWaitItem.of(WORKSPACE, wait));
  }

  @Test
  void createsTheCardTheBoardAndTheColumnInOneTransaction() {
    dynamo.acceptsWrites();

    assertTrue(await(
        occurrences.create(creation(), Optional.empty(), ARRIVAL)));

    List<TransactWriteItem> actions = written();
    assertEquals("WS#w-1#CARD#card-1",
        actions.get(0).put().item().get("pk").s());
    Map<String, AttributeValue> receipt = actions.get(3).put().item();
    assertTrue(receipt.get("pk").s().endsWith("#event-start:1"));
    assertEquals("CREATED", receipt.get("outcome").s());
    Map<String, AttributeValue> fact = actions.get(4).put().item();
    assertEquals("card.created.v1", fact.get("type").s());
    assertEquals("evt-1", fact.get("causationId").s());
    assertTrue(actions.stream().noneMatch(action -> action.delete() != null));
  }

  @Test
  void theHistoryNamesNoAutomationForAChainOfEvents() {
    dynamo.acceptsWrites();
    CommandContext chained = new CommandContext(Actor.system(),
        new IdempotencyKey("event-start:1"), "event-start:1",
        "correlation-1", "evt-1", new ChainLink(2, null, null, "evt-1"));

    assertTrue(await(
        occurrences.create(creation(), Optional.empty(), chained)));

    List<TransactWriteItem> actions = written();
    assertEquals("2",
        actions.get(4).put().item().get("chainDepth").n());
    assertTrue(actions.stream().map(TransactWriteItem::put)
        .filter(Objects::nonNull)
        .noneMatch(put -> put.item().containsKey("automationDepth")));
  }

  @Test
  void takesTheOccurrenceOutOfTheQueueWithTheCardItCreates() {
    dynamo.acceptsWrites();

    assertTrue(await(occurrences.create(creation(), Optional.of(waiting()),
        ARRIVAL)));

    TransactWriteItem left = written().get(3);
    assertEquals(PARTITION, left.delete().key().get("pk").s());
    assertTrue(left.delete().key().get("sk").s().startsWith(QUEUED));
    assertEquals("attribute_exists(pk)", left.delete().conditionExpression());
  }

  @Test
  void queuesTheOccurrenceWhileTheColumnIsTheOneRead() {
    dynamo.acceptsWrites();

    assertTrue(await(
        occurrences.hold(WORKSPACE, waiting(), fullDoing(), ARRIVAL)));

    List<TransactWriteItem> actions = written();
    assertEquals(3, actions.size());
    Map<String, AttributeValue> queued = actions.get(0).put().item();
    assertEquals(PARTITION, queued.get("pk").s());
    assertTrue(queued.get("sk").s().startsWith(QUEUED));
    assertEquals("WS#w-1#OCCURRENCEWAITS", queued.get("gsi2pk").s());
    assertTrue(queued.get("gsi2sk").s().startsWith("OCCURRENCE#2026-12-05T"));
    assertEquals("w-1", queued.get("workspaceId").s());
    assertEquals("purchases", queued.get("bindingKey").s());
    assertEquals("attribute_not_exists(pk)",
        actions.get(0).put().conditionExpression());
    assertEquals("COLUMN#c-doing",
        actions.get(1).conditionCheck().key().get("sk").s());
    Map<String, AttributeValue> receipt = actions.get(2).put().item();
    assertEquals("EXECUTED", receipt.get("outcome").s());
    assertFalse(receipt.containsKey("result"));
  }

  @Test
  void countsTheRefusalInTheBinding() {
    dynamo.acceptsWrites();

    assertTrue(await(occurrences.refuse(WORKSPACE, refused(Optional.empty()),
        ARRIVAL)));

    List<TransactWriteItem> actions = written();
    assertEquals(2, actions.size());
    Update counted = actions.get(0).update();
    assertEquals(PARTITION, counted.key().get("pk").s());
    assertEquals("REFUSED#purchases#column_locked",
        counted.key().get("sk").s());
    assertTrue(counted.updateExpression().endsWith("ADD #count :one"));
    Map<String, AttributeValue> values = counted.expressionAttributeValues();
    assertEquals("purchases", values.get(":bindingKey").s());
    assertEquals("column_locked", values.get(":code").s());
    assertEquals(NOW.toString(), values.get(":lastAt").s());
    assertEquals(
        Long.toString(NOW.plus(Duration.ofDays(30)).getEpochSecond()),
        values.get(":expiresAt").n());
    assertFalse(actions.toString().contains(SECRET));
  }

  @Test
  void takesTheRefusedOccurrenceOutOfTheQueue() {
    dynamo.acceptsWrites();

    assertTrue(await(occurrences.refuse(WORKSPACE,
        refused(Optional.of(waiting())), ARRIVAL)));

    assertTrue(written().get(1).delete().key().get("sk").s()
        .startsWith(QUEUED));
  }

  @Test
  void answersThatAnotherWriteAlreadySettledTheOccurrence() {
    dynamo.reads(ReceiptItem.of(WORKSPACE, ARRIVAL, Outcome.EXECUTED,
        null, NOW.plusSeconds(60)));

    dynamo.refusesWrites(canceled(NONE, NONE, CONDITION_FAILED));
    assertFalse(await(
        occurrences.hold(WORKSPACE, waiting(), fullDoing(), ARRIVAL)));

    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));
    assertFalse(await(occurrences.refuse(WORKSPACE, refused(Optional.empty()),
        ARRIVAL)));

    dynamo.refusesWrites(
        canceled(NONE, NONE, NONE, CONDITION_FAILED, NONE, NONE));
    assertFalse(await(
        occurrences.create(creation(), Optional.empty(), ARRIVAL)));
  }

  @Test
  void refusesTheWriteThatReadAnOlderColumnOrQueue() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    assertDisputed(
        occurrences.hold(WORKSPACE, waiting(), fullDoing(), ARRIVAL));

    dynamo.refusesWrites(
        canceled(NONE, NONE, NONE, CONDITION_FAILED, NONE, NONE, NONE));
    assertDisputed(occurrences.create(creation(), Optional.of(waiting()),
        ARRIVAL));

    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    assertDisputed(occurrences.refuse(WORKSPACE,
        refused(Optional.of(waiting())), ARRIVAL));
  }

  private static void assertDisputed(Uni<Boolean> writing) {
    BoardError dispute = assertThrows(BoardError.class,
        () -> await(writing));
    assertEquals(BoardError.Code.PRECONDITION_FAILED, dispute.code());
  }

  @Test
  void readsTheOldestOccurrenceOfTheColumn() {
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(item(waiting()))).build());

    assertEquals(waiting(),
        await(occurrences.oldest(WORKSPACE, BOARD, DOING)));

    QueryRequest query = dynamo.queries().get(0);
    assertEquals(1, query.limit());
    assertTrue(query.consistentRead());
    assertTrue(query.expressionAttributeValues().values().stream()
        .anyMatch(value -> "WAIT#c-doing#".equals(value.s())));
  }

  @Test
  void answersNullWithoutOccurrencesInTheColumn() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    assertNull(await(occurrences.oldest(WORKSPACE, BOARD, DOING)));
  }

  @Test
  void listsTheOccurrencesOfEveryWorkspaceThroughTheBoardsIndex() {
    Map<String, AttributeValue> item = item(waiting());
    when(dynamo.client.scan(any(ScanRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(ScanResponse.builder()
            .items(List.of(item))
            .lastEvaluatedKey(Map.of("pk", item.get("pk"))).build()))
        .thenReturn(CompletableFuture.completedFuture(ScanResponse.builder()
            .items(List.of(item)).lastEvaluatedKey(Map.of()).build()));

    List<StartOccurrences.Queued> all = await(occurrences.all());

    StartOccurrences.Queued queued = new StartOccurrences.Queued(WORKSPACE,
        waiting());
    assertEquals(List.of(queued, queued), all);
    ArgumentCaptor<ScanRequest> sent = ArgumentCaptor
        .forClass(ScanRequest.class);
    verify(dynamo.client, times(2)).scan(sent.capture());
    ScanRequest first = sent.getAllValues().get(0);
    assertEquals("gsi2", first.indexName());
    assertEquals("begins_with(#arrival, :occurrence)",
        first.filterExpression());
    assertEquals("OCCURRENCE#",
        first.expressionAttributeValues().get(":occurrence").s());
    assertEquals(item.get("pk"),
        sent.getAllValues().get(1).exclusiveStartKey().get("pk"));
  }

  @Test
  void dropsTheOccurrenceFromTheQueue() {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class))).thenReturn(
        CompletableFuture
            .completedFuture(DeleteItemResponse.builder().build()));

    await(occurrences.drop(WORKSPACE, waiting()));

    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(dynamo.client).deleteItem(sent.capture());
    assertEquals(PARTITION, sent.getValue().key().get("pk").s());
    assertTrue(sent.getValue().key().get("sk").s().startsWith(QUEUED));
  }

  private static Map<String, AttributeValue> shownWait(String binding) {
    return Map.of("sk", AttributeValue.fromS(QUEUED + "#1"), "bindingKey",
        AttributeValue.fromS(binding));
  }

  private static Map<String, AttributeValue> shownRefusal(String binding,
      String code, int count) {
    return Map.of("sk",
        AttributeValue.fromS("REFUSED#" + binding + "#" + code),
        "bindingKey", AttributeValue.fromS(binding), "code",
        AttributeValue.fromS(code), "count",
        AttributeValue.fromN(Integer.toString(count)), "lastAt",
        AttributeValue.fromS(NOW.toString()));
  }

  @Test
  void countsTheOccurrencesOfEachBindingOfTheBoard() {
    dynamo.queryPages(
        QueryResponse.builder()
            .items(List.of(shownRefusal("purchases", "column_locked", 3),
                shownWait("purchases")))
            .lastEvaluatedKey(Map.of("sk", AttributeValue.fromS("x")))
            .build(),
        QueryResponse.builder()
            .items(List.of(shownWait("purchases"), shownWait("payments")))
            .lastEvaluatedKey(Map.of()).build());

    Map<BindingKey, BindingOccurrences> shown = await(
        occurrences.of(WORKSPACE, BOARD));

    assertEquals(Map.of(KEY,
        new BindingOccurrences(2, List
            .of(new BindingOccurrences.Refused("column_locked", 3, NOW))),
        new BindingKey("payments"), new BindingOccurrences(1, List.of())),
        shown);
  }

  @Test
  void neverReadsTheEventToCountTheOccurrences() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    assertTrue(await(occurrences.of(WORKSPACE, BOARD)).isEmpty());

    QueryRequest query = dynamo.queries().get(0);
    assertEquals("#sk, #bindingKey, #code, #count, #lastAt",
        query.projectionExpression());
    assertFalse(query.expressionAttributeNames().containsValue("wait"));
  }

  @Test
  void keepsTheRequestAndTheChainInTheQueue() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("cliente", SECRET);
    values.put("total", new BigDecimal("1890.505"));
    values.put("urgente", true);
    values.put("cupom", null);
    values.put("itens",
        Arrays.asList(Map.of("quantidade", 3), null, "avulso"));
    OccurrenceWait wait = waiting(values,
        new ChainLink(2, "auto-1", null, "evt-0"));

    assertEquals(wait, OccurrenceWaitItem.of(WORKSPACE, wait).toWait());
  }

  @Test
  void neverQuotesTheEventInTheFailureOfAnItemOutsideJson() {
    OccurrenceWaitItem broken = OccurrenceWaitItem.of(WORKSPACE, waiting());
    broken.setWait("{\"title\":" + SECRET);
    OccurrenceWaitItem empty = OccurrenceWaitItem.of(WORKSPACE, waiting());
    empty.setWait(null);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        broken::toWait);

    assertFalse(failure.getMessage().contains(SECRET));
    assertNull(failure.getCause());
    assertThrows(IllegalStateException.class, empty::toWait);
  }

  @Test
  void checksTheMarkOfTheWorkspaceWhenItCreatesTheOccurrenceCard() {
    dynamo.acceptsWrites();

    await(occurrences.create(creation(), Optional.empty(), ARRIVAL));

    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo.client).transactWriteItems(sent.capture());
    assertTrue(
        MockedDynamo.markCheckOf(sent.getValue().transactItems()) >= 0);
  }

  @Test
  void createsNoOccurrenceCardForAWorkspaceMarkedBeforeTheWrite() {
    dynamo.answersTheMarkCheck("ConditionalCheckFailed", 1);

    Uni<Boolean> creating = occurrences.create(creation(), Optional.empty(),
        ARRIVAL);

    BoardError error = assertThrows(BoardError.class, () -> await(creating));

    assertEquals(BoardError.Code.WORKSPACE_DELETED, error.code());
    dynamo.sent(1);
  }

  @Test
  void repeatsTheOccurrenceCardCreationThatDisputedTheMark() {
    dynamo.answersTheMarkCheck("TransactionConflict", 2);

    boolean created = await(
        occurrences.create(creation(), Optional.empty(), ARRIVAL));

    assertTrue(created);
    dynamo.sent(3);
  }

  @Test
  void givesUpTheOccurrenceCardCreationAfterThreeRepetitions() {
    dynamo.answersTheMarkCheck("TransactionConflict", Integer.MAX_VALUE);

    Uni<Boolean> creating = occurrences.create(creation(), Optional.empty(),
        ARRIVAL);

    assertThrows(RuntimeException.class, () -> await(creating));

    dynamo.sent(4);
  }
}
