package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma automação agendada e ligada que venceu: o quadro e o workspace dela e o
 * instante do próximo disparo, que é o que a varredura compara ao avançar.
 */
public record ScheduledAutomation(WorkspaceId workspace, BoardId board,
    AutomationId id, Instant nextFireAt) {

  public ScheduledAutomation {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(nextFireAt, "nextFireAt");
  }
}
