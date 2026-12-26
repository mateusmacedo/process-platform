package dev.processplatform.run.worker.adapters.out.migration;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;

/**
 * Os candidatos com que a tarefa aberta foi pedida, lidos do corpo do
 * {@code task.dispatched.v1} na linha do tempo.
 *
 * <p>
 * NOTE: a lista vazia é de ninguém e volta como tal; só o corpo sem a lista
 * não tem candidatos, e nele vale o responsável.
 */
final class DispatchedCandidates {

  private static final ObjectMapper JSON = new ObjectMapper();

  private DispatchedCandidates() {
  }

  static Optional<StepCandidates> in(String body) {
    try {
      JsonNode listed = JSON.readTree(body).path("candidates");
      return listed.isArray()
          ? Optional.of(StepCandidates.of(candidatesIn(listed)))
          : Optional.empty();
    } catch (JsonProcessingException unreadable) {
      return Optional.empty();
    }
  }

  private static List<Candidate> candidatesIn(JsonNode listed) {
    List<Candidate> candidates = new ArrayList<>();
    for (JsonNode candidate : listed) {
      candidates.add(new Candidate(candidate.path("kind").asText(),
          candidate.path("id").asText(null)));
    }
    return candidates;
  }
}
