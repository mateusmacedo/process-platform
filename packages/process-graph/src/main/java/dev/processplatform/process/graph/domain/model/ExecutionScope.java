package dev.processplatform.process.graph.domain.model;

import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O que a expressão de um candidato da tarefa lê da execução, na raiz
 * {@link ExpressionEngine#EXECUTION_ROOT}.
 */
public final class ExecutionScope {

  /** O id interno da pessoa que iniciou a execução. */
  public static final String STARTED_BY = "iniciadaPor";

  /** Os dados que a raiz oferece, para conferir o que a expressão cita. */
  public static final Set<String> ATTRIBUTES = Set.of(STARTED_BY);

  private ExecutionScope() {
  }

  /**
   * Os valores pelo nome de cada um; a execução que uma pessoa não iniciou
   * ({@code null}) não tem quem a iniciou.
   */
  static Map<String, Object> of(String startedBy) {
    return startedBy == null ? Map.of() : Map.of(STARTED_BY, startedBy);
  }
}
