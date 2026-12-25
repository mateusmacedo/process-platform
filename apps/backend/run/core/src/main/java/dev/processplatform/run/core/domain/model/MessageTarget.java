package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/** A espera a que uma mensagem é entregue: a execução e a ativação dela. */
public record MessageTarget(RunId run, ActivationId activation) {

  public MessageTarget {
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(activation, "activation");
  }
}
