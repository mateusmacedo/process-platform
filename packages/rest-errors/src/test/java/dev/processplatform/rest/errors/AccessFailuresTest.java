package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.core.JsonParseException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

class AccessFailuresTest {

  private static final String DENIED = "Você não tem permissão para fazer isso neste espaço de trabalho";
  private static final String UNAVAILABLE = "Não foi possível conferir suas permissões agora. "
      + "Tente de novo em instantes.";

  private static Response answer(int status, String body) {
    Response response = mock(Response.class);
    when(response.getStatus()).thenReturn(status);
    when(response.getStatusInfo())
        .thenReturn(Response.Status.fromStatusCode(status));
    when(response.readEntity(String.class)).thenReturn(body);
    return response;
  }

  private static String coded(String code) {
    return "{\"error\":{\"code\":\"" + code
        + "\",\"message\":\"segredo\",\"requestId\":\"req-access\"}}";
  }

  private static AccessRefused translated(Throwable failure) {
    AccessRefused refused = assertInstanceOf(AccessRefused.class,
        AccessFailures.translated(failure));
    assertSame(failure, refused.getCause());
    return refused;
  }

  private static AccessRefused refusedWith(int status, String body) {
    return translated(new WebApplicationException(answer(status, body)));
  }

  private static void assertRefusal(AccessRefused refused, int status,
      String code, String message, String reason) {
    assertEquals(status, refused.status());
    assertEquals(code, refused.code());
    assertEquals(message, refused.getMessage());
    assertEquals(reason, refused.reason());
  }

  @Test
  void anExpiredSessionIsUnauthenticated() {
    assertRefusal(refusedWith(401, coded("unauthenticated")), 401,
        "unauthenticated", "Sua sessão expirou. Entre de novo.", "status_401");
  }

  @Test
  void aRefusedPersonKeepsOnlyTheCodeOfTheAccess() {
    AccessRefused refused = refusedWith(403, coded("missing_permission"));

    assertRefusal(refused, 403, "missing_permission", DENIED, "status_403");
    assertFalse(refused.getMessage().contains("segredo"));
    assertFalse(refused.getMessage().contains("req-access"));
  }

  @Test
  void aDeactivatedPersonIsToldSo() {
    assertRefusal(refusedWith(403, coded("person_inactive")), 403,
        "person_inactive", "Seu acesso está desativado.", "status_403");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "<html>segredo</html>", "{}",
      "{\"error\":{\"code\":\"Segredo 123\"}}"})
  void aRefusalWithoutAUsableCodeIsForbidden(String body) {
    assertRefusal(refusedWith(403, body), 403, "forbidden", DENIED,
        "status_403");
  }

  @Test
  void aRefusalWhoseBodyCannotBeReadIsForbidden() {
    Response response = answer(403, null);
    when(response.readEntity(String.class))
        .thenThrow(new IllegalStateException("fechado"));

    assertRefusal(translated(new WebApplicationException(response)), 403,
        "forbidden", DENIED, "status_403");
  }

  @Test
  void aPersonTheAccessDoesNotKnowIsForbidden() {
    assertRefusal(refusedWith(404, coded("not_found")), 403, "forbidden",
        DENIED, "status_404");
  }

  @ParameterizedTest
  @CsvSource({"400, status_400", "500, status_500", "502, status_502",
      "503, status_503", "504, status_504"})
  void anyOtherStatusIsUnavailable(int status, String reason) {
    AccessRefused refused = refusedWith(status, coded("internal"));

    assertRefusal(refused, 503, "access_unavailable", UNAVAILABLE, reason);
  }

  @Test
  void anUnreadableAnswerIsNamedByTheReadingFailure() {
    WebApplicationException unreadable = new WebApplicationException(
        new JsonParseException(null, "segredo"), answer(200, "segredo"));

    assertRefusal(translated(unreadable), 503, "access_unavailable",
        UNAVAILABLE, "JsonParseException");
  }

  @Test
  void aGoodStatusWithoutACauseIsNamedByTheStatus() {
    assertRefusal(refusedWith(200, ""), 503, "access_unavailable", UNAVAILABLE,
        "status_200");
  }

  @Test
  void aFailureWithoutAnAnswerIsUnavailable() {
    assertRefusal(translated(new ConnectException("segredo")), 503,
        "access_unavailable", UNAVAILABLE, "ConnectException");
    assertRefusal(translated(new TimeoutException("segredo")), 503,
        "access_unavailable", UNAVAILABLE, "TimeoutException");
    assertRefusal(
        translated(new ProcessingException(new ConnectException("segredo"))),
        503, "access_unavailable", UNAVAILABLE, "ProcessingException");
  }
}
