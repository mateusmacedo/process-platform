package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma mudança do registro do workspace (ADR 0045): o recurso que o fato mudou,
 * com a revisão que ele ganhou, os ids que o fato conhece, o tipo do fato
 * ({@code run.paused.v1}) e o instante.
 */
public record ResourceChange(String resourceType, String resourceId,
    long revision, ChangeScope scope, String type, Instant occurredAt) {

  public ResourceChange {
    Objects.requireNonNull(resourceType, "resourceType");
    Objects.requireNonNull(resourceId, "resourceId");
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(occurredAt, "occurredAt");
  }
}
