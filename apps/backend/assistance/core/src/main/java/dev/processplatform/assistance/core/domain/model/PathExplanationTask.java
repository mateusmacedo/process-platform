package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma tarefa como o {@code task} a mostra a quem pede.
 *
 * @param eligible
 *          se a pessoa do pedido pode responder hoje
 * @param candidates
 *          os registrados na abertura
 */
public record PathExplanationTask(String taskId, String cardId, String runId,
    String step, String stepName, String state, boolean eligible,
    List<Candidate> candidates, Optional<String> claimedBy) {

  /** O {@code anyone} não tem id. */
  public record Candidate(String kind, Optional<String> id) {

    public Candidate {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(id, "id");
    }
  }

  public PathExplanationTask {
    Objects.requireNonNull(taskId, "taskId");
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(runId, "runId");
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(stepName, "stepName");
    Objects.requireNonNull(state, "state");
    candidates = List.copyOf(candidates);
    Objects.requireNonNull(claimedBy, "claimedBy");
  }
}
