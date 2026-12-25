package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que o motor fez com a mensagem endereçada a uma ativação: entregou, com
 * os campos da carga que não são do tipo declarado, que ficam de fora, ou
 * recusou, porque a execução já foi encerrada ({@code run_closed}), porque a
 * ativação já não espera aquela mensagem ({@code activation_not_waiting}),
 * porque ela leva outro valor numa chave de correlação que a execução já tem
 * ({@code correlation_mismatch}) ou porque não traz o valor de uma chave que
 * deveria levar ({@code key_not_extracted}).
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
      ACTIVATION_NOT_WAITING("activation_not_waiting"),
      CORRELATION_MISMATCH("correlation_mismatch"),
      KEY_NOT_EXTRACTED("key_not_extracted");

      private final String value;

      Reason(String value) {
        this.value = value;
      }

      public String value() {
        return value;
      }

      /** A recusa pelas chaves de correlação, que pede a atenção de alguém. */
      public boolean byCorrelation() {
        return this == CORRELATION_MISMATCH || this == KEY_NOT_EXTRACTED;
      }
    }

    public Rejected {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
