package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/**
 * O id do pedido no serviço no ar, com o cliente REST de verdade: a linha de
 * log do pedido e o cabeçalho que chega ao {@code access}. O comportamento vem
 * da lib {@code rest-errors} e vale para toda API que a usa.
 */
@QuarkusTest
@TestProfile(FakeAccessProfile.class)
class RequestCorrelationTest {

  private static final String MINE = "/v1/workspaces/w-1/me/tasks";
  private static final Logger ACCESS_LOG = Logger
      .getLogger("io.quarkus.http.access-log");

  @ConfigProperty(name = "quarkus.rest-client.access.url")
  String accessUrl;

  private final BlockingQueue<Line> lines = new LinkedBlockingQueue<>();
  private final Handler capture = new LineCapture(lines);

  record Line(String text, String requestId) {
  }

  @BeforeEach
  void captureTheRequestLines() {
    receivedByTheAccess();
    ACCESS_LOG.addHandler(capture);
  }

  @AfterEach
  void stopCapturing() {
    ACCESS_LOG.removeHandler(capture);
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
  void logsOneLineWithTheReceivedIdAndTheTemplateOfTheRoute() {
    given().header("X-Request-Id", "req-1").queryParam("state", "open").when()
        .get(MINE).then().statusCode(200);

    Line line = nextLine();
    assertTrue(line.text().matches("request_completed method=GET"
        + " route=/v1/workspaces/\\{workspaceId}/me/tasks status=200"
        + " durationMs=\\d+"), line.text());
    assertEquals("req-1", line.requestId());
    assertTrue(lines.isEmpty());
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
  void passesTheReceivedIdToEveryCallOfTheRequest() {
    given().header("X-Request-Id", "req-1").when().get(MINE).then()
        .statusCode(200);

    assertEquals(List.of("req-1", "req-1"), receivedByTheAccess());
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
  void passesTheGeneratedIdWhenTheRequestHasNone() {
    given().when().get(MINE).then().statusCode(200);

    String generated = nextLine().requestId();
    assertNotNull(generated);
    assertEquals(List.of(generated, generated), receivedByTheAccess());
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
  void replacesAnIdOutsideTheFormatEverywhere() {
    String forged = "a".repeat(65);

    given().header("X-Request-Id", forged).when().get(MINE).then()
        .statusCode(200);

    String generated = nextLine().requestId();
    assertNotEquals(forged, generated);
    assertEquals(List.of(generated, generated), receivedByTheAccess());
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
  void givesTheErrorBodyTheIdOfTheLog() {
    String inTheBody = given().when()
        .get("/v1/workspaces/w-other/me/tasks").then().statusCode(403)
        .extract().path("error.requestId");

    assertEquals(inTheBody, nextLine().requestId());
  }

  @Test
  void doesNotCarryTheIdToTheNextRequest() {
    given().header("X-Request-Id", "req-1").when().get(MINE);
    given().when().get(MINE);

    assertEquals("req-1", nextLine().requestId());
    assertNotEquals("req-1", nextLine().requestId());
  }

  @Test
  void logsARefusedTokenWithoutTheTokenOrThePath() {
    given().header("X-Request-Id", "req-1")
        .header("Authorization", "Bearer segredo-do-token").when().get(MINE)
        .then().statusCode(401);

    Line line = nextLine();
    assertTrue(line.text().contains(" route=unmatched status=401 "),
        line.text());
    assertFalse(line.text().contains("segredo"));
    assertFalse(line.text().contains("w-1"));
    assertEquals("req-1", line.requestId());
  }

  @Test
  void logsAnUnknownPathWithoutItsText() {
    given().when().get("/nada/segredo?token=abc").then().statusCode(404);

    assertTrue(nextLine().text().contains(" route=unmatched status=404 "));
  }

  @Test
  void leavesTheHealthCheckOut() {
    given().when().get("/health").then().statusCode(200).body("status",
        is("UP"));
    given().header("X-Request-Id", "after-health").when().get(MINE);

    assertEquals("after-health", nextLine().requestId());
  }

  private Line nextLine() {
    try {
      Line line = lines.poll(5, TimeUnit.SECONDS);
      assertNotNull(line, "o pedido não deixou linha no log de acesso");
      return line;
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  private List<String> receivedByTheAccess() {
    try (HttpClient http = HttpClient.newHttpClient()) {
      String ids = http.send(
          HttpRequest.newBuilder(URI.create(accessUrl + "/received")).build(),
          HttpResponse.BodyHandlers.ofString()).body();
      return ids.isEmpty() ? List.of() : List.of(ids.split(","));
    } catch (IOException failure) {
      throw new IllegalStateException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  /** NOTE: a fila em memória não tem o que descarregar nem fechar. */
  private static final class LineCapture extends Handler {

    private final BlockingQueue<Line> lines;

    LineCapture(BlockingQueue<Line> lines) {
      this.lines = lines;
    }

    @Override
    public void publish(LogRecord logged) {
      ExtLogRecord line = ExtLogRecord.wrap(logged);
      lines.add(new Line(line.getFormattedMessage(),
          line.getMdc("requestId")));
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
  }
}
