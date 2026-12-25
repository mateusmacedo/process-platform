package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import dev.processplatform.outbox.LogContext;

/**
 * A execução filha que a atividade grava antes de o workflow filho começar
 * (ADR 0043): a mãe e a ativação de origem, o id da filha, a versão chamada,
 * a chave da gravação e a correlação da mãe.
 */
public record ChildRecord(String workspaceId, String parentRunId,
    String parentActivationId, String childRunId, String processId,
    int processVersion, String key, String correlationId)
    implements
      CorrelatedInput {

  /** A execução que chama a filha, dona da gravação. */
  @Override
  public String runId() {
    return parentRunId;
  }

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = CorrelatedInput.super.logFields();
    fields.put(LogContext.ACTIVATION_ID, parentActivationId);
    fields.put(LogContext.CHILD_RUN_ID, childRunId);
    return fields;
  }
}
