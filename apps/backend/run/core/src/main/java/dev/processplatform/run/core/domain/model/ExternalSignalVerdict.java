package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * O que o run decidiu com um sinal que chegou de fora pela integração
 * ({@code run.external-signal-requested.v1}): entregue ao motor, que o aceita
 * ou o recusa, ou recusado antes dele, sem repetir a mensagem.
 */
public sealed interface ExternalSignalVerdict {

  /** O sinal foi entregue ao motor; o veredito é o dele. */
  record Delivered(SignalVerdict verdict) implements ExternalSignalVerdict {

    public Delivered {
      Objects.requireNonNull(verdict, "verdict");
    }
  }

  /**
   * O sinal não chegou ao motor. Não grava na linha do tempo, porque não há
   * execução ou ativação única para ela; a razão vai para o log do worker.
   */
  record Refused(Reason reason) implements ExternalSignalVerdict {

    public enum Reason {
      RUN_NOT_FOUND("run_not_found"),
      RUN_CLOSED("run_closed"),
      ACTIVATION_NOT_WAITING("activation_not_waiting"),
      ACTIVATION_AMBIGUOUS("activation_ambiguous");

      private final String value;

      Reason(String value) {
        this.value = value;
      }

      public String value() {
        return value;
      }
    }

    public Refused {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
