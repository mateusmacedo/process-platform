package dev.processplatform.run.worker.adapters.in.engine;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeoutException;

import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

/**
 * A falha da consulta ao diretório, com o tipo que diz ao workflow se o
 * {@code access} respondeu: sem resposta (rede, prazo, {@code 401},
 * {@code 429} e {@code 5xx}), o workflow espera por ele; o resto é a resposta
 * dele.
 *
 * <p>
 * INVARIANT: os tipos ficam gravados no histórico; mudar um deles muda o
 * caminho de uma execução aberta.
 */
final class DirectoryFailures {

  static final String UNAVAILABLE = "AccessUnavailable";
  static final String ANSWERED = "AccessAnswered";
  private static final int UNAUTHENTICATED = 401;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVER_ERRORS = 500;

  private DirectoryFailures() {
  }

  static ApplicationFailure of(RuntimeException failure) {
    Optional<String> reason = unavailabilityOf(failure);
    if (reason.isPresent()) {
      return ApplicationFailure.newFailureWithCause(reason.get(), UNAVAILABLE,
          failure);
    }
    return ApplicationFailure.newFailureWithCause(
        "Access did not answer the candidates", ANSWERED, failure);
  }

  /** Por que não deu para perguntar; vazio quando a falha é outra. */
  static Optional<String> unavailability(ActivityFailure failure) {
    if (failure.getCause() instanceof ApplicationFailure cause
        && UNAVAILABLE.equals(cause.getType())) {
      return Optional.of(cause.getOriginalMessage());
    }
    return Optional.empty();
  }

  /**
   * WHY: percorre as causas, porque o {@code await} do Mutiny embrulha a falha
   * verificada, como o {@link TimeoutException}.
   */
  private static Optional<String> unavailabilityOf(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof WebApplicationException answered) {
        return unavailabilityOf(answered.getResponse().getStatus());
      }
      if (cause instanceof TimeoutException
          || cause instanceof io.smallrye.mutiny.TimeoutException) {
        return Optional.of("timeout");
      }
      if (cause instanceof ProcessingException
          || cause instanceof IOException) {
        return Optional.of("network");
      }
    }
    return Optional.empty();
  }

  private static Optional<String> unavailabilityOf(int status) {
    if (status == UNAUTHENTICATED || status == TOO_MANY_REQUESTS
        || status >= SERVER_ERRORS) {
      return Optional.of("status_" + status);
    }
    return Optional.empty();
  }
}
