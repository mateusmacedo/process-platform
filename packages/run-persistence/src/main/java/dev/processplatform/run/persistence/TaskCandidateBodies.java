package dev.processplatform.run.persistence;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;

/**
 * NOTE: os candidatos da tarefa, no {@code task.dispatched.v1} e na entrada
 * de retomada da migração. A lista vazia é de ninguém e é gravada assim
 * mesmo; só a tarefa que não usa candidatos fica sem ela.
 */
final class TaskCandidateBodies {

  private TaskCandidateBodies() {
  }

  /** Um candidato guardado, pelo tipo do desenho e pelo id. */
  record CandidateEntry(String kind, String id) {
  }

  static void write(ObjectNode body, TaskCandidates candidates) {
    ArrayNode target = body.putArray("candidates");
    for (TaskCandidate candidate : candidates.all()) {
      target.addObject().put("kind", candidate.kind().value())
          .put("id", candidate.id());
    }
  }

  static List<CandidateEntry> stored(StepCandidates candidates) {
    return candidates.all().stream()
        .map(candidate -> new CandidateEntry(candidate.kind().value(),
            candidate.id()))
        .toList();
  }

  static StepCandidates read(List<CandidateEntry> stored) {
    return new StepCandidates(stored.stream()
        .map(entry -> new StepCandidate(
            RunTable.stored(StepCandidate.Kind.values(),
                StepCandidate.Kind::value, entry.kind()),
            entry.id()))
        .toList());
  }
}
