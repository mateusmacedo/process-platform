package dev.processplatform.task.core.domain.model;

/**
 * A prioridade da tarefa de pessoa, o {@code taskPriority} da User Task, na
 * escala do WS-HumanTask 1.1: de {@value #HIGHEST}, a mais alta, a
 * {@value #LOWEST}, a mais baixa.
 */
public record TaskPriority(int value) {

  public static final int HIGHEST = 0;
  public static final int LOWEST = 10;

  /** A prioridade da tarefa em que ninguém definiu outra. */
  public static final TaskPriority DEFAULT = new TaskPriority(5);

  public TaskPriority {
    if (value < HIGHEST || value > LOWEST) {
      throw new IllegalArgumentException("a prioridade vai de " + HIGHEST
          + " a " + LOWEST + ": " + value);
    }
  }
}
