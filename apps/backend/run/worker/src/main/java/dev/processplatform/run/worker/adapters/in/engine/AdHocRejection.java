package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.outbox.LogContext;

/**
 * O pedido sobre uma tarefa avulsa que o workflow aceitou e não pôde aplicar,
 * porque a execução terminou ou a tarefa saiu antes dele
 * ({@code run.ad-hoc-activity-rejected.v1}): o de abrir traz {@code name}, e o
 * de cancelar, {@code activationId}; a causa é o {@code eventId} da mensagem
 * que o trouxe.
 */
public record AdHocRejection(String workspaceId, String runId,
    String requestId, @JsonInclude(JsonInclude.Include.NON_NULL) String name,
    @JsonInclude(JsonInclude.Include.NON_NULL) String activationId,
    String reason, String cause, String correlationId)
    implements
      CorrelatedInput {

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = CorrelatedInput.super.logFields();
    if (activationId != null) {
      fields.put(LogContext.ACTIVATION_ID, activationId);
    }
    return fields;
  }
}
