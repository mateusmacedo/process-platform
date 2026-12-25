package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import dev.processplatform.outbox.LogContext;

/**
 * A decisão aceita pelo update que o interpretador recusou na hora de
 * aplicar, porque outra decisão, que chegou antes, já tinha resolvido a etapa
 * ou mudou o que ela aceita ({@code run.decision-rejected.v1}); a causa é o
 * {@code eventId} dela. {@code message} é a frase do interpretador, só na
 * decisão que não serve à etapa ({@code invalid_decision}).
 */
public record Rejection(String workspaceId, String runId, String taskId,
    String reason, String message, String cause, String correlationId)
    implements
      CorrelatedInput {

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = CorrelatedInput.super.logFields();
    fields.put(LogContext.TASK_ID, taskId);
    return fields;
  }
}
