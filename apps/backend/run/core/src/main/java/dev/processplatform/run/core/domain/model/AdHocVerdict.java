package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * O que o motor fez com o pedido sobre uma tarefa avulsa: aplicou, ou recusou,
 * porque a execução já foi encerrada ({@code run_closed}), está pausada
 * ({@code run_paused}) ou porque a tarefa a cancelar já não está aberta
 * ({@code activation_not_waiting}).
 */
public sealed interface AdHocVerdict {

  record Accepted() implements AdHocVerdict {
  }

  record Rejected(Reason reason) implements AdHocVerdict {

    public enum Reason {
      RUN_CLOSED("run_closed"),
      RUN_PAUSED("run_paused"),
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
