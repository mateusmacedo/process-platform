package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;

/**
 * O que o workspace excluído deixa de fazer nos quadros: grava a marca e desliga
 * as automações agendadas. Nada é apagado do banco (ADR 0046).
 */
public final class ShutDownBoardWorkspace {

  /** O que esta entrega desligou; a repetição não conta o que já estava. */
  public record Report(int automations) {
  }

  private final WorkspaceClosures closures;
  private final Boards boards;
  private final Automations automations;
  private final Clock clock;

  public ShutDownBoardWorkspace(WorkspaceClosures closures, Boards boards,
      Automations automations, Clock clock) {
    this.closures = Objects.requireNonNull(closures, "closures");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.automations = Objects.requireNonNull(automations, "automations");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Report> execute(WorkspaceClosure closure) {
    throw new UnsupportedOperationException("GH-322");
  }
}
