package dev.processplatform.task.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.task.core.TaskError;

/**
 * Os donos potenciais da tarefa, os {@code potentialOwners} da User Task: até
 * {@value #MAX} responsáveis, e qualquer um deles a assume. Qualquer membro
 * já inclui todos os outros e por isso vem sozinho.
 *
 * <p>
 * WHY: sem responsável nenhum ({@link #nobody()}) ninguém assume a tarefa, o
 * contrário de {@link #anyone()}. Ela abre assim quando os candidatos do
 * desenho não dão em ninguém, e fica à vista só de quem distribui as tarefas;
 * quem indica precisa dizer ao menos um ({@link #requireSomeone()}).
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

  /** Os da tarefa que ninguém pode assumir. */
  public static TaskCandidates nobody() {
    return new TaskCandidates(List.of());
  }

  /** Os candidatos gravados com essas chaves. */
  public static TaskCandidates ofKeys(List<String> keys) {
    List<TaskAssignee> assignees = new ArrayList<>();
    for (String key : keys) {
      assignees.add(TaskAssignee.ofKey(key));
    }
    return new TaskCandidates(assignees);
  }

  public boolean isEmpty() {
    return assignees.isEmpty();
  }

  /** Recusa a indicação que não diz ninguém. */
  void requireSomeone() {
    if (isEmpty()) {
      throw TaskError.invalidInput(NONE);
    }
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
