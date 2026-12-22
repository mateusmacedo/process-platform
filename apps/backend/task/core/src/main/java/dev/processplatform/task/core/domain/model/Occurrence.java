package dev.processplatform.task.core.domain.model;

import java.util.Objects;

/**
 * Onde, em quê, por quem, por causa de quê e quando um fato aconteceu; o
 * instante vai como texto ISO-8601. {@code cause} é a chave que levou ao fato:
 * a {@code Idempotency-Key} do pedido ou o {@code eventId} da mensagem.
 */
public record Occurrence(String workspaceId, String aggregateId, String actor,
    String cause, String occurredAt) {

  public Occurrence {
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(aggregateId, "aggregateId");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(cause, "cause");
    Objects.requireNonNull(occurredAt, "occurredAt");
  }
}
