package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.worker.adapters.out.engine.ClosedRuns.ClosedRun;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionMetadata;
import io.temporal.common.SearchAttributes;

/**
 * A consulta à visibilidade: só o workflow interpretador encerrado na
 * janela, com o workspace que o início gravou.
 */
class ClosedRunsTest {

  private static final Instant SINCE = Instant.parse("2026-12-10T12:00:00Z");
  private static final Instant UNTIL = Instant.parse("2026-12-10T12:05:00Z");

  private final WorkflowClient client = mock(WorkflowClient.class);

  private static WorkflowExecutionMetadata execution(String runId,
      SearchAttributes attributes, WorkflowExecutionStatus status) {
    WorkflowExecutionMetadata execution = mock(
        WorkflowExecutionMetadata.class);
    when(execution.getExecution()).thenReturn(
        WorkflowExecution.newBuilder().setWorkflowId(runId).build());
    when(execution.getTypedSearchAttributes()).thenReturn(attributes);
    when(execution.getStatus()).thenReturn(status);
    return execution;
  }

  @Test
  void listsTheInterpreterRunsClosedInTheWindowWithTheirWorkspace() {
    WorkflowExecutionMetadata terminated = execution("r-1",
        SearchAttributes.newBuilder()
            .set(TemporalExecutionEngine.WORKSPACE, "w-1").build(),
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED);
    WorkflowExecutionMetadata unmarked = execution("r-2",
        SearchAttributes.EMPTY,
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
    when(client.listExecutions(anyString()))
        .thenReturn(Stream.of(terminated, unmarked));

    List<ClosedRun> closed = new ClosedRuns(client).between(SINCE, UNTIL)
        .toList();

    assertEquals(List.of(
        new ClosedRun("r-1", "w-1", "WORKFLOW_EXECUTION_STATUS_TERMINATED"),
        new ClosedRun("r-2", null, "WORKFLOW_EXECUTION_STATUS_COMPLETED")),
        closed);
    verify(client).listExecutions("WorkflowType = 'RunWorkflow' AND"
        + " ExecutionStatus != 'Running' AND"
        + " ExecutionStatus != 'ContinuedAsNew' AND CloseTime >="
        + " '2026-12-10T12:00:00Z' AND CloseTime < '2026-12-10T12:05:00Z'");
  }
}
