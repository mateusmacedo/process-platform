package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import dev.processplatform.outbox.LogContext;

/**
 * A resolução aceita pelo update que o workflow recusou na hora de aplicar,
 * porque outro passo, que veio antes dela, mudou a etapa
 * ({@code run.incident-resolution-rejected.v1}); a causa é o {@code eventId}
 * da mensagem que a trouxe. {@code message} é a frase do interpretador, só na
 * resolução que não serve à etapa ({@code invalid_resolution}).
 */
public record ResolutionRejection(String workspaceId, String runId,
    String incidentId, String reason, String message, String cause,
    String correlationId)
    implements
      CorrelatedInput {

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = CorrelatedInput.super.logFields();
    fields.put(LogContext.INCIDENT_ID, incidentId);
    return fields;
  }
}
