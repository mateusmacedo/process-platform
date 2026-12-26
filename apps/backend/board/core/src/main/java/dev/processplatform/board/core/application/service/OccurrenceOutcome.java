package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * O que a saída da fila fez com uma ocorrência que esperava vaga: criou o
 * cartão, recusou ou só a tirou da fila.
 */
public record OccurrenceOutcome(WorkspaceId workspace,
    OccurrenceWait waiting, Handling handling) {

  public OccurrenceOutcome {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(waiting, "waiting");
    Objects.requireNonNull(handling, "handling");
  }
}
