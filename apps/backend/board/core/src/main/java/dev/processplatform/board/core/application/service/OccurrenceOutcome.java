package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * O que a saída da fila fez com uma ocorrência que esperava vaga: criou o
 * cartão, recusou ou só a tirou da fila.
 */
public record OccurrenceOutcome(WorkspaceId workspace,
    OccurrenceWait waiting, Handling handling,
    Optional<WorkspaceStatusUnanswered> unanswered) {

  public OccurrenceOutcome {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(waiting, "waiting");
    Objects.requireNonNull(handling, "handling");
    Objects.requireNonNull(unanswered, "unanswered");
  }

  public OccurrenceOutcome(WorkspaceId workspace, OccurrenceWait waiting,
      Handling handling) {
    this(workspace, waiting, handling, Optional.empty());
  }
}
