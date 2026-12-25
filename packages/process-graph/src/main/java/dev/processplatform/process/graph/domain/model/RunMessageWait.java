package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Uma ativação à espera de uma mensagem: o endereço da etapa, a ficha, a borda
 * que a espera, o nome da mensagem e o que ela exige das chaves de correlação.
 *
 * <p>
 * NOTE: {@code exception} é {@code null} quando quem espera é a própria etapa.
 * {@code keys} é vazio quando a mensagem não leva chave nesse processo, e então
 * a espera casa só pelo nome; nos demais, o casamento é de
 * {@link MessageCorrelation}.
 */
public record RunMessageWait(String step, String token, String exception,
    String message, List<RunKeyCriterion> keys) {

  public RunMessageWait {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(message, "message");
    keys = List.copyOf(keys);
  }

  /** A espera que casa só pelo nome. */
  public RunMessageWait(String step, String token, String exception,
      String message) {
    this(step, token, exception, message, List.of());
  }

  /** A mensagem com esse nome serve a esta espera. */
  public boolean awaits(String name) {
    return message.equals(name);
  }

  /** A mesma ativação à espera da mesma mensagem, com quaisquer chaves. */
  public boolean isSameWaitAs(RunMessageWait other) {
    return step.equals(other.step) && token.equals(other.token)
        && Objects.equals(exception, other.exception)
        && message.equals(other.message);
  }
}
