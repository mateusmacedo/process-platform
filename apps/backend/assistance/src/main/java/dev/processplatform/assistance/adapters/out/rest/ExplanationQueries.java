package dev.processplatform.assistance.adapters.out.rest;

import java.time.Duration;
import java.util.function.Function;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

import org.eclipse.microprofile.jwt.JsonWebToken;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;

/**
 * As consultas de "Explicar caminho" e de "Ajudar a preencher": com o token de quem pede, sem credencial
 * própria, com prazo por chamada e a recusa do dono na língua do núcleo.
 */
@ApplicationScoped
public class ExplanationQueries {

  private static final Duration PER_CALL = Duration.ofSeconds(3);
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;

  private final JsonWebToken token;

  ExplanationQueries(JsonWebToken token) {
    this.token = token;
  }

  <T> Uni<T> ask(String service, Function<String, Uni<T>> query) {
    return Uni.createFrom().deferred(() -> {
      String caller = "Bearer " + token.getRawToken();
      return UnansweredQueries
          .askedAgain(service, () -> query.apply(caller));
    }).ifNoItem().after(PER_CALL).fail()
        .onFailure(WebApplicationException.class)
        .transform(ExplanationQueries::translated);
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
