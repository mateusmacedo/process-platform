package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O workspace, o autor, a causa e o instante de uma mudança, que a tarefa
 * carimba nos fatos que devolve.
 */
public record Authorship(WorkspaceId workspace, Actor actor,
    IdempotencyKey cause, Instant at) {

  public Authorship {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(cause, "cause");
    Objects.requireNonNull(at, "at");
  }

  public Occurrence occurrence(String aggregateId) {
    return new Occurrence(workspace.value(), aggregateId, actor.value(),
        cause.value(), at.toString());
  }
}
