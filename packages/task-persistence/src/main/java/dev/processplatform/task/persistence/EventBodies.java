package dev.processplatform.task.persistence;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClosed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskExpired;
import dev.processplatform.task.core.domain.model.TaskFact.TaskInherited;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskPrioritized;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReleased;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReopened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskSuperseded;
import dev.processplatform.task.core.domain.model.TaskFact.TaskUnclaimed;

/**
 * NOTE: o corpo do evento da outbox, no formato do esquema do tipo em
 * {@code packages/contracts} (ADR 0031 e ADR 0032), com o {@code taskId} e
 * sem os opcionais vazios. Os fatos que ficam na tarefa, sem esquema, levam
 * os próprios campos e o {@code taskId}.
 */
final class EventBodies {

  private static final String TASK = "taskId";
  private static final String RUN = "runId";
  private static final String ACTIVATION = "activationId";
  private static final String STEP = "step";
  private static final String PRIORITY = "priority";
  private static final String RUN_VERSION = "runVersion";
  private static final String FORMER_CANDIDATES = "formerCandidates";

  private EventBodies() {
  }

  static String of(TaskFact fact) {
    ObjectNode body = switch (fact) {
      case TaskOpened opened -> opened(opened);
      case TaskDecided decided -> decided(decided);
      case TaskBlocked blocked -> task(blocked).put(RUN_VERSION,
          blocked.runVersion());
      case TaskReleased released -> task(released).put(RUN_VERSION,
          released.runVersion());
      case TaskReopened reopened -> reopened(reopened);
      case TaskSuperseded superseded -> superseded(superseded);
      case TaskInherited inherited -> inherited(inherited);
      case TaskClosed closed -> task(closed);
      case TaskClaimed claimed -> task(claimed);
      case TaskUnclaimed unclaimed -> task(unclaimed);
      case TaskAssigned assigned -> assigned(assigned);
      case TaskPrioritized prioritized -> task(prioritized).put(PRIORITY,
          prioritized.priority());
      case TaskExpired expired -> task(expired);
    };
    return JsonText.write(body);
  }

  /** O corpo com a tarefa, o campo que cada evento do serviço leva. */
  private static ObjectNode task(TaskFact fact) {
    return JsonText.object().put(TASK, fact.occurrence().aggregateId());
  }

  private static ObjectNode opened(TaskOpened opened) {
    return task(opened).put(RUN, opened.runId())
        .put(ACTIVATION, opened.activationId())
        .put("cardId", opened.cardId()).put("boardId", opened.boardId())
        .put("processId", opened.processId())
        .put("processVersion", opened.processVersion())
        .put(STEP, opened.step()).put("stepName", opened.stepName())
        .put(PRIORITY, opened.priority())
        .put("candidateCount", opened.candidateCount());
  }

  private static ObjectNode inherited(TaskInherited inherited) {
    ObjectNode body = task(inherited).put("predecessorId",
        inherited.predecessor());
    return withCandidates(body, inherited.candidates()).put(PRIORITY,
        inherited.priority());
  }

  /**
   * NOTE: as chaves dos candidatos ({@code PERSON#<id>}, {@code ROLE#<id>},
   * {@code GROUP#<id>}, {@code POSITION#<id>}, {@code UNIT#<id>} ou
   * {@code ANYONE}). Os fatos gravados antes dos vários candidatos têm
   * {@code assignee}, com a única chave, no lugar da lista.
   */
  private static ObjectNode withCandidates(ObjectNode body,
      List<String> candidates) {
    ArrayNode keys = body.putArray("candidates");
    candidates.forEach(keys::add);
    return body;
  }

  /**
   * NOTE: {@code formerCandidates} só entra quando havia alguém; a tarefa que
   * estava sem candidato não leva o campo.
   */
  private static ObjectNode assigned(TaskAssigned assigned) {
    ObjectNode body = withCandidates(task(assigned), assigned.candidates());
    if (!assigned.formerCandidates().isEmpty()) {
      ArrayNode former = body.putArray(FORMER_CANDIDATES);
      assigned.formerCandidates().forEach(former::add);
    }
    return body;
  }

  /** As chaves de quem respondia antes, no corpo gravado da reatribuição. */
  static List<String> formerCandidatesIn(String body) {
    List<String> keys = new ArrayList<>();
    for (JsonNode key : JsonText.read(body).path(FORMER_CANDIDATES)) {
      keys.add(key.asText());
    }
    return keys;
  }

  private static ObjectNode superseded(TaskSuperseded superseded) {
    ObjectNode body = task(superseded).put("reason", superseded.reason());
    superseded.successor().ifPresent(
        successor -> body.put("successorId", successor));
    return body;
  }

  private static ObjectNode reopened(TaskReopened reopened) {
    ObjectNode body = task(reopened).put("state", reopened.state())
        .put("reason", reopened.reason());
    reopened.message().ifPresent(message -> body.put("message", message));
    return body;
  }

  private static ObjectNode decided(TaskDecided decided) {
    ObjectNode body = task(decided).put(RUN, decided.runId())
        .put(ACTIVATION, decided.activationId()).put(STEP, decided.step())
        .put("action", decided.action());
    if (!decided.exits().isEmpty()) {
      ArrayNode exits = body.putArray("exits");
      for (String exit : decided.exits()) {
        exits.add(exit);
      }
    }
    if (!decided.values().isEmpty()) {
      body.set("values", JsonText.tree(decided.values()));
    }
    if (!decided.uncheckedFields().isEmpty()) {
      ArrayNode unchecked = body.putArray("uncheckedFields");
      decided.uncheckedFields().forEach(unchecked::add);
    }
    decided.note().ifPresent(note -> body.put("note", note));
    decided.exception()
        .ifPresent(exception -> body.put("exception", exception));
    decided.interrupting()
        .ifPresent(interrupting -> body.put("interrupting", interrupting));
    return body;
  }
}
