package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Instant;
import java.util.stream.Stream;

import dev.processplatform.run.worker.adapters.in.engine.RunWorkflow;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionMetadata;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As execuções que o motor encerrou numa janela, pela visibilidade do
 * Temporal: só o workflow interpretador ({@code RunWorkflow}), com o
 * {@code workspaceId} que o início gravou como atributo de busca (ADR 0029 e
 * ADR 0033).
 *
 * <p>
 * NOTE: o histórico que recomeçou ({@code ContinuedAsNew}) fica de fora: a
 * execução segue aberta no histórico seguinte.
 */
@ApplicationScoped
public class ClosedRuns {

  /**
   * NOTE: {@code workspaceId} é nulo na execução sem o atributo, que o
   * reconciliador não toca.
   */
  public record ClosedRun(String runId, String workspaceId, String status) {
  }

  private final WorkflowClient client;

  public ClosedRuns(WorkflowClient client) {
    this.client = client;
  }

  /** Os encerramentos de {@code since} (inclusive) a {@code until}. */
  public Stream<ClosedRun> between(Instant since, Instant until) {
    String query = "WorkflowType = '" + RunWorkflow.class.getSimpleName()
        + "' AND ExecutionStatus != 'Running'"
        + " AND ExecutionStatus != 'ContinuedAsNew' AND CloseTime >= '" + since
        + "' AND CloseTime < '" + until + "'";
    return client.listExecutions(query).map(ClosedRuns::closedRunOf);
  }

  private static ClosedRun closedRunOf(WorkflowExecutionMetadata execution) {
    return new ClosedRun(execution.getExecution().getWorkflowId(),
        execution.getTypedSearchAttributes()
            .get(TemporalExecutionEngine.WORKSPACE),
        execution.getStatus().name());
  }
}
