package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.run.persistence.MockedDynamo.NONE;
import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.assertFails;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.MockedDynamo.canceled;
import static dev.processplatform.run.persistence.RunSamples.ANA;
import static dev.processplatform.run.persistence.RunSamples.READ;
import static dev.processplatform.run.persistence.RunSamples.RUN;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunPaused;
import dev.processplatform.run.core.domain.model.RunFact.RunResumed;
import dev.processplatform.run.core.domain.model.RunFact.RunStarted;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoRunsTest {

  private static final Revision FIRST = new Revision(1);
  private static final CommandContext START = RunSamples
      .context(Actor.system(), "evt-start");
  private static final CommandContext PAUSE = RunSamples.context(ANA,
      "k-pause");
  private static final RunFact STARTED = new RunStarted(
      RunSamples.occurrence("p-ana", "evt-start"), "c-1", "b-1", "p-buy", 2,
      "k-buy", 3, "column");
  private static final RunFact PAUSE_REQUESTED = new PauseRequested(
      RunSamples.occurrence("p-ana", "k-pause"),
      Optional.of("Aguardar o fornecedor"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRuns runs = dynamo.runs();

  private static Change<ProcessRun> creation(RunFact... facts) {
    ProcessRun fresh = RunSamples.revised(RunSamples.activeRun(),
        Revision.unsaved());
    return new Change<>(fresh, List.of(facts));
  }

  private static Change<ProcessRun> pauseRequest() {
    return Change.of(RunSamples.activeRun(), PAUSE_REQUESTED);
  }

  private Uni<ProcessRun> save() {
    return runs.save(WORKSPACE, pauseRequest(), PAUSE);
  }

  private static RunError assertConflict(String message, Uni<?> pending) {
    RunError error = assertThrows(RunError.class, () -> await(pending));
    assertEquals(RunError.Code.CONFLICT, error.code());
    assertEquals(message, error.getMessage());
    return error;
  }

  private static Map<String, AttributeValue> receipt(String hash) {
    CommandContext context = new CommandContext(ANA, PAUSE.key(), hash,
        "corr-0");
    return ReceiptItem.of(WORKSPACE, RUN, context, Outcome.CHANGED,
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED),
        NOW.plusSeconds(60));
  }

  @Test
  void readsTheRunWithAStrongRead() {
    dynamo.reads(RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));

    ProcessRun found = await(runs.find(WORKSPACE, RUN));

    GetItemRequest sent = dynamo.get();
    assertEquals(RunSamples.revised(RunSamples.activeRun(), STORED), found);
    assertTrue(sent.consistentRead());
    assertEquals("run-test", sent.tableName());
    assertEquals("WS#w-1#RUN#r-1", sent.key().get("pk").s());
    assertEquals("RUN", sent.key().get("sk").s());
  }

  @Test
  void emitsNullWhenTheRunDoesNotExist() {
    dynamo.readsNothing();

    assertNull(await(runs.find(WORKSPACE, RUN)));
  }

  @Test
  void createsTheRunOnlyIfItDoesNotExist() {
    dynamo.acceptsWrites();

    ProcessRun created = await(
        runs.create(WORKSPACE, creation(STARTED), START));

    Put run = dynamo.puts().get(0);
    assertEquals(FIRST, created.revision());
    assertEquals("attribute_not_exists(pk)", run.conditionExpression());
    assertEquals("run-test", run.tableName());
    assertEquals("WS#w-1#RUN#r-1", run.item().get("pk").s());
    assertEquals("1", run.item().get("revision").n());
  }

  @Test
  void savesTheRunOverTheRevisionItRead() {
    dynamo.acceptsWrites();

    ProcessRun saved = await(save());

    Put run = dynamo.puts().get(0);
    assertEquals(STORED, saved.revision());
    assertEquals("#revision = :revision", run.conditionExpression());
    assertEquals(Map.of("#revision", "revision"),
        run.expressionAttributeNames());
    assertEquals(Long.toString(READ.value()),
        run.expressionAttributeValues().get(":revision").n());
    assertEquals("5", run.item().get("revision").n());
  }

  @Test
  void recordsTheKeyOfTheContextOnTheRunInTheSameTransaction() {
    dynamo.acceptsWrites();

    await(save());

    Put receipt = dynamo.puts().get(1);
    Map<String, AttributeValue> item = receipt.item();
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#k-pause", item.get("pk").s());
    assertEquals("RUN#r-1", item.get("sk").s());
    assertEquals("hash-k-pause", item.get("requestHash").s());
    assertEquals("CHANGED", item.get("outcome").s());
    assertEquals(RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED),
        item.get("result").m());
    assertEquals(Long.toString(NOW.plus(Duration.ofDays(30))
        .getEpochSecond()), item.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk) OR #expiresAt <= :now",
        receipt.conditionExpression());
    assertEquals(Long.toString(NOW.getEpochSecond()),
        receipt.expressionAttributeValues().get(":now").n());
  }

  @Test
  void writesEachFactToTheOutboxInTheEnvelope() {
    dynamo.acceptsWrites();

    await(save());

    Put event = dynamo.puts().get(2);
    Map<String, AttributeValue> item = event.item();
    String eventId = OutboxItem.eventId(WORKSPACE, "r-1", STORED, 0);
    assertEquals("WS#w-1#OUTBOX#" + eventId, item.get("pk").s());
    assertEquals("EVENT", item.get("sk").s());
    assertEquals(eventId, item.get("eventId").s());
    assertEquals("run.pause-requested.v1", item.get("type").s());
    assertEquals("w-1", item.get("workspaceId").s());
    assertEquals("r-1", item.get("aggregateId").s());
    assertEquals("5", item.get("aggregateVersion").n());
    assertEquals("p-ana", item.get("actor").s());
    assertEquals("corr-1", item.get("correlationId").s());
    assertEquals("k-pause", item.get("causationId").s());
    assertEquals("run", item.get("origin").s());
    assertEquals("2026-12-10T12:00:00Z", item.get("occurredAt").s());
    assertEquals("{\"runId\":\"r-1\",\"reason\":\"Aguardar o fornecedor\"}",
        item.get("body").s());
    assertEquals(Long.toString(NOW.plus(Duration.ofDays(7))
        .getEpochSecond()), item.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk)", event.conditionExpression());
  }

  @Test
  void writesEachFactToTheTimelineOfTheRunInOrder() {
    dynamo.acceptsWrites();

    await(save());

    Put entry = dynamo.puts().get(3);
    Map<String, AttributeValue> item = entry.item();
    assertEquals("WS#w-1#RUN#r-1", item.get("pk").s());
    assertEquals("TIMELINE#0000000000000000005#0000", item.get("sk").s());
    assertEquals(OutboxItem.eventId(WORKSPACE, "r-1", STORED, 0),
        item.get("eventId").s());
    assertEquals("run.pause-requested.v1", item.get("type").s());
    assertEquals("p-ana", item.get("actor").s());
    assertEquals("2026-12-10T12:00:00Z", item.get("occurredAt").s());
    assertEquals("corr-1", item.get("correlationId").s());
    assertEquals("k-pause", item.get("causationId").s());
    assertEquals("{\"runId\":\"r-1\",\"reason\":\"Aguardar o fornecedor\"}",
        item.get("body").s());
    assertFalse(item.containsKey("expiresAt"));
    assertEquals("attribute_not_exists(pk)", entry.conditionExpression());
  }

  @Test
  void keepsThePendingEventInTheOutboxIndex() {
    dynamo.acceptsWrites();

    await(save());

    Map<String, AttributeValue> item = dynamo.puts().get(2).item();
    String eventId = item.get("eventId").s();
    assertEquals("WS#w-1#OUTBOX", item.get("gsi3pk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z#" + eventId,
        item.get("gsi3sk").s());
  }

  @Test
  void sendsTheSignalToTheWorkerThroughTheOutboxIndex() {
    dynamo.acceptsWrites();
    RunFact requested = new RunFact.SignalRequested(
        RunSamples.occurrence("p-ana", "k-signal"), "token-2", "pago",
        "k-signal");

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), requested),
        RunSamples.context(ANA, "k-signal")));

    Map<String, AttributeValue> item = dynamo.puts().get(2).item();
    assertEquals("run.signal-requested.v1", item.get("type").s());
    assertEquals("WS#w-1#OUTBOX", item.get("gsi3pk").s());
  }

  @Test
  void leavesAnInternalFactOutOfThePendingIndex() {
    dynamo.acceptsWrites();

    await(runs.create(WORKSPACE, creation(STARTED), START));

    Map<String, AttributeValue> item = dynamo.puts().get(2).item();
    assertEquals("run.started.v1", item.get("type").s());
    assertFalse(item.containsKey("gsi3pk"));
    assertFalse(item.containsKey("gsi3sk"));
  }

  @Test
  void givesEachEventAnIdFromTheRunTheRevisionAndThePosition() {
    dynamo.acceptsWrites();

    await(runs.create(WORKSPACE,
        creation(STARTED, new RunPaused(STARTED.occurrence()),
            new RunResumed(STARTED.occurrence())),
        START));

    List<Put> puts = dynamo.puts();
    assertEquals(8, puts.size());
    for (int position = 0; position < 3; position++) {
      String eventId = OutboxItem.eventId(WORKSPACE, "r-1", FIRST, position);
      assertEquals(eventId, puts.get(2 + position).item().get("eventId").s());
      assertEquals(eventId, puts.get(5 + position).item().get("eventId").s());
    }
    assertNotEquals(OutboxItem.eventId(WORKSPACE, "r-1", FIRST, 0),
        OutboxItem.eventId(WORKSPACE, "r-1", STORED, 0));
  }

  @Test
  void refusesToCreateARunThatAlreadyExists() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertConflict("A execução já existe.",
        runs.create(WORKSPACE, creation(STARTED), START));
  }

  @Test
  void refusesToSaveARunThatChangedSinceItWasRead() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertConflict("A execução mudou desde a leitura. Recarregue e tente de"
        + " novo.", save());
  }

  @Test
  void refusesAWriteThatAnotherTransactionDisputes() {
    dynamo.refusesWrites(canceled("TransactionConflict", NONE, NONE));

    assertConflict("Outro pedido mudava a execução ao mesmo tempo."
        + " Recarregue e tente de novo.", save());
  }

  @Test
  void answersTheRepeatedRequestWithTheRunItRecorded() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, CONDITION_FAILED, NONE));
    dynamo.reads(receipt("hash-k-pause"));

    ProcessRun answered = await(save());

    GetItemRequest sent = dynamo.get();
    assertEquals(RunSamples.revised(RunSamples.activeRun(), STORED), answered);
    assertTrue(sent.consistentRead());
    assertEquals("RUN#r-1", sent.key().get("sk").s());
  }

  @Test
  void refusesTheKeyReusedForAnotherRequest() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    dynamo.reads(receipt("hash-other"));

    RunError error = assertFails(save());
    assertEquals(RunError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
    assertEquals("A chave de idempotência já foi usada em outro pedido.",
        error.getMessage());
  }

  @Test
  void failsWhenTheReceiptThatRefusedTheWriteIsGone() {
    TransactionCanceledException refused = canceled(NONE, CONDITION_FAILED,
        NONE);
    dynamo.refusesWrites(refused);
    dynamo.readsNothing();
    Uni<ProcessRun> saving = save();

    assertSame(refused,
        assertThrows(TransactionCanceledException.class, () -> await(saving)));
  }

  @Test
  void letsAnUnexpectedFailureReachTheCaller() {
    IllegalStateException down = new IllegalStateException("down");
    dynamo.refusesWrites(down);
    Uni<ProcessRun> saving = save();

    assertSame(down,
        assertThrows(IllegalStateException.class, () -> await(saving)));
  }

  @Test
  void checksTheMarkOfTheWorkspaceWhenItCreatesTheRun() {
    dynamo.acceptsWrites();

    await(runs.create(WORKSPACE, creation(STARTED), START));

    assertTrue(dynamo.transactions().stream()
        .anyMatch(actions -> MockedDynamo.markCheckOf(actions) >= 0));
  }

  @Test
  void createsNoRunForAWorkspaceMarkedBeforeTheWrite() {
    dynamo.answersTheMarkCheck("ConditionalCheckFailed", 1);

    Uni<ProcessRun> creating = runs.create(WORKSPACE, creation(STARTED), START);

    RunError error = assertThrows(RunError.class, () -> await(creating));

    assertEquals(RunError.Code.WORKSPACE_DELETED, error.code());
    dynamo.sent(1);
  }

  @Test
  void repeatsTheRunCreationThatDisputedTheMark() {
    dynamo.answersTheMarkCheck("TransactionConflict", 2);

    ProcessRun created = await(
        runs.create(WORKSPACE, creation(STARTED), START));

    assertEquals(FIRST, created.revision());
    dynamo.sent(3);
  }

  @Test
  void givesUpTheRunCreationAfterThreeRepetitions() {
    dynamo.answersTheMarkCheck("TransactionConflict", Integer.MAX_VALUE);

    Uni<ProcessRun> creating = runs.create(WORKSPACE, creation(STARTED), START);

    assertThrows(RuntimeException.class, () -> await(creating));

    dynamo.sent(4);
  }
}
