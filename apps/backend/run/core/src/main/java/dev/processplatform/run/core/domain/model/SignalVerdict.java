package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * O que o motor fez com o sinal: entregou à espera, ou recusou, porque a
 * execução já foi encerrada ({@code run_closed}) ou porque a ativação já não
 * espera aquele sinal ({@code activation_not_waiting}).
 */
public sealed interface SignalVerdict {

  record Accepted() implements SignalVerdict {
  }

  record Rejected(Reason reason) implements SignalVerdict {

    public enum Reason {
      RUN_CLOSED("run_closed"),
      ACTIVATION_NOT_WAITING("activation_not_waiting");

      private final String value;

      Reason(String value) {
        this.value = value;
      }

      public String value() {
        return value;
      }
    }

    public Rejected {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
