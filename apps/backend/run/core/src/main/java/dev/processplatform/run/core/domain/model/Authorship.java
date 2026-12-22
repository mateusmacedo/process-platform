package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O workspace, o autor, a causa e o instante de uma mudança, que a execução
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

  /** A mesma mudança, assinada pelo sistema. */
  Authorship bySystem() {
    return new Authorship(workspace, Actor.system(), cause, at);
  }

  /** A mesma mudança, assinada por quem fez o pedido que ela conclui. */
  Authorship onBehalfOf(Intervention request) {
    return new Authorship(workspace, request.by(), request.request(), at);
  }
}
