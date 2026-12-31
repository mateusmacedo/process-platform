package dev.processplatform.assistance.adapters.out.rest;

import java.time.Duration;
import java.util.Set;
import java.util.function.Function;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;

/**
 * As consultas de "Explicar caminho" e de "Ajudar a preencher": com o token de quem pede, sem credencial
 * própria, com prazo por chamada e a recusa do dono na língua do núcleo.
 */
@ApplicationScoped
public class ExplanationQueries {

  private static final Logger LOG = Logger
      .getLogger(ExplanationQueries.class);
  private static final String SOURCE_FAILED = "Source query failed service=%s reason=%s";
  private static final String SOURCE_CUT = "Source query cut service=%s reason=cancelled";
  private static final Duration PER_CALL = Duration.ofSeconds(3);
  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final Set<Integer> EXPECTED_STATUSES = Set.of(FORBIDDEN,
      NOT_FOUND);
  private static final String UNREADABLE_BODY = "unreadable_body";

  private final JsonWebToken token;

  ExplanationQueries(JsonWebToken token) {
    this.token = token;
  }

  <T> Uni<T> ask(String service, Function<String, Uni<T>> query) {
    return inCoreTerms(asked(service, query));
  }

  /**
   * A consulta de uma fonte sem a qual a explicação segue. O motivo da falha
   * fica só no log, pelo tipo dela, sem a mensagem, e vale também para a
   * resposta que não se entende: a leitura dela vai dentro de {@code query}. O
   * cancelamento é o corte pelo prazo do pedido, que alcança também a fonte já
   * lida em parte, e não é falha.
   */
  <T> Uni<T> askSource(String service, Function<String, Uni<T>> query) {
    return inCoreTerms(asked(service, query)
        .onFailure().invoke(failure -> logFailure(service, failure))
        .onCancellation().invoke(() -> LOG.infof(SOURCE_CUT, service)));
  }

  private <T> Uni<T> asked(String service, Function<String, Uni<T>> query) {
    return Uni.createFrom().deferred(() -> {
      String caller = "Bearer " + token.getRawToken();
      return UnansweredQueries
          .askedAgain(service, () -> query.apply(caller));
    }).ifNoItem().after(PER_CALL).fail();
  }

  private static <T> Uni<T> inCoreTerms(Uni<T> asked) {
    return asked.onFailure(WebApplicationException.class)
        .transform(ExplanationQueries::translated);
  }

  private static void logFailure(String service, Throwable failure) {
    LOG.logf(isExpectedAnswer(failure) ? Logger.Level.INFO : Logger.Level.WARN,
        SOURCE_FAILED, service, reasonOf(failure));
  }

  // WHY: o corpo que não é JSON chega de duas formas: como falha com o status
  // de sucesso, quando nem começa a ser lido, e como erro do Jackson, quando
  // quebra no meio.
  private static String reasonOf(Throwable failure) {
    if (failure instanceof JsonProcessingException) {
      return UNREADABLE_BODY;
    }
    if (failure instanceof WebApplicationException refused) {
      int status = refused.getResponse().getStatus();
      return status < BAD_REQUEST ? UNREADABLE_BODY : "status_" + status;
    }
    return failure.getClass().getSimpleName();
  }

  // WHY: a recusa e o que não existe são respostas esperadas do dono.
  private static boolean isExpectedAnswer(Throwable failure) {
    return failure instanceof WebApplicationException refused
        && EXPECTED_STATUSES.contains(refused.getResponse().getStatus());
  }

  private static Throwable translated(Throwable failure) {
    return switch (((WebApplicationException) failure).getResponse()
        .getStatus()) {
      case FORBIDDEN -> AssistanceError.forbidden();
      case NOT_FOUND -> AssistanceError.notFound();
      default -> failure;
    };
  }
}
