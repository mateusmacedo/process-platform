package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.batch;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.dispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.ofRun;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.task.core.application.service.ApplyDecisionRejection;
import dev.processplatform.task.core.application.service.BlockRunTasks;
import dev.processplatform.task.core.application.service.CloseRunTasks;
import dev.processplatform.task.core.application.service.CompleteDelegatedTask;
import dev.processplatform.task.core.application.service.InMemoryTasks;
import dev.processplatform.task.core.application.service.OpenTask;
import dev.processplatform.task.core.application.service.ReleaseRunTasks;
import dev.processplatform.task.core.application.service.SupersedeMigratedTasks;
import dev.processplatform.task.core.application.service.WithdrawTask;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A mensagem repetida, atrasada, fora de ordem e com lacuna na revisão da
 * execução, e o que a fila de entrada do {@code task} loga e mede de cada
 * mensagem.
 */
class CommandsHandlerOrderTest {

  private static final Instant NOW = Instant.parse("2026-12-10T14:05:41.25Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final TaskId TASK = new TaskId(InboxEvents.TASK);

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final List<String> lines = new ArrayList<>();
  private final Map<String, Object> seen = new HashMap<>();
  private final InboxMessages messages = new InboxMessages(
      new OpenTask(tasks, CLOCK), new BlockRunTasks(tasks, CLOCK),
      new ReleaseRunTasks(tasks, CLOCK),
      new ApplyDecisionRejection(tasks, CLOCK),
      new RunEndings(new CloseRunTasks(tasks, CLOCK),
          new SupersedeMigratedTasks(tasks, CLOCK)),
      new CompleteDelegatedTask(tasks, CLOCK, new CelExpressionEngine()),
      new WithdrawTask(tasks, CLOCK)) {

    @Override
    public Uni<String> apply(InboxMessage message) {
      seen.put(LogContext.WORKSPACE_ID, MDC.get(LogContext.WORKSPACE_ID));
      seen.put(LogContext.OPERATION_ID, MDC.get(LogContext.OPERATION_ID));
      seen.put(LogContext.RUN_ID, MDC.get(LogContext.RUN_ID));
      return super.apply(message);
    }
  };
  private final CommandsHandler handler = new CommandsHandler(JSON, messages,
      new MetricLines("task-consumer", CLOCK, lines::add), CLOCK);

  private List<String> failedIn(byte[] batch) throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(batch), output, null);
    List<String> failed = new ArrayList<>();
    for (JsonNode failure : JSON.readTree(output.toByteArray())
        .path("batchItemFailures")) {
      failed.add(failure.path("itemIdentifier").asText());
    }
    return failed;
  }

  private static String ofTheRun(String type, String eventId, long version,
      ObjectNode body) {
    return event(type, eventId, version, body).toString();
  }

  private TaskState state() {
    return tasks.get(WORKSPACE, TASK).state();
  }

  @Test
  void blocksTheTasksOnceWhenTheSamePauseComesTwice() throws IOException {
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));
    String pause = ofTheRun("run.paused.v1", "evt-2", 7, ofRun());
    int before = tasks.writes();

    assertEquals(List.of(), failedIn(batch(pause, pause)));

    assertEquals(TaskState.BLOCKED, state());
    assertEquals(before + 1, tasks.writes());
  }

  @Test
  void releasesTheTasksAfterAGapInTheRevisionsOfTheRun() throws IOException {
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));

    failedIn(batch(ofTheRun("run.paused.v1", "evt-2", 7, ofRun())));
    failedIn(batch(ofTheRun("run.resumed.v1", "evt-3", 12, ofRun())));

    assertEquals(TaskState.OPEN, state());
  }

  @Test
  void keepsTheTaskBlockedWhenALateResumeArrivesAfterANewerPause()
      throws IOException {
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));

    failedIn(batch(ofTheRun("run.paused.v1", "evt-4", 9, ofRun()),
        ofTheRun("run.resumed.v1", "evt-3", 8, ofRun())));

    assertEquals(TaskState.BLOCKED, state());
  }

  @Test
  void opensTheTaskClosedWhenTheDispatchArrivesAfterTheEnd()
      throws IOException {
    failedIn(batch(ofTheRun("run.closed.v1", "evt-5", 12, ofRun())));

    List<String> failed = failedIn(batch(ofTheRun("task.dispatched.v1",
        "evt-1", 3, dispatched("token-1"))));

    assertEquals(List.of(), failed);
    assertEquals(TaskState.CLOSED, state());
  }

  @Test
  void opensTheTaskBlockedWhenTheDispatchArrivesAfterThePause()
      throws IOException {
    failedIn(batch(ofTheRun("run.paused.v1", "evt-2", 7, ofRun())));

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));

    assertEquals(TaskState.BLOCKED, state());
  }

  @Test
  void opensTheTaskOpenWhenTheDispatchArrivesAfterTheResumption()
      throws IOException {
    failedIn(batch(ofTheRun("run.paused.v1", "evt-2", 7, ofRun()),
        ofTheRun("run.resumed.v1", "evt-3", 8, ofRun())));

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));
    failedIn(batch(ofTheRun("run.paused.v1", "evt-0", 6, ofRun())));

    assertEquals(TaskState.OPEN, state());
  }

  @Test
  void aRepeatedOrLateControlBeforeTheDispatchDoesNotMoveTheRunBack()
      throws IOException {
    String pause = ofTheRun("run.paused.v1", "evt-4", 9, ofRun());
    failedIn(batch(pause));

    failedIn(batch(ofTheRun("run.resumed.v1", "evt-3", 8, ofRun()), pause,
        ofTheRun("run.resumed.v1", "evt-5", 9, ofRun())));
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));

    assertEquals(TaskState.BLOCKED, state());
    assertEquals(1, tasks.statusWrites());
  }

  @Test
  void returnsToTheQueueTheWithdrawalThatArrivesBeforeTheDispatch()
      throws IOException {
    String withdrawal = ofTheRun("task.withdrawn.v1", "evt-9", 5,
        InboxEvents.withdrawn("token-1", "interrupted"));

    List<String> first = failedIn(batch(withdrawal));
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));
    List<String> redelivered = failedIn(batch(withdrawal));

    assertEquals(List.of("m-1"), first);
    assertEquals(List.of(), redelivered);
    assertEquals(TaskState.SUPERSEDED, state());
  }

  @Test
  void appliesEachMessageWithItsCorrelationKeysAndMeasuresItsAge()
      throws Exception {
    failedIn(batch(ofTheRun("run.paused.v1", "evt-2", 7, ofRun())));

    assertEquals("w-1", seen.get(LogContext.WORKSPACE_ID));
    assertEquals("corr-1", seen.get(LogContext.OPERATION_ID));
    assertEquals("r-1", seen.get(LogContext.RUN_ID));
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
    JsonNode age = JSON.readTree(lines.get(0));
    assertEquals(10000, age.path("MessageAge").asLong());
    assertEquals("run.paused.v1", age.path("messageType").asText());
    assertEquals("task", age.path("Service").asText());
  }

  @Test
  void measuresNothingWhenTheEnvelopeHasNoInstant() throws IOException {
    ObjectNode event = event("run.paused.v1", "evt-2", 7, ofRun());
    ((ObjectNode) event.path("detail")).remove("occurredAt");

    failedIn(batch(event.toString()));

    assertEquals(List.of(), lines);
  }
}
