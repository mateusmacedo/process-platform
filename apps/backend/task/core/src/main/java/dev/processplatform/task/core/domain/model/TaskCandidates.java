package dev.processplatform.task.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.task.core.TaskError;

/**
 * Os donos potenciais da tarefa, os {@code potentialOwners} da User Task: de um
 * a {@value #MAX} responsáveis, e qualquer um deles a assume. Qualquer membro
 * já inclui todos os outros e por isso vem sozinho.
 *
 * <p>
 * NOTE: ficam sem repetição e na ordem da chave, então a mesma indicação feita
 * em outra ordem é igual.
 */
public record TaskCandidates(List<TaskAssignee> assignees) {

  /**
   * WHY: cada candidato é um lugar da tarefa no índice da caixa, regravado a
   * cada mudança dela na mesma transação.
   */
  public static final int MAX = 20;

  private static final String NONE = "Indique ao menos um responsável para a"
      + " tarefa.";
  private static final String TOO_MANY = "A tarefa aceita até " + MAX
      + " responsáveis.";
  private static final String ANYONE_AND_OTHERS = "A tarefa de qualquer membro"
      + " não leva outro responsável.";

  public TaskCandidates {
    assignees = distinctByKey(assignees);
    if (assignees.isEmpty()) {
      throw TaskError.invalidInput(NONE);
    }
    if (assignees.size() > MAX) {
      throw TaskError.invalidInput(TOO_MANY);
    }
    if (assignees.size() > 1 && assignees.contains(TaskAssignee.anyone())) {
      throw TaskError.invalidInput(ANYONE_AND_OTHERS);
    }
  }

  public static TaskCandidates of(TaskAssignee only) {
    return new TaskCandidates(List.of(only));
  }

  public static TaskCandidates anyone() {
    return of(TaskAssignee.anyone());
  }

  /** Os candidatos gravados com essas chaves. */
  public static TaskCandidates ofKeys(List<String> keys) {
    List<TaskAssignee> assignees = new ArrayList<>();
    for (String key : keys) {
      assignees.add(TaskAssignee.ofKey(key));
    }
    return new TaskCandidates(assignees);
  }

  /** As chaves dos candidatos, na ordem deles. */
  public List<String> keys() {
    List<String> keys = new ArrayList<>();
    for (TaskAssignee assignee : assignees) {
      keys.add(assignee.key());
    }
    return List.copyOf(keys);
  }

  /** Diz se quem pede responde pela tarefa por algum dos candidatos. */
  public boolean admit(Caller caller) {
    for (TaskAssignee assignee : assignees) {
      if (assignee.admits(caller)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Diz se saber quem responde pela tarefa pede os papéis e os agrupamentos da
   * pessoa no workspace.
   */
  public boolean dependOnMembership() {
    for (TaskAssignee assignee : assignees) {
      if (assignee instanceof TaskAssignee.Role
          || assignee instanceof TaskAssignee.Group) {
        return true;
      }
    }
    return false;
  }

  /** As pessoas indicadas diretamente. */
  public List<PersonId> people() {
    List<PersonId> people = new ArrayList<>();
    for (TaskAssignee assignee : assignees) {
      if (assignee instanceof TaskAssignee.Person chosen) {
        people.add(chosen.person());
      }
    }
    return List.copyOf(people);
  }

  private static List<TaskAssignee> distinctByKey(List<TaskAssignee> given) {
    Map<String, TaskAssignee> byKey = new TreeMap<>();
    for (TaskAssignee assignee : given) {
      byKey.put(assignee.key(), assignee);
    }
    return List.copyOf(byKey.values());
  }
}
