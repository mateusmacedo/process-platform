package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Uma ativação à escuta de um sinal: o endereço da etapa, a ficha e o nome do
 * sinal.
 *
 * <p>
 * NOTE: {@code signal} é {@code null} na captura sem {@code signalRef}, que
 * pega qualquer sinal.
 */
public record RunSubscription(String step, String token, String signal) {

  public RunSubscription {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
  }

  public boolean hears(String name) {
    return signal == null || signal.equals(name);
  }
}
