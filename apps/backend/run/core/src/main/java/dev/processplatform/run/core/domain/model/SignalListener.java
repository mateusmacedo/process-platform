package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Quem, na execução, escuta um sinal: a inscrição, o nome da etapa e, quando
 * não é a espera da própria etapa, a borda presa a ela.
 */
public record SignalListener(SignalSubscription subscription, String stepName,
    Optional<TaskForm.ExceptionOption> exception) {

  public SignalListener {
    Objects.requireNonNull(subscription, "subscription");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(exception, "exception");
  }

  /** Sem o que só o desenho diz: o endereço da etapa vale como nome dela. */
  public static SignalListener of(SignalSubscription subscription) {
    return new SignalListener(subscription, subscription.step(),
        Optional.empty());
  }
}
