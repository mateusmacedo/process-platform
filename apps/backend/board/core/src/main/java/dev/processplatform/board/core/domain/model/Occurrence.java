package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Onde, em quê, por quem e quando um fato aconteceu; o instante vai como texto
 * ISO-8601. {@code causation} é a causa do fato quando ela não é a do comando
 * que o grava ({@link Causation}); vazia, vale a do comando.
 */
public record Occurrence(String workspaceId, String aggregateId, String actor,
    String occurredAt, Optional<Causation> causation) {

  public Occurrence {
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(aggregateId, "aggregateId");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(causation, "causation");
  }

  /** A ocorrência com a causa do comando que grava o fato. */
  public Occurrence(String workspaceId, String aggregateId, String actor,
      String occurredAt) {
    this(workspaceId, aggregateId, actor, occurredAt, Optional.empty());
  }

  /** A mesma ocorrência, causada por {@code cause}. */
  public Occurrence causedBy(Causation cause) {
    return new Occurrence(workspaceId, aggregateId, actor, occurredAt,
        Optional.of(cause));
  }
}
