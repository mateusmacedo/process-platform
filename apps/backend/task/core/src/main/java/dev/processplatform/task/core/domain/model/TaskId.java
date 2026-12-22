package dev.processplatform.task.core.domain.model;

/**
 * A tarefa de uma ativação: {@code <runId>.<activationId>}, o mesmo para a
 * mesma ativação, para a mensagem repetida não criar outra tarefa.
 */
public record TaskId(String value) {

  private static final String SEPARATOR = ".";

  public TaskId {
    Texts.require(value, "o id da tarefa");
  }

  public static TaskId of(RunId run, ActivationId activation) {
    return new TaskId(run.value() + SEPARATOR + activation.value());
  }
}
