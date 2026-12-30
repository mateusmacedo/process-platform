package dev.processplatform.machine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

class WorkspaceStatusAnswersTest {

  private static boolean isDeleted(Uni<Void> status) {
    return WorkspaceStatusAnswers.isDeleted(status).await()
        .atMost(Duration.ofSeconds(5));
  }

  private static Uni<Void> refused(int status, String body) {
    Response.ResponseBuilder response = Response.status(status);
    if (body != null) {
      response.entity(body);
    }
    return Uni.createFrom()
        .failure(new WebApplicationException(response.build()));
  }

  @Test
  void answersActiveForTheEmptyResponse() {
    assertFalse(isDeleted(Uni.createFrom().voidItem()));
  }

  @Test
  void answersDeletedForTheNotFoundOfTheAccess() {
    assertTrue(isDeleted(
        refused(404, "{\"error\":{\"code\":\"not_found\"}}")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"error\":{\"code\":\"route_missing\"}}",
      "{\"message\":\"Not Found\"}", "<html>404</html>"})
  void failsForANotFoundThatIsNotTheOneOfTheAccess(String body) {
    Uni<Void> status = refused(404, body);

    assertThrows(WebApplicationException.class, () -> isDeleted(status));
  }

  @Test
  void failsForANotFoundWithoutBody() {
    Uni<Void> status = refused(404, null);

    assertThrows(WebApplicationException.class, () -> isDeleted(status));
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 429, 500, 502, 503})
  void failsForEveryOtherStatus(int code) {
    Uni<Void> status = refused(code,
        "{\"error\":{\"code\":\"not_found\"}}");

    assertThrows(WebApplicationException.class, () -> isDeleted(status));
  }

  @Test
  void keepsTheFailureThatHadNoAnswer() {
    TimeoutException late = new TimeoutException("prazo");

    Uni<Void> unanswered = Uni.createFrom().failure(late);

    RuntimeException failure = assertThrows(RuntimeException.class,
        () -> isDeleted(unanswered));

    assertSame(late, failure.getCause());
    assertEquals("prazo", failure.getCause().getMessage());
  }
}
