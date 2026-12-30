package dev.processplatform.run.adapters.in.rest;

import static dev.processplatform.tracing.fixtures.Traces.PARENT_ID;
import static dev.processplatform.tracing.fixtures.Traces.newTraceId;
import static dev.processplatform.tracing.fixtures.Traces.traceparent;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.lessThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.tracing.fixtures.FakeAccess;
import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import dev.processplatform.tracing.fixtures.RequestLines;
import dev.processplatform.tracing.fixtures.Traces;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.config.inject.ConfigProperty;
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

  @Inject
  RecordedSpans recorded;

  @ConfigProperty(name = "quarkus.rest-client.access.url")
  String accessUrl;

  private RequestLines lines;

  @BeforeEach
  void captureTheRequestLines() {
    lines = RequestLines.capture();
  }

  @AfterEach
  void stopCapturing() {
    lines.release();
  }

  @Test
  void passesTheReceivedTraceToTheAccessWithoutStateOrBaggage() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("tracestate", "vendor=1").header("baggage", "pessoa=ana").when()
        .get(RUNS).then()
        .statusCode(200);

    SpanData server = recorded.await(traceId, SpanKind.SERVER);
    assertEquals(PARENT_ID, server.getParentSpanId());
    assertTrue(recorded.asProduced(server).getParentSpanContext()
        .getTraceState().isEmpty());
    assertEquals("GET /v1/workspaces/{workspaceId}/runs", server.getName());
    SpanData client = recorded.await(traceId, SpanKind.CLIENT);
    assertEquals(
        "00-" + traceId + "-" + client.getSpanId() + "-01|null|null",
        FakeAccess.received(accessUrl, traceId));
  }

  @Test
  void writesTheTraceIdAndTheRequestIdInTheRequestLine() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("X-Request-Id", "req-trace").when().get(RUNS).then()
        .statusCode(200);

    assertEquals("req-trace", lines.lineOf(traceId).requestId());
  }

  @Test
  void writesTheCodeOfTheRefusalInTheRequestLineAndInTheMeasure() {
    String refused = newTraceId();
    String accepted = newTraceId();

    try (MeasureLines measures = MeasureLines.capture()) {
      given().header("traceparent", traceparent(refused, "01")).when()
          .get(RUNS + "/r-absent").then().statusCode(404);
      given().header("traceparent", traceparent(accepted, "01")).when()
          .get(RUNS).then().statusCode(200);

      assertEquals("not_found", lines.lineOf(refused).code());
      assertNull(lines.lineOf(accepted).code());
      assertEquals(1, measures.of("RequestRefusals").size());
      String measure = measures.of("RequestRefusals").getFirst();
      assertTrue(measure.contains("\"code\":\"not_found\""), measure);
      assertTrue(measure.contains("\"status\":\"404\""), measure);
      assertTrue(
          measure.contains(
              "\"route\":\"/v1/workspaces/{workspaceId}/runs/{runId}\""),
          measure);
    }
  }

  @Test
  void recordsNoSpanWhenTheCallerDidNotSampleTheTrace() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "00")).when().get(RUNS)
        .then().statusCode(200);

    assertTrue(FakeAccess.received(accessUrl, traceId)
        .startsWith("00-" + traceId));
    waitForTheSpanOfALaterRequest();
    assertEquals(List.of(), recorded.ofTrace(traceId));
  }

  @Test
  void keepsTheHealthCheckWithoutSpan() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01")).when()
        .get("/health/ready");

    waitForTheSpanOfALaterRequest();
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

    recorded.await(traceId, SpanKind.SERVER);
    for (SpanData cleaned : recorded.ofTrace(traceId)) {
      SpanData span = recorded.asProduced(cleaned);
      String content = span.getName() + span.getAttributes() + span.getEvents()
          + span.getStatus();
      assertFalse(content.contains("segredo"), content);
    }
  }

  @Test
  void answersInTimeWhileTheCollectorHoldsTheExport() {
    given().when().get(RUNS).then().statusCode(200);
    FakeAccess.awaitAnExport(accessUrl);

    given().when().get(RUNS).then().statusCode(200)
        .time(lessThan(3_000L));
  }

  /**
   * WHY: o span de um pedido posterior já gravado mostra que o anterior, se
   * gravasse um, também já o teria gravado.
   */
  private void waitForTheSpanOfALaterRequest() {
    String traceId = newTraceId();
    given().header("traceparent", traceparent(traceId, "01")).when().get(RUNS)
        .then().statusCode(200);
    recorded.await(traceId, SpanKind.SERVER);
  }

  /** Liga o tracing e aponta o cliente REST para um {@code access} falso. */
  public static class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      String access = FakeAccess.serve("executions:read");
      Map<String, String> overrides = new HashMap<>(Traces.sentTo(access));
      overrides.put("quarkus.rest-client.access.url", access);
      return overrides;
    }
  }
}
