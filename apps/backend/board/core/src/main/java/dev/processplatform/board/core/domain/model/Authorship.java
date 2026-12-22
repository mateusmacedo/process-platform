package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O workspace, o autor e o instante de uma mudança, que o agregado carimba nos
 * fatos que devolve.
 */
public record Authorship(WorkspaceId workspace, Actor actor, Instant at) {

  public Authorship {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(at, "at");
  }

  public Occurrence occurrence(String aggregateId) {
    return new Occurrence(workspace.value(), aggregateId, actor.value(),
        at.toString());
  }
}
