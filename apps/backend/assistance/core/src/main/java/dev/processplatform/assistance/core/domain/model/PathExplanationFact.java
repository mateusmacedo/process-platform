package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Um fato da linha do tempo da execução, já lido do corpo dele. A decisão
 * automática não traz a ativação.
 *
 * @param exits
 *          os ids das saídas, na ordem do fato; vazia no que não decide
 */
public record PathExplanationFact(String eventId, String type, String actor,
    Instant occurredAt, Optional<String> activationId, Optional<String> step,
    Optional<String> stepName, List<String> exits,
    Optional<String> childRunId) {

  public PathExplanationFact {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(activationId, "activationId");
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(stepName, "stepName");
    exits = List.copyOf(exits);
    Objects.requireNonNull(childRunId, "childRunId");
  }
}
