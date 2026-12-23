package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.lessThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * O trace de um pedido no serviço no ar: o contexto recebido, o repassado ao
 * {@code access}, a linha de log e o Collector que recebe o envio e nunca
 * responde.
 */
@QuarkusTest
@TestProfile(TracingTest.TracedProfile.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TracingTest {

  private static final String RUNS = "/v1/workspaces/w-1/runs";
  private static final String PARENT_ID = "b7ad6b7169203331";
  private static final Logger ACCESS_LOG = Logger
      .getLogger("io.quarkus.http.access-log");

  @Inject
  RecordedSpans recorded;

  @ConfigProperty(name = "quarkus.rest-client.access.url")
  String accessUrl;

  private final BlockingQueue<Line> lines = new LinkedBlockingQueue<>();
  private final Handler capture = new LineCapture(lines);

  record Line(String requestId, String traceId) {
  }

  @BeforeEach
  void captureTheRequestLines() {
    ACCESS_LOG.addHandler(capture);
  }

  @AfterEach
  void stopCapturing() {
    ACCESS_LOG.removeHandler(capture);
  }

  @Test
  void passesTheReceivedTraceToTheAccessWithoutStateOrBaggage() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("tracestate", "vendor=1").header("baggage", "pessoa=ana").when()
        .get(RUNS).then()
        .statusCode(200);

    SpanData server = spanOfKind(traceId, SpanKind.SERVER);
    assertEquals(PARENT_ID, server.getParentSpanId());
    assertTrue(server.getParentSpanContext().getTraceState().isEmpty());
    SpanData client = spanOfKind(traceId, SpanKind.CLIENT);
    assertEquals(
        "00-" + traceId + "-" + client.getSpanId() + "-01|null|null",
        receivedByTheAccess(traceId));
  }

  @Test
  void writesTheTraceIdAndTheRequestIdInTheRequestLine()
      throws InterruptedException {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("X-Request-Id", "req-trace").when().get(RUNS).then()
        .statusCode(200);

    Line line = lines.poll(5, TimeUnit.SECONDS);
    assertNotNull(line, "o pedido não deixou linha no log de acesso");
    assertEquals(new Line("req-trace", traceId), line);
  }

  @Test
  void recordsNoSpanWhenTheCallerDidNotSampleTheTrace() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "00")).when().get(RUNS)
        .then().statusCode(200);

    assertTrue(receivedByTheAccess(traceId).startsWith("00-" + traceId));
    pause();
    assertEquals(List.of(), recorded.ofTrace(traceId));
  }

  @Test
  void keepsTheHealthCheckWithoutSpan() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01")).when()
        .get("/health/ready");

    pause();
    assertEquals(List.of(), recorded.ofTrace(traceId));
  }

  @Test
  void keepsTheTokenTheHeadersAndTheBodyOutOfTheSpans() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("Authorization", "Bearer segredo-do-token")
        .header("Cookie", "sessao=segredo-do-cookie")
        .header("X-Proof", "segredo-no-cabecalho")
        .contentType("application/json")
        .body("{\"cardId\":\"segredo-no-corpo\"}").when().post(RUNS);

    spanOfKind(traceId, SpanKind.SERVER);
    for (SpanData span : recorded.ofTrace(traceId)) {
      String content = span.getName() + span.getAttributes() + span.getEvents()
          + span.getStatus();
      assertFalse(content.contains("segredo"), content);
    }
  }

  @Test
  void answersInTimeWhileTheCollectorHoldsTheExport() {
    given().when().get(RUNS).then().statusCode(200);
    waitForAnExport();

    given().when().get(RUNS).then().statusCode(200).time(lessThan(3_000L));
  }

  private void waitForAnExport() {
    long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    while (System.nanoTime() < deadline) {
      if (!"0".equals(
          given().when().get(URI.create(accessUrl + "/exports")).asString())) {
        return;
      }
      pause();
    }
    throw new AssertionError("nenhum envio chegou ao Collector");
  }

  private SpanData spanOfKind(String traceId, SpanKind kind) {
    long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    while (System.nanoTime() < deadline) {
      for (SpanData span : recorded.ofTrace(traceId)) {
        if (span.getKind() == kind) {
          return span;
        }
      }
      pause();
    }
    throw new AssertionError("sem span " + kind + " em " + recorded.all());
  }

  private static void pause() {
    try {
      Thread.sleep(300);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private String receivedByTheAccess(String traceId) {
    return Stream
        .of(given().when().get(URI.create(accessUrl + "/received")).asString()
            .split(","))
        .filter(call -> call.contains(traceId)).findFirst().orElse("");
  }

  private static String newTraceId() {
    byte[] bytes = new byte[16];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static String traceparent(String traceId, String flags) {
    return "00-" + traceId + "-" + PARENT_ID + "-" + flags;
  }

  private static final class LineCapture extends ExtHandler {

    private final BlockingQueue<Line> lines;

    LineCapture(BlockingQueue<Line> lines) {
      this.lines = lines;
    }

    @Override
    protected void doPublish(ExtLogRecord line) {
      lines.add(new Line(line.getMdc("requestId"), line.getMdc("traceId")));
    }
  }

  /**
   * Um {@code access} de mentira, por HTTP, que guarda o contexto de cada
   * chamada. No mesmo endereço, um Collector que conta os envios e não responde.
   *
   * <p>
   * WHY: o perfil e a classe de teste são carregados por class loaders
   * diferentes; o teste lê as chamadas pela rota {@code /received}.
   */
  static final class FakeAccess {

    private final List<String> received = new CopyOnWriteArrayList<>();
    private final AtomicInteger exports = new AtomicInteger();

    static String serve() {
      FakeAccess access = new FakeAccess();
      try {
        HttpServer server = HttpServer.create(
            new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/me", access::answerTheCaller);
        server.createContext("/received", access::tellAndForget);
        server.createContext("/v1/traces", access::holdTheExport);
        server.createContext("/exports", access::tellTheExports);
        server.start();
        return "http://localhost:" + server.getAddress().getPort();
      } catch (IOException failure) {
        throw new UncheckedIOException(failure);
      }
    }

    private void answerTheCaller(HttpExchange exchange) throws IOException {
      received.add(exchange.getRequestHeaders().getFirst("traceparent") + "|"
          + exchange.getRequestHeaders().getFirst("tracestate") + "|"
          + exchange.getRequestHeaders().getFirst("baggage"));
      reply(exchange, "application/json",
          "{\"id\":\"p-ana\",\"workspaces\":[{\"id\":\"w-1\","
              + "\"permissions\":[\"executions:read\"]}]}");
    }

    private void tellAndForget(HttpExchange exchange) throws IOException {
      String calls = String.join(",", received);
      received.clear();
      reply(exchange, "text/plain", calls);
    }

    private void holdTheExport(HttpExchange exchange) {
      exports.incrementAndGet();
    }

    private void tellTheExports(HttpExchange exchange) throws IOException {
      reply(exchange, "text/plain", exports.toString());
    }

    private static void reply(HttpExchange exchange, String type, String body)
        throws IOException {
      byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", type);
      exchange.sendResponseHeaders(200, bytes.length);
      exchange.getResponseBody().write(bytes);
      exchange.close();
    }
  }

  /** Liga o tracing e aponta o envio e o cliente REST para o servidor falso. */
  public static class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      String access = FakeAccess.serve();
      return Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", access,
          "quarkus.otel.bsp.schedule.delay", "100ms",
          "quarkus.rest-client.access.url", access);
    }
  }
}
