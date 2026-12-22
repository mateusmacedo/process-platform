package dev.processplatform.board.core.domain.model;

import java.util.Optional;

/**
 * O que a pessoa fez na etapa da tarefa, pelo {@code task.decided.v1}:
 * concluiu ({@code complete}), escolheu por onde seguir ({@code choose}) ou
 * acionou uma exceção presa à etapa ({@code raise}).
 */
public enum TaskAction {
  COMPLETE("complete"),
  CHOOSE("choose"),
  RAISE("raise");

  private final String value;

  TaskAction(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /**
   * Diz se a ação termina o trabalho da etapa: concluir e escolher terminam;
   * a exceção acionada não, porque o trabalho do filho continua.
   */
  public boolean finishesWork() {
    return this != RAISE;
  }

  public static Optional<TaskAction> of(String value) {
    for (TaskAction action : values()) {
      if (action.value.equals(value)) {
        return Optional.of(action);
      }
    }
    return Optional.empty();
  }
}
