package dev.processplatform.inference.langchain4j;

import dev.langchain4j.exception.HttpException;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.TurnStatus;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;
import org.jboss.logging.Logger;

/**
 * Traduz a falha do fornecedor para o estado da volta e a registra.
 *
 * <p>
 * NOTE: a mensagem da falha nunca vai ao log, porque a do erro HTTP é o corpo
 * da resposta.
 */
final class ProviderFailures {

  static final String UNKNOWN = "UNKNOWN";
  static final String NO_HTTP_STATUS = "none";

  private static final Logger LOG = Logger.getLogger(ProviderFailures.class);

  private static final int MAX_CAUSES = 16;
  private static final int REDIRECTION = 300;
  private static final int UNAUTHORIZED = 401;
  private static final int FORBIDDEN = 403;
  private static final int REQUEST_TIMEOUT = 408;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVER_ERROR = 500;

  private ProviderFailures() {
  }

  /**
   * Vazio quando não dá para afirmar que nada foi gerado: a volta termina sem
   * {@code TurnEnded} e a reserva fica.
   */
  static Optional<TurnStatus> status(InferenceProvider provider,
      Throwable failure) {
    OptionalInt http = httpStatus(failure);
    Optional<TurnStatus> status = http.isPresent()
        ? ofHttp(http.getAsInt())
        : ofConnection(failure);
    warn(provider, status.map(TurnStatus::name).orElse(UNKNOWN),
        http.isPresent()
            ? String.valueOf(http.getAsInt())
            : NO_HTTP_STATUS,
        failure.getClass().getSimpleName());
    return status;
  }

  static OptionalInt httpStatus(Throwable failure) {
    return causes(failure).filter(HttpException.class::isInstance)
        .mapToInt(cause -> ((HttpException) cause).statusCode())
        .findFirst();
  }

  static boolean rejectsTheKey(int httpStatus) {
    return httpStatus == UNAUTHORIZED || httpStatus == FORBIDDEN;
  }

  static void warn(InferenceProvider provider, String status,
      String httpStatus, String cause) {
    LOG.warnf(
        "Provider failed provider=%s status=%s httpStatus=%s cause=%s",
        provider.value(), status, httpStatus, cause);
  }

  // WHY: o redirecionamento não é seguido e diz que o endereço está errado; o
  // 408 diz que o fornecedor não recebeu o pedido inteiro.
  private static Optional<TurnStatus> ofHttp(int status) {
    if (status == TOO_MANY_REQUESTS) {
      return Optional.of(TurnStatus.LIMITED);
    }
    if (status >= SERVER_ERROR || status == REQUEST_TIMEOUT) {
      return Optional.of(TurnStatus.UNAVAILABLE);
    }
    if (status >= REDIRECTION) {
      return Optional.of(TurnStatus.MISCONFIGURED);
    }
    return Optional.empty();
  }

  // WHY: só a falha anterior ao envio garante que nada foi gerado; um erro de
  // E/S qualquer pode ter vindo depois do pedido.
  private static Optional<TurnStatus> ofConnection(Throwable failure) {
    boolean neverSent = causes(failure)
        .anyMatch(cause -> cause instanceof ConnectException
            || cause instanceof HttpConnectTimeoutException
            || cause instanceof UnknownHostException
            || cause instanceof UnresolvedAddressException);
    return neverSent
        ? Optional.of(TurnStatus.UNAVAILABLE)
        : Optional.empty();
  }

  private static Stream<Throwable> causes(Throwable failure) {
    return Stream.iterate(failure, Objects::nonNull, Throwable::getCause)
        .limit(MAX_CAUSES);
  }
}
