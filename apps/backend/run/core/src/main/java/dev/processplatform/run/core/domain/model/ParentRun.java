package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * A execução mãe de uma execução filha e a ativação da etapa de subprocesso
 * que a iniciou (ADR 0043).
 */
public record ParentRun(RunId run, ActivationId activation) {

  public ParentRun {
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(activation, "activation");
  }
}
