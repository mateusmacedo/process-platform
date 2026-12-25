package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import dev.processplatform.outbox.LogContext;

/**
 * A mensagem aceita pelo update que o workflow não pôde aplicar, porque outro
 * passo, que veio antes dela, já tinha fechado a espera ou a execução
 * ({@code run.message-rejected.v1}); a causa é o {@code eventId} do que a
 * trouxe. Os valores da carga não vão junto.
 */
public record MessageRejection(String workspaceId, String runId,
    String activationId, String messageName, String messageId, String reason,
    String cause, String correlationId)
    implements
      CorrelatedInput {

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = CorrelatedInput.super.logFields();
    fields.put(LogContext.ACTIVATION_ID, activationId);
    return fields;
  }
}
