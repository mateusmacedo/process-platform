package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Quem, na execução, espera uma mensagem: a inscrição, o nome da etapa e,
 * quando não é a própria etapa que a espera, a borda presa a ela.
 *
 * <p>
 * NOTE: {@code requestedAt} é o instante em que a API registrou a última
 * mensagem para esta espera, o que o recibo dela mostra.
 */
public record MessageListener(MessageSubscription subscription,
    String stepName, Optional<TaskForm.ExceptionOption> exception,
    Optional<Instant> requestedAt) {

  public MessageListener {
    Objects.requireNonNull(subscription, "subscription");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(exception, "exception");
    Objects.requireNonNull(requestedAt, "requestedAt");
  }

  /** A espera que ainda não teve mensagem registrada pela API. */
  public MessageListener(MessageSubscription subscription, String stepName,
      Optional<TaskForm.ExceptionOption> exception) {
    this(subscription, stepName, exception, Optional.empty());
  }

  MessageListener requested(Instant at) {
    return new MessageListener(subscription, stepName, exception,
        Optional.of(at));
  }

  /** A mesma espera, com a última mensagem registrada em {@code known}. */
  MessageListener continuing(MessageListener known) {
    return new MessageListener(subscription, stepName, exception,
        known.requestedAt);
  }

  boolean sameWaitAs(MessageListener other) {
    return subscription.isSameWaitAs(other.subscription)
        && stepName.equals(other.stepName)
        && exception.equals(other.exception);
  }
}
