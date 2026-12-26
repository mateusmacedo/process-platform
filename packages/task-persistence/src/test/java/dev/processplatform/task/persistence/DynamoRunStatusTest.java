package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.task.persistence.MockedDynamo.NONE;
import static dev.processplatform.task.persistence.MockedDynamo.NOW;
import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.MockedDynamo.canceled;
import static dev.processplatform.task.persistence.TaskSamples.READ;
import static dev.processplatform.task.persistence.TaskSamples.RUN;
import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunPause;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * O registro do controle da execução na tabela: a leitura, a gravação com o
 * recibo e a guarda que a abertura da tarefa grava com ela.
 */
class DynamoRunStatusTest {

  private static final String UNCHANGED = "attribute_not_exists(pk)"
      + " OR #revision = :revision";
  private static final String RUN_CHANGED = "O controle da execução mudou"
      + " desde a leitura. Recarregue e tente de novo.";
  private static final CommandContext PAUSE = TaskSamples
      .context(Actor.system(), "evt-pause");
  private static final CommandContext DISPATCH = TaskSamples
      .context(Actor.system(), "evt-dispatch");
  private static final RunStatus PAUSED = new RunStatus(RUN,
      new RunPause(true, 9), false, 0, READ);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTasks tasks = dynamo.tasks();

  private Uni<RunStatus> save() {
    return tasks.saveRunStatus(WORKSPACE, PAUSED, PAUSE);
  }

  private Uni<HumanTask> createSeeing(RunStatus seen) {
    HumanTask fresh = TaskSamples.revised(TaskSamples.openTask(),
        Revision.unsaved());
    TaskOpened opened = new TaskOpened(
        TaskSamples.occurrence("system", "evt-dispatch"), "r-1", "token-1",
        "c-1", "b-1", "p-buy", 2, "approve", "Aprovar");
    return tasks.create(WORKSPACE, Change.of(fresh, opened),
        ProcessData.NONE, seen, DISPATCH);
  }

  private static Map<String, AttributeValue> receipt(String hash,
      Instant expiresAt) {
    CommandContext context = new CommandContext(Actor.system(), PAUSE.key(),
        hash, "corr-0");
    return ReceiptItem.ofRun(WORKSPACE, RUN, context,
        RunStatusItem.of(WORKSPACE, PAUSED, STORED), expiresAt);
  }

  private static RunStatus stored(RunStatus status) {
    return new RunStatus(status.run(), status.pause(), status.closed(),
        status.closedVersion(), STORED);
  }

  @Test
  void readsTheRecordOfTheRunFromItsPartitionWithAStrongRead() {
    RunStatus ended = new RunStatus(RUN, new RunPause(true, 9), true, 12,
        STORED);
    dynamo.reads(RunStatusItem.of(WORKSPACE, ended, STORED));

    RunStatus found = await(tasks.runStatus(WORKSPACE, RUN));

    GetItemRequest sent = dynamo.get();
    assertEquals(ended, found);
    assertTrue(sent.consistentRead());
    assertEquals("WS#w-1#RUN#r-1", sent.key().get("pk").s());
    assertEquals("RUN", sent.key().get("sk").s());
  }

  @Test
  void emitsNoControlWhenTheRunHasNoRecord() {
    dynamo.readsNothing();

    assertEquals(RunStatus.unknown(RUN), await(tasks.runStatus(WORKSPACE,
        RUN)));
  }

  @Test
  void savesTheRecordOverTheRevisionItRead() {
    dynamo.acceptsWrites();

    RunStatus saved = await(save());

    Put written = dynamo.puts().get(0);
    assertEquals(stored(PAUSED), saved);
    assertEquals(RunStatusItem.of(WORKSPACE, PAUSED, STORED), written.item());
    assertEquals(UNCHANGED, written.conditionExpression());
    assertEquals(Long.toString(READ.value()),
        written.expressionAttributeValues().get(":revision").n());
  }

