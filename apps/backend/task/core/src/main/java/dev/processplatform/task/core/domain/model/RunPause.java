package dev.processplatform.task.core.domain.model;

/**
 * Se a execução da tarefa está pausada, pelo último {@code run.paused.v1} ou
 * {@code run.resumed.v1} aplicado, e a revisão da execução que ele trouxe
 * ({@code aggregateVersion}).
 *
 * <p>
 * WHY: a pausa e a retomada chegam por entregas separadas, sem ordem
 * garantida; a revisão descarta a mais velha que a aplicada (ADR 0032), e a
 * pausa lembrada devolve bloqueada a tarefa cuja decisão o workflow recusou
 * pela pausa.
 */
public record RunPause(boolean paused, long runVersion) {

  public RunPause {
    if (runVersion < 0) {
      throw new IllegalArgumentException(
          "a revisão da execução não pode ser negativa: " + runVersion);
    }
  }

  /** Antes de qualquer pausa ou retomada da execução. */
  public static RunPause unknown() {
    return new RunPause(false, 0);
  }

  boolean isOlderThan(long version) {
    return runVersion < version;
  }
}
