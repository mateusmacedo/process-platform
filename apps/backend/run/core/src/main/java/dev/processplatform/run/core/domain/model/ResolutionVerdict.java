package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O que o motor fez com a resolução de um incidente: aceitou, ou recusou com
 * o motivo e, na resolução que não serve à etapa, a frase do interpretador.
 */
public sealed interface ResolutionVerdict {

  record Accepted() implements ResolutionVerdict {
  }

  record Rejected(Reason reason, Optional<String> message)
      implements
        ResolutionVerdict {

    /**
     * A execução encerrada, a pausada, o incidente que já não está aberto no
     * motor e os valores ou a saída que a etapa não aceita.
     */
    public enum Reason {
      RUN_CLOSED("run_closed"),
      RUN_PAUSED("run_paused"),
      INCIDENT_RESOLVED("incident_resolved"),
      INVALID_RESOLUTION("invalid_resolution");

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
  }
}