  @Test
  void recordsTheKeyOfTheContextOnTheRecordOfTheRun() {
    dynamo.acceptsWrites();

    await(save());

    List<Put> puts = dynamo.puts();
    Map<String, AttributeValue> item = puts.get(1).item();
    assertEquals(2, puts.size());
    assertEquals("WS#w-1#IDEMPOTENCY#system#evt-pause", item.get("pk").s());
    assertEquals("RUN#r-1", item.get("sk").s());
    assertEquals("hash-evt-pause", item.get("requestHash").s());
    assertEquals("CHANGED", item.get("outcome").s());
    assertEquals(RunStatusItem.of(WORKSPACE, PAUSED, STORED),
        item.get("result").m());
    assertEquals(Long.toString(NOW.plus(Duration.ofDays(30))
        .getEpochSecond()), item.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk) OR #expiresAt <= :now",
        puts.get(1).conditionExpression());
  }

  @Test
  void answersTheRepeatedControlWithTheRecordItRecorded() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, CONDITION_FAILED));
    dynamo.reads(receipt("hash-evt-pause", NOW.plusSeconds(60)));

    RunStatus answered = await(save());

    GetItemRequest sent = dynamo.get();
    assertEquals(stored(PAUSED), answered);
    assertTrue(sent.consistentRead());
    assertEquals("WS#w-1#IDEMPOTENCY#system#evt-pause",
        sent.key().get("pk").s());
    assertEquals("RUN#r-1", sent.key().get("sk").s());
  }

  @Test
  void refusesTheKeyReusedForAnotherControl() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));
    dynamo.reads(receipt("hash-other", NOW.plusSeconds(60)));

    TaskError error = assertThrows(TaskError.class, () -> await(save()));
    assertEquals(TaskError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void failsWhenTheReceiptThatRefusedTheRecordIsGone() {
    TransactionCanceledException refused = canceled(NONE, CONDITION_FAILED);
    dynamo.refusesWrites(refused);
    dynamo.readsNothing();
    Uni<RunStatus> saving = save();

    assertSame(refused,
        assertThrows(TransactionCanceledException.class, () -> await(saving)));
  }

  @Test
  void failsWhenTheReceiptThatRefusedTheRecordHasExpired() {
    TransactionCanceledException refused = canceled(NONE, CONDITION_FAILED);
    dynamo.refusesWrites(refused);
    dynamo.reads(receipt("hash-evt-pause", NOW.minusSeconds(1)));
    Uni<RunStatus> saving = save();

    assertSame(refused,
        assertThrows(TransactionCanceledException.class, () -> await(saving)));
  }

  @Test
  void refusesARecordThatChangedSinceItWasRead() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    TaskError error = assertThrows(TaskError.class, () -> await(save()));
    assertEquals(TaskError.Code.CONFLICT, error.code());
    assertEquals(RUN_CHANGED, error.getMessage());
  }

  @Test
  void guardsTheCreationWithTheRecordOfTheRunItRead() {
    dynamo.acceptsWrites();

    await(createSeeing(PAUSED));

    List<Put> puts = dynamo.puts();
    Put guard = puts.get(puts.size() - 1);
    assertEquals(RunStatusItem.of(WORKSPACE, PAUSED, READ), guard.item());
    assertEquals(UNCHANGED, guard.conditionExpression());
    assertEquals(Long.toString(READ.value()),
        guard.expressionAttributeValues().get(":revision").n());
  }

  @Test
  void guardsTheCreationOfARunWithNoControlAtTheRevisionZero() {
    dynamo.acceptsWrites();

    await(createSeeing(RunStatus.unknown(RUN)));

    List<Put> puts = dynamo.puts();
    Put guard = puts.get(puts.size() - 1);
    assertEquals(RunStatusItem.of(WORKSPACE, RunStatus.unknown(RUN),
        Revision.unsaved()), guard.item());
    assertEquals("0",
        guard.expressionAttributeValues().get(":revision").n());
  }

  @Test
  void refusesTheCreationWhenTheControlOfTheRunChangedSinceTheRead() {
    dynamo.refusesWrites(
        canceled(NONE, NONE, NONE, NONE, NONE, CONDITION_FAILED));

    TaskError error = assertThrows(TaskError.class,
        () -> await(createSeeing(PAUSED)));
    assertEquals(TaskError.Code.CONFLICT, error.code());
    assertEquals(RUN_CHANGED, error.getMessage());
  }
}
