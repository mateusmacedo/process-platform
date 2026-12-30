package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.integration.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

/**
 * O que a pessoa vê quando o {@code access} recusa ou não responde (#326). O
 * cliente REST é o falso do Mockito: a recusa é uma
 * {@link WebApplicationException} com o status e, no 403, o corpo de erro que
 * o {@code access} escreve.
 */
@QuarkusTest
@TestProfile(AccessFailureRoutesTest.RealGrants.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class AccessFailureRoutesTest {

  private static final String ROUTE = "/v1/workspaces/w-1/webhooks";
  private static final String REFUSAL_BODY = "{\"error\":{\"code\":"
      + "\"person_inactive\",\"message\":\"segredo-do-access\","
      + "\"requestId\":\"req-access\"}}";

  @InjectMock
  @RestClient
  AccessClient access;

  private final Lines logged = new Lines("dev.processplatform");
  private final Lines measured = new Lines("dev.processplatform.metrics");

  @BeforeEach
  void capture() {
    logged.start();
    measured.start();
  }

  @AfterEach
  void release() {
    logged.stop();
    measured.stop();
  }

  @Test
  void answers401WhenTheSessionNoLongerHoldsAtTheAccess() {
    accessFails(new WebApplicationException(401));

    Response response = ask();

    assertError(response, 401, "unauthenticated");
    verify(access, times(1)).me(anyString());
    assertCountedAsRefusal();
  }

  @Test
  void answers403WithTheCodeOfTheAccessForADeactivatedPerson()
      throws Exception {
    accessFails(refusal(403, REFUSAL_BODY));

    Response response = ask();

    assertError(response, 403, "person_inactive");
    verify(access, times(1)).me(anyString());
    assertCountedAsRefusal();
  }

  @Test
  void answers503AfterAskingAgainWhenTheAccessStaysUnavailable() {
    accessFails(new WebApplicationException(503));

    Response response = ask();

    assertError(response, 503, "access_unavailable");
    verify(access, times(2)).me(anyString());
    assertReportedOnceAsUnavailable("status_503");
  }

  private void accessFails(Throwable failure) {
    when(access.me(anyString()))
        .thenReturn(Uni.createFrom().failure(failure));
  }

  private static Response ask() {
    return given().header("X-Request-Id", "req-326").when().get(ROUTE);
  }

  private static void assertError(Response response, int status,
      String code) {
    String body = response.asString();
    assertEquals(status, response.statusCode(), body);
    assertAll(() -> assertEquals(code, response.path("error.code"), body),
        () -> assertEquals("req-326", response.path("error.requestId"), body),
        () -> assertFalse(body.contains("segredo-do-access"), body));
  }

  private void assertCountedAsRefusal() {
    assertAll(
        () -> assertEquals(1, measured.with("RequestRefusals").size()),
        () -> assertEquals(0, measured.with("AccessUnavailable").size()),
        () -> assertEquals(0, logged.with("Access unavailable").size()));
  }

  private void assertReportedOnceAsUnavailable(String reason) {
    List<ExtLogRecord> lines = logged.with("Access unavailable");
    assertEquals(1, lines.size(), () -> logged.messages().toString());
    ExtLogRecord line = lines.get(0);
    String text = line.getFormattedMessage();
    assertAll(
        () -> assertTrue(text.contains("service=integration"), text),
        () -> assertTrue(text.contains("reason=" + reason), text),
        () -> assertTrue(text.contains("req-326")
            || "req-326".equals(line.getMdc("requestId")), text),
        () -> assertFalse(text.contains("Bearer"), text),
        () -> assertEquals(org.jboss.logmanager.Level.WARN.intValue(),
            line.getLevel().intValue()),
        () -> assertEquals(0, logged.with("request_failed").size()),
        () -> assertEquals(1, measured.with("AccessUnavailable").size()));
  }

  /**
   * WHY: o cliente de verdade lê o corpo da recusa pelo {@code readEntity}; o
   * falso entrega o mesmo corpo como texto ou no tipo que for pedido.
   */
  private static WebApplicationException refusal(int status, String body)
      throws Exception {
    jakarta.ws.rs.core.Response answered = mock(
        jakarta.ws.rs.core.Response.class);
    when(answered.getStatus()).thenReturn(status);
    when(answered.getStatusInfo())
        .thenReturn(jakarta.ws.rs.core.Response.Status.fromStatusCode(status));
    when(answered.hasEntity()).thenReturn(true);
    when(answered.bufferEntity()).thenReturn(true);
    when(answered.getEntity()).thenReturn(body);
    when(answered.readEntity(any(Class.class))).thenAnswer(call -> {
      Class<?> type = call.getArgument(0);
      return type == String.class
          ? body
          : new ObjectMapper().readValue(body, type);
    });
    return new WebApplicationException(answered);
  }

  private static final class Lines extends ExtHandler {

    private final Logger logger;
    private final List<ExtLogRecord> records = new CopyOnWriteArrayList<>();

    Lines(String category) {
      logger = Logger.getLogger(category);
    }

    void start() {
      setLevel(Level.ALL);
      logger.addHandler(this);
    }

    void stop() {
      logger.removeHandler(this);
    }

    List<ExtLogRecord> with(String part) {
      return records.stream()
          .filter(line -> line.getFormattedMessage().contains(part)).toList();
    }

    List<String> messages() {
      return records.stream().map(ExtLogRecord::getFormattedMessage).toList();
    }

    @Override
    protected void doPublish(ExtLogRecord line) {
      line.copyMdc();
      records.add(line);
    }
  }

  /** Tira o falso da porta, para o pedido passar pelo {@code AccessGrants}. */
  public static class RealGrants implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("quarkus.arc.exclude-types",
          InMemoryGrants.class.getName());
    }
  }
}
