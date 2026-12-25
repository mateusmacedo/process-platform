package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O que o motor fez, como a atividade o aplica na projeção: pausou
 * ({@code paused}), retomou ({@code running}) ou encerrou ({@code closed},
 * com a causa e o motivo). A chave é a causa dos fatos que a mudança gera.
 */
public record EngineResult(String workspaceId, String runId, String state,
    String closingCause, String reason, String key, String correlationId)
    implements
      CorrelatedInput {

  public static final String PAUSED = "paused";
  public static final String RUNNING = "running";
  public static final String CLOSED = "closed";
  public static final String FAILED = "failed";
  public static final String CANCELLED = "cancelled";
}
