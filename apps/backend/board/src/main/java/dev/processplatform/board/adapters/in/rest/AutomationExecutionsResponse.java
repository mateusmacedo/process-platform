package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;

/**
 * Uma página do histórico de execuções de uma automação, da mais recente à mais
 * antiga; o {@code nextCursor} pede a seguinte e é {@code null} na última.
 */
public record AutomationExecutionsResponse(
    List<AutomationExecutionResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static AutomationExecutionsResponse of(AutomationExecutions.Page page) {
    return new AutomationExecutionsResponse(
        page.executions().stream().map(AutomationExecutionResponse::of)
            .toList(),
        page.next());
  }

  /** Uma execução: o evento de origem, a profundidade, o resultado e as ações. */
  public record AutomationExecutionResponse(String eventId, String eventType,
      int depth, String at, String status,
      @Schema(nullable = true) String reason,
      @Schema(nullable = true) String detail,
      List<ActionResultResponse> actions) {

    static AutomationExecutionResponse of(AutomationExecution execution) {
      return new AutomationExecutionResponse(execution.eventId(),
          execution.eventType(), execution.depth(),
          execution.at().toString(), execution.status().name(),
          execution.reason().orElse(null), execution.detail().orElse(null),
          execution.actions().stream().map(ActionResultResponse::of).toList());
    }
  }

  /** O resultado de uma ação: o tipo, o desfecho e o motivo, quando houver. */
  public record ActionResultResponse(int position, String kind, String outcome,
      @Schema(nullable = true) String reason) {

    static ActionResultResponse of(ActionResult result) {
      return new ActionResultResponse(result.position(), result.kind(),
          result.outcome().name(), result.reason().orElse(null));
    }
  }
}
