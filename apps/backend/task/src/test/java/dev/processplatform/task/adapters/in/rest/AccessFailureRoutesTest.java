package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;

/**
 * Cada linha da tradução das falhas do {@code access} (#326), com o cliente
 * REST de verdade: o que a pessoa vê, quantas vezes o {@code access} é
 * perguntado, a linha de log e a medida.
 */
@QuarkusTest
@TestProfile(FailingAccessProfile.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
class AccessFailureRoutesTest {

  private static final String MINE = "/v1/workspaces/w-1/me/tasks";

  @ConfigProperty(name = "quarkus.rest-client.access.url")
  String accessUrl;

  private final AccessLines logged = new AccessLines("dev.processplatform");
  private final AccessLines measured = new AccessLines(
      "dev.processplatform.metrics");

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

  @ParameterizedTest
  @CsvSource({"401, 401, unauthenticated", "inactive, 403, person_inactive",
      "404, 403, forbidden", "refused-unreadable, 403, forbidden"})
  void passesTheRefusalOnAndAsksOnce(String scenario, int status,
      String code) {
    theAccessAnswers(scenario);

    Response response = ask();

    assertError(response, status, code);
    assertEquals(1, timesAsked());
    assertAll(
        () -> assertFalse(response.asString().contains("identity_not_found")),
        () -> assertEquals(1, measured.with("RequestRefusals").size()),
        () -> assertEquals(0, measured.with("AccessUnavailable").size()),
        () -> assertEquals(0, logged.with("Access unavailable").size()));
  }

  @ParameterizedTest
  @CsvSource({"500, 1, status_500", "502, 2, status_502",
      "503, 2, status_503", "504, 2, status_504"})
  void answersUnavailableForAServerFailure(String scenario, int asked,
      String reason) {
    theAccessAnswers(scenario);

    Response response = ask();

    assertError(response, 503, "access_unavailable");
    assertEquals(asked, timesAsked());
    assertReportedOnce("reason=" + reason);
  }

  @ParameterizedTest
  @CsvSource({"dropped, 2", "slow, 1"})
  void answersUnavailableWhenNoAnswerArrives(String scenario, int asked) {
    theAccessAnswers(scenario);

    Response response = ask();

    assertError(response, 503, "access_unavailable");
    assertEquals(asked, timesAsked());
    assertReportedOnce("reason=");
  }

  // NOTE: o número de perguntas fica de fora porque depende da exceção que o
  // cliente entrega para o corpo que ele não lê.
  @ParameterizedTest
  @CsvSource({"unreadable"})
  void answersUnavailableForAnUnreadableAnswer(String scenario) {
    theAccessAnswers(scenario);

    Response response = ask();

    assertError(response, 503, "access_unavailable");
    assertReportedOnce("reason=");
  }

  private void theAccessAnswers(String scenario) {
    fromTheAccess("/scenario/" + scenario);
  }

  private int timesAsked() {
    return Integer.parseInt(fromTheAccess("/asked"));
  }

  private String fromTheAccess(String path) {
    try (HttpClient http = HttpClient.newHttpClient()) {
      return http.send(
          HttpRequest.newBuilder(URI.create(accessUrl + path)).build(),
          HttpResponse.BodyHandlers.ofString()).body();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  private static Response ask() {
    return given().header("X-Request-Id", "req-326").when().get(MINE);
  }

  private static void assertError(Response response, int status,
      String code) {
    String body = response.asString();
    assertEquals(status, response.statusCode(), body);
    assertAll(() -> assertEquals(code, response.path("error.code"), body),
        () -> assertEquals("req-326", response.path("error.requestId"), body),
        () -> assertFalse(body.contains("segredo-do-access"), body));
  }

  private void assertReportedOnce(String reason) {
    List<ExtLogRecord> lines = logged.with("Access unavailable");
    assertEquals(1, lines.size(), () -> logged.messages().toString());
    ExtLogRecord line = lines.get(0);
    String text = line.getFormattedMessage();
    assertAll(() -> assertTrue(text.contains("service=task"), text),
        () -> assertTrue(text.contains(reason), text),
        () -> assertTrue(text.contains("req-326")
            || "req-326".equals(line.getMdc("requestId")), text),
        () -> assertFalse(text.contains("Bearer"), text),
        () -> assertFalse(text.contains("segredo-do-access"), text),
        () -> assertEquals(org.jboss.logmanager.Level.WARN.intValue(),
            line.getLevel().intValue()),
        () -> assertEquals(0, logged.with("request_failed").size()),
        () -> assertEquals(1, measured.with("AccessUnavailable").size()));
  }
}
