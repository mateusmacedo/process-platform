package dev.processplatform.run.worker.adapters.in.engine;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.outbox.LogContext;

/**
 * A entrada do workflow ou de uma atividade que diz de qual execução e de qual
 * operação ela é, para as linhas do trabalho saírem com as chaves de
 * correlação ({@link CorrelatedLines}).
 *
 * <p>
 * NOTE: {@code logFields} não começa por {@code get}, e por isso não entra no
 * JSON que o Temporal guarda no histórico.
 */
public interface CorrelatedInput {

  String workspaceId();

  String runId();

  String correlationId();

  /** As chaves da entrada; a que falta não vai para o log. */
  default Map<String, String> logFields() {
    Map<String, String> fields = new HashMap<>();
    fields.put(LogContext.WORKSPACE_ID, workspaceId());
    fields.put(LogContext.RUN_ID, runId());
    fields.put(LogContext.OPERATION_ID, correlationId());
    return fields;
  }
}
