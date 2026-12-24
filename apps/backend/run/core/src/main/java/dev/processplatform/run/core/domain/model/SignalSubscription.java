package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * Uma ativação da execução à escuta de um sinal: a ficha, o endereço da etapa
 * e o nome do sinal.
 *
 * <p>
 * NOTE: {@code signal} é {@code null} na captura sem sinal indicado, que pega
 * qualquer sinal.
 */
public record SignalSubscription(String step, String token, String signal) {

  public SignalSubscription {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
  }
}
