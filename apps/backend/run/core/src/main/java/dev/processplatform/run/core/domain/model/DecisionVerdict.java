package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O que o motor fez com a decisão: aceitou, e a execução seguiu, ou recusou,
 * com o motivo que o {@code task} usa para devolver a tarefa.
 */
public sealed interface DecisionVerdict {

  record Accepted() implements DecisionVerdict {
  }

  /**
   * NOTE: {@code message} é a frase do interpretador para a pessoa, e só
   * acompanha a decisão que não serve à etapa ({@code invalid_decision}); os
   * outros motivos dizem tudo sozinhos.
   */
  record Rejected(Reason reason, Optional<String> message)
      implements
        DecisionVerdict {

    public enum Reason {
      RUN_PAUSED("run_paused"),
      RUN_CLOSED("run_closed"),
      STEP_ALREADY_RESOLVED("step_already_resolved"),
      INVALID_DECISION("invalid_decision");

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
      message = Texts.optional(message);
    }

    public Rejected(Reason reason) {
      this(reason, Optional.empty());
    }
  }
}
