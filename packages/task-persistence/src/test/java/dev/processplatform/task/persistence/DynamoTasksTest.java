package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.task.persistence.MockedDynamo.NONE;
import static dev.processplatform.task.persistence.MockedDynamo.NOW;
import static dev.processplatform.task.persistence.MockedDynamo.assertFails;
import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.MockedDynamo.canceled;
import static dev.processplatform.task.persistence.TaskSamples.READ;
import static dev.processplatform.task.persistence.TaskSamples.RUN;
import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoTasksTest {

  private static final Revision FIRST = new Revision(1);
  private static final CommandContext DISPATCH = TaskSamples
      .context(Actor.system(), "evt-dispatch");
  private static final CommandContext PAUSE = TaskSamples
      .context(Actor.system(), "evt-pause");
  private static final TaskFact OPENED = new TaskOpened(
      TaskSamples.occurrence("system", "evt-dispatch"), "r-1", "token-1",
      "c-1", "b-1", "p-buy", 2, "approve", "Aprovar");
  private static final TaskFact BLOCKED = new TaskBlocked(
      TaskSamples.occurrence("system", "evt-pause"), 7);

  private static final TaskAssignee LEGAL = TaskAssignee
      .group(new GroupRef(GroupKind.GROUP, new GroupId("g-legal")));
  /** NOTE: do grupo, o primeiro candidato, e de um papel. */
  private static final HumanTask SHARED = TaskSamples.claimedTask(TASK,
      new TaskCandidates(
          List.of(LEGAL, TaskAssignee.role(new RoleId("role-buyers")))),
      0);
  private static final Authorship BY_ANA = new Authorship(WORKSPACE,
      TaskSamples.ANA, new IdempotencyKey("k-1"), TaskSamples.OPENED);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTasks tasks = dynamo.tasks();

  private Uni<HumanTask> create() {
    HumanTask fresh = TaskSamples.revised(TaskSamples.openTask(),
        Revision.unsaved());
    return tasks.create(WORKSPACE, Change.of(fresh, OPENED),
        ProcessData.NONE, RunStatus.unknown(RUN), DISPATCH);
  }

  private Uni<HumanTask> save() {
    return tasks.save(WORKSPACE, Change.of(TaskSamples.openTask(), BLOCKED),
        PAUSE);
  }

  private static void assertConflict(String message, Uni<?> pending) {
    TaskError error = assertThrows(TaskError.class, () -> await(pending));
    assertEquals(TaskError.Code.CONFLICT, error.code());
    assertEquals(message, error.getMessage());
  }

  private static Map<String, AttributeValue> receipt(String hash) {
    CommandContext context = new CommandContext(Actor.system(), PAUSE.key(),
        hash, "corr-0");
    return ReceiptItem.of(WORKSPACE, TASK, context, Outcome.CHANGED,
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED),
        NOW.plusSeconds(60));
  }

  private static Map<String, AttributeValue> indexed(HumanTask task) {
    return TaskItem.inRun(WORKSPACE, task);
  }

  @Test
  void readsTheTaskWithAStrongRead() {
    dynamo.reads(TaskItem.of(WORKSPACE, TaskSamples.decidedTask(), STORED));

    HumanTask found = await(tasks.find(WORKSPACE, TASK));

    GetItemRequest sent = dynamo.get();
    assertEquals(TaskSamples.revised(TaskSamples.decidedTask(), STORED),
        found);
    assertTrue(sent.consistentRead());
    assertEquals("task-test", sent.tableName());
    assertEquals("WS#w-1#TASK#r-1.token-1", sent.key().get("pk").s());
    assertEquals("TASK", sent.key().get("sk").s());
  }

  @Test
  void emitsNullWhenTheTaskDoesNotExist() {
    dynamo.readsNothing();

    assertNull(await(tasks.find(WORKSPACE, TASK)));
  }

  @Test
  void readsEveryTaskOfTheRunAcrossThePages() {
    HumanTask open = TaskSamples.openTask();
    HumanTask other = TaskSamples.otherTask();
    Map<String, AttributeValue> next = Map.of("pk",
        AttributeValue.fromS("WS#w-1#RUN#r-1"));
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(indexed(open)))
            .lastEvaluatedKey(next).build(),
        QueryResponse.builder().items(List.of(indexed(other))).build());
    dynamo.readsEach(List.of(TaskItem.of(WORKSPACE, open, STORED),
        TaskItem.of(WORKSPACE, other, STORED)));

    List<HumanTask> found = await(tasks.ofRun(WORKSPACE, RUN));

    assertEquals(List.of(TaskSamples.revised(open, STORED),
        TaskSamples.revised(other, STORED)), found);
  }

  @Test
  void readsTheTasksOfTheRunFromItsPartitionWithAStrongRead() {
    dynamo.queryPages(QueryResponse.builder().build());

    List<HumanTask> found = await(tasks.ofRun(WORKSPACE, RUN));

    QueryRequest sent = dynamo.queries().get(0);
    assertEquals(List.of(), found);
    assertTrue(sent.consistentRead());
    assertEquals("pk = :run AND begins_with(sk, :task)",
        sent.keyConditionExpression());
    assertEquals("WS#w-1#RUN#r-1",
        sent.expressionAttributeValues().get(":run").s());
    assertEquals("TASK#", sent.expressionAttributeValues().get(":task").s());
  }

  @Test
  void createsTheTaskOnlyIfItDoesNotExist() {
    dynamo.acceptsWrites();

    HumanTask created = await(create());

    Put task = dynamo.puts().get(0);
    assertEquals(FIRST, created.revision());
    assertEquals("attribute_not_exists(pk)", task.conditionExpression());
    assertEquals("WS#w-1#TASK#r-1.token-1", task.item().get("pk").s());
    assertEquals("1", task.item().get("revision").n());
  }

  @Test
  void putsTheNewTaskInThePartitionOfItsRun() {
    dynamo.acceptsWrites();

    await(create());

    Put index = dynamo.puts().get(1);
    assertEquals(indexed(TaskSamples.openTask()), index.item());
    assertNull(index.conditionExpression());
  }

  @Test
  void createsTheTaskWithThePlaceOfEachOtherCandidate() {
    dynamo.acceptsWrites();
    HumanTask fresh = TaskSamples.revised(SHARED, Revision.unsaved());

    HumanTask created = await(tasks.create(WORKSPACE,
        Change.of(fresh, OPENED), ProcessData.NONE, RunStatus.unknown(RUN),
        DISPATCH));

    List<Put> puts = dynamo.puts();
    assertEquals(SHARED.candidates(), created.candidates());
    assertEquals(CandidateItem.of(WORKSPACE, SHARED),
        List.of(puts.get(2).item()));
    assertNull(puts.get(2).conditionExpression());
    assertEquals("WS#w-1#IDEMPOTENCY#system#evt-dispatch",
        puts.get(3).item().get("pk").s());
  }

  @Test
  void savesThePlaceOfEachOtherCandidateInTheStateTheTaskIsIn() {
    dynamo.acceptsWrites();
    Change<HumanTask> closing = SHARED.close(BY_ANA);

    await(tasks.save(WORKSPACE, closing, PAUSE));

    Map<String, AttributeValue> place = dynamo.puts().get(1).item();
    assertEquals("CANDIDATE#ROLE#role-buyers", place.get("sk").s());
    assertEquals("closed#2026-12-10T09:30:00.500000000Z#r-1.token-1",
        place.get("gsi4sk").s());
    assertEquals(List.of(), dynamo.deletes());
    verify(dynamo.client, never()).query(any(QueryRequest.class));
  }

  @Test
  void removesThePlacesOfTheCandidatesTheTaskLeaves() {
    dynamo.acceptsWrites();
    dynamo.answersByPartition(Map.of("WS#w-1#TASK#r-1.token-1",
        QueryResponse.builder().items(CandidateItem.of(WORKSPACE, SHARED))
            .build()));

    HumanTask saved = await(tasks.save(WORKSPACE,
        SHARED.reassign(TaskCandidates.of(LEGAL), BY_ANA), PAUSE));

    QueryRequest read = dynamo.queries().get(0);
    assertEquals(TaskCandidates.of(LEGAL), saved.candidates());
    assertTrue(read.consistentRead());
    assertEquals("pk = :partition AND begins_with(sk, :place)",
        read.keyConditionExpression());
    assertEquals("CANDIDATE#",
        read.expressionAttributeValues().get(":place").s());
    assertEquals(1, dynamo.deletes().size());
    assertEquals(
        Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"), "sk",
            AttributeValue.fromS("CANDIDATE#ROLE#role-buyers")),
        dynamo.deletes().get(0).key());
  }

  @Test
  void refusesAReassignmentOverATaskThatChangedSinceItWasRead() {
    dynamo.answersByPartition(Map.of());
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE, NONE));

    assertConflict("A tarefa mudou desde a leitura. Recarregue e tente de"
        + " novo.",
        tasks.save(WORKSPACE, TaskSamples.openTask()
            .reassign(SHARED.candidates(), BY_ANA), PAUSE));
  }

  @Test
  void savesTheTaskOverTheRevisionItRead() {
    dynamo.acceptsWrites();

    HumanTask saved = await(save());

    Put task = dynamo.puts().get(0);
    assertEquals(STORED, saved.revision());
    assertEquals("#revision = :revision", task.conditionExpression());
    assertEquals(Long.toString(READ.value()),
        task.expressionAttributeValues().get(":revision").n());
  }

  @Test
  void recordsTheKeyOfTheContextOnTheTask() {
    dynamo.acceptsWrites();

    await(save());

    Put receipt = dynamo.puts().get(1);
    Map<String, AttributeValue> item = receipt.item();
    assertEquals("WS#w-1#IDEMPOTENCY#system#evt-pause", item.get("pk").s());
    assertEquals("TASK#r-1.token-1", item.get("sk").s());
    assertEquals("hash-evt-pause", item.get("requestHash").s());
    assertEquals("CHANGED", item.get("outcome").s());
    assertEquals(TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED),
        item.get("result").m());
    assertEquals(Long.toString(NOW.plus(Duration.ofDays(30))
        .getEpochSecond()), item.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk) OR #expiresAt <= :now",
        receipt.conditionExpression());
  }

  @Test
  void writesEachFactToTheOutboxInTheEnvelope() {
    dynamo.acceptsWrites();

    await(save());

    Put event = dynamo.puts().get(2);
    Map<String, AttributeValue> item = event.item();
    String eventId = OutboxItem.eventId(WORKSPACE, "r-1.token-1", STORED, 0);
    assertEquals("WS#w-1#OUTBOX#" + eventId, item.get("pk").s());
    assertEquals("EVENT", item.get("sk").s());
    assertEquals("task.blocked.v1", item.get("type").s());
    assertEquals("r-1.token-1", item.get("aggregateId").s());
    assertEquals("5", item.get("aggregateVersion").n());
    assertEquals("system", item.get("actor").s());
    assertEquals("evt-pause", item.get("causationId").s());
    assertEquals("corr-1", item.get("correlationId").s());
    assertEquals("task", item.get("origin").s());
    assertEquals("{\"taskId\":\"r-1.token-1\",\"runVersion\":7}",
        item.get("body").s());
    assertEquals(Long.toString(NOW.plus(Duration.ofDays(7))
        .getEpochSecond()), item.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk)", event.conditionExpression());
  }

  @Test
  void leavesAnInternalFactOutOfThePendingIndex() {
    dynamo.acceptsWrites();

    await(save());

    Map<String, AttributeValue> item = dynamo.puts().get(2).item();
    assertFalse(item.containsKey("gsi3pk"));
    assertFalse(item.containsKey("gsi3sk"));
  }

  @Test
  void keepsAMessageWithSchemaInThePendingIndex() {
    dynamo.acceptsWrites();
    TaskFact decided = new TaskDecided(
        TaskSamples.occurrence("p-ana", "k-decide"), "r-1", "token-1",
        "approve", "choose", List.of("x-ok"), Map.of(), Optional.empty(),
        Optional.empty());

    await(tasks.save(WORKSPACE, Change.of(TaskSamples.openTask(), decided),
        PAUSE));

    Map<String, AttributeValue> item = dynamo.puts().get(2).item();
    String eventId = OutboxItem.eventId(WORKSPACE, "r-1.token-1", STORED, 0);
    assertEquals("task.decided.v1", item.get("type").s());
    assertEquals("WS#w-1#OUTBOX", item.get("gsi3pk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z#" + eventId,
        item.get("gsi3sk").s());
  }

  @Test
  void refusesToCreateATaskThatAlreadyExists() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE, NONE));

    assertConflict("A tarefa já existe.", create());
  }

  @Test
  void refusesToSaveATaskThatChangedSinceItWasRead() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertConflict("A tarefa mudou desde a leitura. Recarregue e tente de"
        + " novo.", save());
  }

  @Test
  void refusesAWriteThatAnotherTransactionDisputes() {
    dynamo.refusesWrites(canceled(NONE, "TransactionConflict", NONE));

    assertConflict("Outro pedido mudava a tarefa ao mesmo tempo."
        + " Recarregue e tente de novo.", save());
  }

  @Test
  void answersTheRepeatedMessageWithTheTaskItRecorded() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, CONDITION_FAILED, NONE));
    dynamo.reads(receipt("hash-evt-pause"));

    HumanTask answered = await(save());

    assertEquals(TaskSamples.revised(TaskSamples.openTask(), STORED),
        answered);
    assertEquals("TASK#r-1.token-1", dynamo.get().key().get("sk").s());
  }

  @Test
  void refusesTheKeyReusedForAnotherRequest() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    dynamo.reads(receipt("hash-other"));

    TaskError error = assertFails(save());
    assertEquals(TaskError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
    assertEquals("A chave de idempotência já foi usada em outro pedido.",
        error.getMessage());
  }

  @Test
  void failsWhenTheReceiptThatRefusedTheWriteIsGone() {
    TransactionCanceledException refused = canceled(NONE, CONDITION_FAILED,
        NONE);
    dynamo.refusesWrites(refused);
    dynamo.readsNothing();
    Uni<HumanTask> saving = save();

    assertSame(refused,
        assertThrows(TransactionCanceledException.class, () -> await(saving)));
  }

  @Test
  void checksTheReceiptAfterTheItemsOfTheCreation() {
    dynamo.refusesWrites(canceled(NONE, NONE, CONDITION_FAILED, NONE));
    dynamo.readsNothing();
    Uni<HumanTask> creating = create();

    assertThrows(TransactionCanceledException.class, () -> await(creating));
    assertEquals("WS#w-1#IDEMPOTENCY#system#evt-dispatch",
        dynamo.get().key().get("pk").s());
  }
}
