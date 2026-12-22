package dev.processplatform.run.core.domain.model;

/**
 * A execução; a filha tem o id da mãe e o da ativação que a iniciou,
 * {@code <runId da mãe>.<ativação>}, o mesmo para a mesma ativação, como o
 * {@code workflowId} determinístico do motor (ADR 0043).
 */
public record RunId(String value) {

  private static final String CHILD_SEPARATOR = ".";

  public RunId {
    Texts.require(value, "o id da execução");
  }

  public static RunId childOf(RunId parent, ActivationId activation) {
    return new RunId(parent.value() + CHILD_SEPARATOR + activation.value());
  }
}
