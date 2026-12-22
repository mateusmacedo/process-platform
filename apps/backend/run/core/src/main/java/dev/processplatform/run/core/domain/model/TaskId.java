package dev.processplatform.run.core.domain.model;

/**
 * A tarefa de uma ativação: {@code <runId>.<activationId>}, o mesmo para a
 * mesma ativação, para o {@code task} criar uma tarefa só quando a mensagem
 * chega repetida.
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
