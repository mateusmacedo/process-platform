package dev.processplatform.task.core.domain.model;

/**
 * Por que o workflow recusou a decisão ({@code run.decision-rejected.v1}): a
 * execução estava pausada ou a decisão não cabe na etapa (a tarefa volta à
 * decisão), ou a execução já estava encerrada ou a etapa já tinha sido
 * resolvida (a tarefa fica superada).
 */
public enum RejectionReason {
  RUN_PAUSED("run_paused"),
  RUN_CLOSED("run_closed"),
  STEP_ALREADY_RESOLVED("step_already_resolved"),
  INVALID_DECISION("invalid_decision");

  private final String value;

  RejectionReason(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** Diz se a recusa devolve a tarefa à decisão da pessoa. */
  public boolean reopens() {
    return this == RUN_PAUSED || this == INVALID_DECISION;
  }
}
