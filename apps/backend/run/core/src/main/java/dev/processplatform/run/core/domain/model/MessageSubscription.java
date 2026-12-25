package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * Uma ativação da execução à espera de uma mensagem do processo: a ficha, o
 * endereço da etapa e o nome da mensagem.
 */
public record MessageSubscription(String step, String token, String message) {

  public MessageSubscription {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
    Texts.require(message, "o nome da mensagem");
  }

  boolean serves(ActivationId activation, String messageName) {
    return token.equals(activation.value()) && message.equals(messageName);
  }
}
