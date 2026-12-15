package dev.playground.task.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O que o {@code task} sabe da execução pelas mensagens de controle dela: a
 * última pausa ou retomada aplicada ({@code run.paused.v1},
 * {@code run.resumed.v1}) e o encerramento ({@code run.closed.v1}), cada um
 * com a revisão da execução que trouxe ({@code aggregateVersion}), e a
 * revisão do próprio registro, conferida antes de gravar.
 *
 * <p>
 * WHY: a abertura da tarefa ({@code task.dispatched.v1}) é outra mensagem, de
 * outro agregado, e pode chegar depois da pausa ou do encerramento da mesma
 * execução; a tarefa abre no estado que eles já teriam dado a ela. O registro
 * só avança com revisão maior (ADR 0032), e o encerramento não volta atrás.
 */
public record RunStatus(RunId run, RunPause pause, boolean closed,
    long closedVersion, Revision revision) {

  public RunStatus {
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(pause, "pause");
    Objects.requireNonNull(revision, "revision");
    if (closedVersion < 0) {
      throw new IllegalArgumentException(
          "a revisão da execução não pode ser negativa: " + closedVersion);
    }
    if (!closed && closedVersion != 0) {
      throw new IllegalArgumentException(
          "a execução aberta não tem revisão de encerramento: " + run.value());
    }
  }

  /** Antes de qualquer pausa, retomada ou encerramento da execução. */
  public static RunStatus unknown(RunId run) {
    return new RunStatus(run, RunPause.unknown(), false, 0, Revision.unsaved());
  }

  /**
   * A execução pausou; vazio quando a pausa não muda nada: é mais velha que a
   * última pausa ou retomada aplicada, ou a execução já terminou.
   */
  public Optional<RunStatus> paused(long runVersion) {
    return withPause(new RunPause(true, runVersion));
  }

  /** A execução foi retomada; vazio quando a retomada não muda nada. */
  public Optional<RunStatus> resumed(long runVersion) {
    return withPause(new RunPause(false, runVersion));
  }

  /** A execução terminou; vazio quando ela já estava encerrada. */
  public Optional<RunStatus> ended(long runVersion) {
    if (closed) {
      return Optional.empty();
    }
    return Optional.of(new RunStatus(run, pause, true, runVersion, revision));
  }

  private Optional<RunStatus> withPause(RunPause next) {
    if (closed || !pause.isOlderThan(next.runVersion())) {
      return Optional.empty();
    }
    return Optional.of(
        new RunStatus(run, next, closed, closedVersion, revision));
  }
}
