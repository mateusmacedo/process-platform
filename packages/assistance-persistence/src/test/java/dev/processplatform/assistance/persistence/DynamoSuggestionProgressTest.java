package dev.processplatform.assistance.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.HashMap;
import java.util.ArrayList;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.ExtHandler;
import java.util.logging.Logger;
import java.util.logging.Handler;
import java.util.concurrent.CompletableFuture;
import static org.mockito.Mockito.when;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static dev.processplatform.assistance.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.assistance.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.assistance.persistence.MockedDynamo.NONE;
import static dev.processplatform.assistance.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.support.MovingClock;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.Update;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoSuggestionProgressTest {

  private static final Instant LEASE_END = Scenario.NOW.plusSeconds(55);
  private static final Instant NEXT_LEASE_END = Scenario.NOW.plusSeconds(90);
  private static final Suggestion ATTEMPTED = new Scenario().pending()
      .attempted(LEASE_END);
  private static final String SORT = "SUGGESTION#" + ATTEMPTED.id().value();

  private final MockedDynamo dynamo = new MockedDynamo();
  private final SuggestionProgress progress = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));
  private final DynamoSuggestions suggestions = (DynamoSuggestions) progress;

  @Test
  void writesEachPartAsItsOwnItemThatMustNotExist() {
    dynamo.transactionsCanceled();

    assertTrue(append(SampleParts.understanding(1)));

    Put part = lastPart();
    assertEquals("WS#w-1", part.item().get("pk").s());
    assertTrue(part.item().get("sk").s().startsWith(SORT + "#PART#"));
    assertTrue(part.conditionExpression().contains("attribute_not_exists"));
  }

  @Test
  void writesThePartOnlyWhileTheAttemptHoldsTheSuggestionAndRenewsTheLease() {
    dynamo.transactionsCanceled();

    append(SampleParts.understanding(1));

    Update suggestion = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::update).filter(update -> update != null)
        .findFirst().orElseThrow();
    assertEquals(SORT, suggestion.key().get("sk").s());
    assertEquals("#status = :pending AND #attempts = :attempt "
        + "AND attribute_not_exists(#stop)", suggestion.conditionExpression());
    assertHoldsTheAttempt(suggestion.expressionAttributeValues(),
        LEASE_END.plusSeconds(35));
  }

  @Test
  void movesTheSuggestionForwardInTheIndexWithEachPart() {
    dynamo.transactionsCanceled();

    append(SampleParts.understanding(1));

    Update suggestion = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::update).filter(update -> update != null)
        .findFirst().orElseThrow();
    Map<String, AttributeValue> changed = TableExpressions.applied(suggestion,
        Map.of("revision", AssistanceTable.number(1)));
    assertEquals("2", changed.get("revision").n());
    assertEquals(AssistanceTable.changeSort(Scenario.NOW,
        ATTEMPTED.id().value()), changed.get("gsi1sk").s());
  }

  @Test
  void keepsThePartsInTheOrderOfTheSequence() {
    dynamo.transactionsCanceled();

    append(SampleParts.understanding(2));
    String second = lastPart().item().get("sk").s();
    append(SampleParts.understanding(10));
    String tenth = lastPart().item().get("sk").s();

    assertTrue(second.compareTo(tenth) < 0, second + " " + tenth);
  }

  @Test
  void doesNotWriteTheSamePartTwice() {
    dynamo.transactionsCanceled();
    append(SampleParts.understanding(1));
    String first = lastPart().item().get("sk").s();

    dynamo.transactionsCanceled(canceled(CONDITION_FAILED, NONE));

    assertFalse(append(SampleParts.understanding(1)));
    assertEquals(first, lastPart().item().get("sk").s());
    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1})
  void writesNothingForWhoeverLostTheLease(int refused) {
    String[] codes = {NONE, NONE};
    codes[refused] = CONDITION_FAILED;
    dynamo.transactionsCanceled(canceled(codes));

    assertFalse(append(SampleParts.understanding(1)));
    verify(dynamo.client)
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void triesThePartAgainWhenAnotherWriteTouchesTheSuggestion() {
    dynamo.transactionsCanceled(canceled(NONE, CONFLICT));

    assertTrue(append(SampleParts.understanding(1)));

    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void keepsThePartAsLongAsTheSuggestion() {
    dynamo.transactionsCanceled();

    append(SampleParts.understanding(1));

    assertEquals(
        ATTEMPTED.expiresAt().plus(Duration.ofDays(1)).getEpochSecond(),
        Long.parseLong(lastPart().item().get("expiresAt").n()));
  }

  @Test
  void readsBackEveryKindOfPartAcrossThePagesOfTheTable() {
    List<SuggestionPart> written = SampleParts.oneOfEachKind();
    List<Map<String, AttributeValue>> items = stored(written);
    Map<String, AttributeValue> lastOfFirstPage = Map.of("pk",
        items.get(2).get("pk"), "sk", items.get(2).get("sk"));
    dynamo.pages(
        QueryResponse.builder().items(items.subList(0, 3))
            .lastEvaluatedKey(lastOfFirstPage).build(),
        QueryResponse.builder().items(items.subList(3, 6)).build());

    assertEquals(written, awaitResult(
        progress.parts(Scenario.WORKSPACE, ATTEMPTED.id())));

    List<QueryRequest> queries = dynamo.queries();
    assertEquals(2, queries.size());
    assertEquals(lastOfFirstPage, queries.get(1).exclusiveStartKey());
    assertTrue(queries.get(0).consistentRead());
    assertTrue(queries.get(0).expressionAttributeValues().values().stream()
        .anyMatch(value -> (SORT + "#PART#").equals(value.s())));
  }

  @Test
  void findsNoPartBeforeTheFirst() {
    dynamo.pages(QueryResponse.builder().build());

    assertEquals(List.of(), awaitResult(
        progress.parts(Scenario.WORKSPACE, ATTEMPTED.id())));
  }

  @Test
  void renewsTheLeaseOfTheAttemptThatStillHoldsIt() {
    dynamo.writes();

    assertTrue(awaitResult(progress.renew(ATTEMPTED, NEXT_LEASE_END)));

    UpdateItemRequest update = dynamo.update();
    assertEquals(SORT, update.key().get("sk").s());
    assertTrue(update.conditionExpression() != null);
    assertHoldsTheAttempt(update.expressionAttributeValues(), NEXT_LEASE_END);
  }

  @Test
  void renewsOnlyThePendingSuggestionOfThisAttempt() {
    dynamo.writes();

    awaitResult(suggestions.renew(ATTEMPTED, LEASE_END));

    assertEquals("#status = :pending AND #attempts = :attempt",
        dynamo.update().conditionExpression());
  }

  @Test
  void showsNoPartWhoseRetentionHasPassed() {
    Map<String, AttributeValue> old = new HashMap<>(
        PartItems.of(ATTEMPTED, SampleParts.understanding(1)));
    old.put(AssistanceTable.TTL, AssistanceTable.number(1));
    dynamo.pages(QueryResponse.builder().items(List.of(old)).build());

    List<SuggestionPart> read = awaitResult(
        suggestions.partsAfter(Scenario.WORKSPACE, ATTEMPTED.id(), 0));

    assertEquals(List.of(), read);
  }

  @Test
  void deletesEveryPartOfTheDiscardedSuggestion() {
    dynamo.pages(QueryResponse.builder()
        .items(PartItems.of(ATTEMPTED, SampleParts.understanding(1)),
            PartItems.of(ATTEMPTED, SampleParts.understanding(2)))
        .build());
    dynamo.deletes();

    awaitResult(
        suggestions.discardParts(Scenario.WORKSPACE, ATTEMPTED.id()));

    assertEquals(
        List.of(AssistanceTable.partSort(ATTEMPTED.id(), 1),
            AssistanceTable.partSort(ATTEMPTED.id(), 2)),
        dynamo.deleted().stream().map(request -> request.key().get("sk").s())
            .toList());
  }

  @Test
  void leavesToTheValidityThePartItCouldNotDelete() {
    dynamo.pages(QueryResponse.builder()
        .items(List.of(
            PartItems.of(ATTEMPTED, SampleParts.understanding(1))))
        .build());
    dynamo.refusesDeletes();

    List<String> warned = warnedWhile(() -> assertNull(awaitResult(
        suggestions.discardParts(Scenario.WORKSPACE, ATTEMPTED.id()))));

    assertEquals(List.of("WARN suggestion_parts_not_discarded workspaceId=w-1 "
        + "suggestionId=" + ATTEMPTED.id().value()), warned);
  }

  @Test
  void doesNotRenewForWhoeverLostTheLease() {
    dynamo.refusesTheCondition();

    assertFalse(awaitResult(progress.renew(ATTEMPTED, NEXT_LEASE_END)));
  }

  @Test
  void saysThatThePendingSuggestionIsRunning() {
    dynamo.item(SuggestionItems.of(ATTEMPTED));

    assertEquals(SuggestionControl.RUNNING, control());
    assertTrue(dynamo.read().consistentRead());
  }

  @ParameterizedTest
  @ValueSource(strings = {"ready", "failed", "cancelled"})
  void saysThatNothingElseIsWrittenAfterTheOutcome(String status) {
    Map<String, AttributeValue> item = SuggestionItems.of(ATTEMPTED);
    item.put(SuggestionItems.STATUS, AssistanceTable.text(status));
    dynamo.item(item);

    assertEquals(SuggestionControl.ENDED, control());
  }

  @Test
  void keepsGoingWhenTheStopRequestCannotBeRead() {
    dynamo.refusesReads();

    List<String> warned = warnedWhile(
        () -> assertEquals(SuggestionControl.RUNNING, control()));

    assertEquals(List.of("WARN suggestion_control_not_read workspaceId=w-1 "
        + "suggestionId=" + ATTEMPTED.id().value()), warned);
  }

  @Test
  void saysThatASuggestionThatIsGoneHasEnded() {
    dynamo.noItem();

    assertEquals(SuggestionControl.ENDED, control());
  }

  private SuggestionControl control() {
    return awaitResult(
        progress.control(Scenario.WORKSPACE, ATTEMPTED.id()));
  }

  private boolean append(SuggestionPart part) {
    return awaitResult(
        progress.append(ATTEMPTED, part, LEASE_END.plusSeconds(35)));
  }

  private List<Map<String, AttributeValue>> stored(List<SuggestionPart> parts) {
    dynamo.transactionsCanceled();
    parts.forEach(this::append);
    ArgumentCaptor<TransactWriteItemsRequest> requests = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo.client, times(parts.size()))
        .transactWriteItems(requests.capture());
    return requests.getAllValues().stream()
        .map(request -> partOf(request).item()).toList();
  }

  private Put lastPart() {
    return partOf(dynamo.transaction());
  }

  private static Put partOf(TransactWriteItemsRequest request) {
    return request.transactItems().stream().map(TransactWriteItem::put)
        .filter(put -> put != null).findFirst().orElseThrow();
  }

  private static void assertHoldsTheAttempt(Map<String, AttributeValue> values,
      Instant leaseEnd) {
    assertTrue(values.containsValue(AssistanceTable.text("pending")));
    assertTrue(values.containsValue(
        AssistanceTable.number(ATTEMPTED.attempts())));
    assertTrue(values.containsValue(AssistanceTable.instant(leaseEnd)));
  }

  @Test
  void showsTheAssemblingWithoutAReadingToolWithEachPart() {
    dynamo.transactionsCanceled();

    append(SampleParts.understanding(1));

    Update suggestion = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::update).filter(update -> update != null)
        .findFirst().orElseThrow();
    Map<String, AttributeValue> changed = TableExpressions.applied(suggestion,
        Map.of("revision", AssistanceTable.number(2), "stageTool",
            AssistanceTable.text("read_step")));
    assertEquals("assembling", changed.get("stage").s());
    assertFalse(changed.containsKey("stageTool"));
  }

  @Test
  void announcesTheConsultedToolOnlyForTheAttemptThatHoldsTheSuggestion() {
    dynamo.writes();

    assertTrue(awaitResult(progress.enter(ATTEMPTED,
        SuggestionStage.CONSULTING, "read_step")));

    UpdateItemRequest update = dynamo.update();
    Map<String, AttributeValue> changed = TableExpressions.applied(
        asUpdate(update), Map.of("revision", AssistanceTable.number(2)));
    assertEquals("consulting", changed.get("stage").s());
    assertEquals("read_step", changed.get("stageTool").s());
    assertEquals("3", changed.get("revision").n());
    assertEquals(AssistanceTable.changeSort(Scenario.NOW,
        ATTEMPTED.id().value()), changed.get("gsi1sk").s());
    assertEquals("#status = :pending AND #attempts = :attempt",
        update.conditionExpression());
    assertEquals("1", changed.get("reads").n());
    assertEquals("1",
        update.expressionAttributeValues().get(":attempt").n());
  }

  @Test
  void announcesTheCheckingRemovingTheToolOnlyWhenTheStageChanges() {
    dynamo.writes();

    awaitResult(
        progress.enter(ATTEMPTED, SuggestionStage.CHECKING, null));

    UpdateItemRequest update = dynamo.update();
    Map<String, AttributeValue> changed = TableExpressions.applied(
        asUpdate(update), Map.of("stageTool",
            AssistanceTable.text("read_step")));
    assertEquals("checking", changed.get("stage").s());
    assertFalse(changed.containsKey("stageTool"));
    assertTrue(update.conditionExpression()
        .contains("(attribute_not_exists(#stage) OR #stage <> :stage)"));
  }

  @Test
  void saysNothingChangedWhenTheStageWasAlreadyThatOne() {
    dynamo.refusesTheCondition();

    assertFalse(awaitResult(
        progress.enter(ATTEMPTED, SuggestionStage.CHECKING, null)));
  }

  @Test
  void keepsAnsweringAndWarnsWhenTheStageCannotBeWritten() {
    when(dynamo.client.updateItem(any(UpdateItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("fora")));
    List<String> warned = warnedWhile(() -> assertFalse(awaitResult(
        progress.enter(ATTEMPTED, SuggestionStage.CHECKING, null))));

    assertEquals(List.of("WARN suggestion_stage_not_written workspaceId=w-1 "
        + "suggestionId=" + ATTEMPTED.id().value() + " stage=checking"),
        warned);
  }

  private static List<String> warnedWhile(Runnable action) {
    List<String> warned = new ArrayList<>();
    Handler capture = new ExtHandler() {
      @Override
      protected void doPublish(ExtLogRecord line) {
        warned
            .add(line.getLevel().getName() + " " + line.getFormattedMessage());
      }
    };
    Logger logger = Logger.getLogger(DynamoSuggestions.class.getName());
    logger.addHandler(capture);

    action.run();

    logger.removeHandler(capture);
    return warned;
  }

  private static Update asUpdate(UpdateItemRequest update) {
    return Update.builder().tableName(update.tableName()).key(update.key())
        .updateExpression(update.updateExpression())
        .expressionAttributeNames(update.expressionAttributeNames())
        .expressionAttributeValues(update.expressionAttributeValues()).build();
  }
}
