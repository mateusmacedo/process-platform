package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.batch;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.completionRequested;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.ofRun;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.plainDispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.withdrawn;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.LogContext;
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

/** Cada mensagem tratada deixa uma linha, com as chaves e o que ela mudou. */
class CommandsHandlerLinesTest {

  private static final Clock CLOCK = Clock
      .fixed(Instant.parse("2026-12-10T14:05:41.25Z"), ZoneOffset.UTC);
  private static final String HANDLED = "Inbox message handled ";

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final CommandsHandler handler = new CommandsHandler(JSON,
      new InboxMessages(new OpenTask(tasks, CLOCK),
          new BlockRunTasks(tasks, CLOCK), new ReleaseRunTasks(tasks, CLOCK),
          new ApplyDecisionRejection(tasks, CLOCK),
          new RunEndings(new CloseRunTasks(tasks, CLOCK),
              new SupersedeMigratedTasks(tasks, CLOCK)),
          new CompleteDelegatedTask(tasks, CLOCK, new CelExpressionEngine()),
          new WithdrawTask(tasks, CLOCK)));
  private final CapturedLog log = CapturedLog.of(CommandsHandler.class);

  @AfterEach
  void stopCapturing() {
    log.close();
  }

  private void handle(String... bodies) throws IOException {
    handler.handleRequest(new ByteArrayInputStream(batch(bodies)),
        new ByteArrayOutputStream(), null);
  }

  private List<String> handled() {
    return log.startingWith(HANDLED).stream()
        .map(ExtLogRecord::getFormattedMessage).toList();
  }

  private static String dispatch() {
    return event("task.dispatched.v1", "evt-1", 3, plainDispatched("token-1"))
        .toString();
  }

  @Test
  void tellsTheTaskAndTheStateItWasLeftIn() throws IOException {
    handle(dispatch(), completionRequested("evt-2", InboxEvents.RUN).toString(),
        event("task.withdrawn.v1", "evt-3", 9,
            withdrawn("token-1", "interrupted")).toString());

    assertEquals(List.of(
        HANDLED + "messageId=m-1 eventId=evt-1 type=task.dispatched.v1"
            + " taskId=r-1.token-1 state=open",
        HANDLED + "messageId=m-2 eventId=evt-2"
            + " type=task.completion-requested.v1 taskId=r-1.token-1"
            + " state=decided",
        HANDLED + "messageId=m-3 eventId=evt-3 type=task.withdrawn.v1"
            + " taskId=r-1.token-1 state=superseded"),
        handled());
  }

  @Test
  void tellsHowManyTasksAMessageOfTheRunReached() throws IOException {
    ObjectNode migration = ofRun().put("migratedTo", "r-2")
        .put("activationId", "token-1");

    handle(event("run.paused.v1", "evt-0", 2, ofRun()).toString(), dispatch(),
        event("run.resumed.v1", "evt-2", 7, ofRun()).toString(),
        event("run.migrated.v1", "evt-3", 8, migration).toString(),
        event("run.closed.v1", "evt-4", 9, ofRun()).toString());

    assertEquals(List.of(
        HANDLED + "messageId=m-1 eventId=evt-0 type=run.paused.v1 tasks=0",
        HANDLED + "messageId=m-2 eventId=evt-1 type=task.dispatched.v1"
            + " taskId=r-1.token-1 state=blocked",
        HANDLED + "messageId=m-3 eventId=evt-2 type=run.resumed.v1 tasks=1",
        HANDLED + "messageId=m-4 eventId=evt-3 type=run.migrated.v1"
            + " migratedTo=r-2",
        HANDLED + "messageId=m-5 eventId=evt-4 type=run.closed.v1 tasks=1"),
        handled());
  }

  @Test
  void keepsTheKeysOfTheMessageInTheLine() throws IOException {
    handle(dispatch());

    ExtLogRecord line = log.startingWith(HANDLED).getFirst();
    assertEquals("INFO", line.getLevel().getName());
    assertEquals("w-1", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("corr-1", line.getMdc(LogContext.OPERATION_ID));
    assertEquals("c-1", line.getMdc(LogContext.CARD_ID));
    assertEquals("r-1", line.getMdc(LogContext.RUN_ID));
    assertEquals("token-1", line.getMdc(LogContext.ACTIVATION_ID));
  }

  @Test
  void leavesTheMessageThatFailedOnlyWithItsWarning() throws IOException {
    handle(event("card.moved.v1", "evt-1", 1, ofRun()).toString());

    assertEquals(List.of(), handled());
    assertEquals(1, log.startingWith("Inbox message failed").size());
  }

  @Test
  void warnsWithTheCountWhenTheProcessDataWasCut() throws IOException {
    ObjectNode body = plainDispatched("token-1");
    ObjectNode data = body.putObject("processData").put("omittedFields", 3);
    data.putArray("inputs").addObject().put("id", "f-item")
        .put("label", "Item").put("type", "text").put("value", "Notebook");
    data.putArray("steps");

    handle(event("task.dispatched.v1", "evt-1", 3, body).toString());

    ExtLogRecord line = log.startingWith("Task opened with process data cut")
        .getFirst();
    assertEquals("WARN", line.getLevel().getName());
    assertEquals("Task opened with process data cut taskId=r-1.token-1"
        + " omittedFields=3", line.getFormattedMessage());
    assertEquals("r-1", line.getMdc(LogContext.RUN_ID));
  }

  @Test
  void doesNotWarnWhenTheProcessDataCameWhole() throws IOException {
    handle(dispatch());

    assertEquals(List.of(), log.startingWith("Task opened with"));
  }
}
