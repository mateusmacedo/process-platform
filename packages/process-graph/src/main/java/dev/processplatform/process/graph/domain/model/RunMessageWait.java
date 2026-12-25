package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Uma ativação à espera de uma mensagem: o endereço da etapa, a ficha, a borda
 * que a espera e o nome da mensagem.
 *
 * <p>
 * NOTE: {@code exception} é {@code null} quando quem espera é a própria etapa.
 */
public record RunMessageWait(String step, String token, String exception,
    String message) {

  public RunMessageWait {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(message, "message");
  }

  /** A mensagem com esse nome serve a esta espera. */
  public boolean awaits(String name) {
    return message.equals(name);
  }
}
