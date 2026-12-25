package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskSamples.RUN;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.WriteDisputeLines;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.WriteDispute;
import dev.processplatform.task.core.domain.model.WriteSubject;

/** O que da disputa contada pelo núcleo chega ao registro. */
class LoggedWriteDisputesTest {

  private static final CommandContext CONTEXT = TaskSamples
      .context(Actor.system(), "k-1");

  private final WriteDisputeLines lines = mock(WriteDisputeLines.class);
  private final LoggedWriteDisputes disputes = new LoggedWriteDisputes(lines);

  @Test
  void takesTheTaskOrTheRunAndTheOperationThatWroteIt() {
    disputes.disputeEnded(new WriteDispute(
        WriteSubject.ofTask(WORKSPACE, TASK, CONTEXT), 2, false));
    disputes.disputeEnded(new WriteDispute(
        WriteSubject.ofRun(WORKSPACE, RUN, CONTEXT), 3, true));

    verify(lines).ended(Map.of("workspaceId", "w-1", "operationId", "corr-1",
        "taskId", "r-1.token-1"), 2, false);
    verify(lines).ended(Map.of("workspaceId", "w-1", "operationId", "corr-1",
        "runId", "r-1"), 3, true);
  }

  @Test
  void theTableOfTheTasksMeasuresTheDisputeOfTheService() throws Exception {
    MockedDynamo dynamo = new MockedDynamo();
    List<String> measures = new ArrayList<>();
    DynamoTasks tasks = new DynamoTasks(dynamo.client, MockedDynamo.CONFIG,
        dynamo.records(),
        new MetricLines("task", MockedDynamo.CLOCK, measures::add));

    tasks.disputeEnded(new WriteDispute(
        WriteSubject.ofTask(WORKSPACE, TASK, CONTEXT), 2, false));

    JsonNode measure = new ObjectMapper().readTree(measures.getFirst());
    assertEquals(1, measure.path("WriteDisputes").asInt());
    assertEquals("task", measure.path("Service").asText());
  }
}
