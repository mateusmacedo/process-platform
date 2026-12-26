package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;

/**
 * Os {@code candidates} do {@code task.dispatched.v1}, os da tarefa cujo
 * desenho diz mais de um responsável.
 *
 * <p>
 * WHY: a falta do campo e a lista vazia dizem coisas opostas. Sem ele, vale o
 * {@code assignee} e, sem os dois, a tarefa é de qualquer membro; vazia, ela é
 * de ninguém. Por isso o que não é uma lista é recusado, e nunca lido como
 * falta: a mensagem volta à fila em vez de abrir a tarefa a todos.
 */
final class DispatchCandidates {

  private static final String CANDIDATES = "candidates";

  private DispatchCandidates() {
  }

  /** Vazio quando a mensagem não traz o campo. */
  static Optional<TaskCandidates> in(JsonNode body) {
    if (!body.has(CANDIDATES)) {
      return Optional.empty();
    }
    JsonNode listed = body.path(CANDIDATES);
    if (!listed.isArray()) {
      throw new IllegalArgumentException(
          "a mensagem traz candidates que não são uma lista: " + listed);
    }
    List<TaskAssignee> candidates = new ArrayList<>();
    for (JsonNode candidate : listed) {
      candidates.add(candidateOf(candidate));
    }
    return Optional.of(new TaskCandidates(candidates));
  }

  private static TaskAssignee candidateOf(JsonNode candidate) {
    String id = MessageValues.text(candidate, "id");
    String kind = MessageValues.text(candidate, "kind");
    return switch (kind) {
      case "person" -> TaskAssignee.person(new PersonId(id));
      case "role" -> TaskAssignee.role(new RoleId(id));
      default -> TaskAssignee.group(new GroupRef(
          MessageValues.named(GroupKind.values(), GroupKind::value, kind),
          new GroupId(id)));
    };
  }
}
