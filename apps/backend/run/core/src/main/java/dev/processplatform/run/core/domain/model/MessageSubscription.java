package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion;

/**
 * Uma ativação da execução à espera de uma mensagem do processo: a ficha, o
 * endereço da etapa, o nome da mensagem e o que a espera exige das chaves de
 * correlação dela.
 *
 * <p>
 * NOTE: sem {@code keys}, a mensagem não leva chave nesse processo, e a espera
 * casa só pelo nome.
 */
public record MessageSubscription(String step, String token, String message,
    List<AwaitedKey> keys) {

  public MessageSubscription {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
    Texts.require(message, "o nome da mensagem");
    keys = List.copyOf(keys);
  }

  /** A espera que casa só pelo nome. */
  public MessageSubscription(String step, String token, String message) {
    this(step, token, message, List.of());
  }

  /** O que o casamento confere, sem o dono de cada valor. */
  public List<RunKeyCriterion> criteria() {
    return keys.stream().map(AwaitedKey::criterion).toList();
  }

  boolean serves(ActivationId activation, String messageName) {
    return token.equals(activation.value()) && message.equals(messageName);
  }

  /** A mesma ativação à espera da mesma mensagem, com quaisquer chaves. */
  boolean isSameWaitAs(MessageSubscription other) {
    return step.equals(other.step) && token.equals(other.token)
        && message.equals(other.message);
  }
}
