package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma definição de processo como as rotas a mostram: a definição, a revisão
 * corrente do rascunho (o ponteiro) e quando o processo mudou pela última vez.
 */
public record ProcessSummary(ProcessDefinition definition,
    DraftRevision draftRevision, Instant updatedAt) {

  public ProcessSummary {
    Objects.requireNonNull(definition, "definition");
    Objects.requireNonNull(draftRevision, "draftRevision");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  public ProcessId id() {
    return definition.id();
  }

  public WorkspaceId workspace() {
    return definition.workspace();
  }
}
