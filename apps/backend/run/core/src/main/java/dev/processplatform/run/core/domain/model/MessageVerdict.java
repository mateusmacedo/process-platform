package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que o motor fez com a mensagem endereçada a uma ativação: entregou, com
 * os campos da carga que não são do tipo declarado, que ficam de fora, ou
 * recusou, porque a execução já foi encerrada ({@code run_closed}) ou porque a
 * ativação já não espera aquela mensagem ({@code activation_not_waiting}).
 */
public sealed interface MessageVerdict {

  record Accepted(List<String> mismatchedFields) implements MessageVerdict {

    public Accepted {
      mismatchedFields = List.copyOf(mismatchedFields);
    }
  }

  record Rejected(Reason reason) implements MessageVerdict {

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
