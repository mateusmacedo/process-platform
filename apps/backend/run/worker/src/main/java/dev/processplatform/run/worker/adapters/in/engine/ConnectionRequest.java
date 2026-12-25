package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import dev.processplatform.outbox.LogContext;

/**
 * A conexão do espaço que a atividade lê no {@code process} antes de agendar
 * a atividade do worker Go (ADR 0044), com a execução e a correlação de quem a
 * pede, que faltam ({@code null}) no histórico anterior a elas.
 */
public record ConnectionRequest(String workspaceId, String connectionId,
    String runId, String correlationId) implements CorrelatedInput {

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = CorrelatedInput.super.logFields();
    fields.put(LogContext.CONNECTION_ID, connectionId);
    return fields;
  }
}
