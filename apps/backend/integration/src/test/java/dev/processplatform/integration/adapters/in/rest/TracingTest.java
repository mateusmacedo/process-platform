package dev.processplatform.integration.adapters.in.rest;

import static dev.processplatform.tracing.fixtures.Traces.PARENT_ID;
import static dev.processplatform.tracing.fixtures.Traces.newTraceId;
import static dev.processplatform.tracing.fixtures.Traces.traceparent;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.lessThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.util.HashMap;
import java.util.Map;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * O trace de um pedido no serviço no ar: a rota como modelo, o pai recebido do
 * BFF, a chamada ao {@code access}, a linha de log e o Collector que recebe o
 * envio e nunca responde.
 * A rota chamada de fora abre um trace novo.
 */
@QuarkusTest
@TestProfile(TracingTest.TracedProfile.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TracingTest {

  private static final String PATH = "/v1/workspaces/w-1/webhooks/webhook-1/deliveries";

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
  void namesTheSpanByTheRouteAndKeepsTheReceivedTrace() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01")).when()
        .get(PATH);

    SpanData server = recorded.await(traceId, SpanKind.SERVER);
    assertEquals(PARENT_ID, server.getParentSpanId());
    assertEquals(
        "GET /v1/workspaces/{workspaceId}/webhooks/{webhookId}/deliveries",
        server.getName());
    SpanData client = recorded.await(traceId, SpanKind.CLIENT);
    assertTrue(FakeAccess.received(accessUrl, traceId)
        .startsWith("00-" + traceId + "-" + client.getSpanId() + "-01"));
  }

  @Test
  void writesTheTraceIdAndTheRequestIdInTheRequestLine() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("X-Request-Id", "req-trace").when().get(PATH);

    assertEquals("req-trace", lines.lineOf(traceId).requestId());
  }

  @Test
  void writesTheCodeOfTheRefusalInTheRequestLineAndInTheMeasure() {
    String refused = newTraceId();
    String accepted = newTraceId();

    try (MeasureLines measures = MeasureLines.capture()) {
      given().header("traceparent", traceparent(refused, "01")).when()
          .get(PATH).then().statusCode(404);
      given().header("traceparent", traceparent(accepted, "01")).when()
          .get("/v1/workspaces/w-1/webhooks").then().statusCode(200);

      assertEquals("not_found", lines.lineOf(refused).code());
      assertNull(lines.lineOf(accepted).code());
      assertEquals(1, measures.of("RequestRefusals").size());
      String measure = measures.of("RequestRefusals").getFirst();
      assertTrue(measure.contains("\"code\":\"not_found\""), measure);
      assertTrue(measure.contains("\"status\":\"404\""), measure);
      assertTrue(
          measure.contains("\"route\":\"/v1/workspaces/{workspaceId}/webhooks"
              + "/{webhookId}/deliveries\""),
          measure);
    }
  }

  @Test
  void answersInTimeWhileTheCollectorHoldsTheExport() {
    given().when().get("/v1/workspaces/w-1/webhooks").then().statusCode(200);
    FakeAccess.awaitAnExport(accessUrl);

    given().when().get("/v1/workspaces/w-1/webhooks").then().statusCode(200)
        .time(lessThan(3_000L));
  }

  @Test
  @TestSecurity(user = "integration-a",
      roles = "process-platform-services/integrations.ingest")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "client_id", value = "client-a"),
          @Claim(key = "token_use", value = "access")})
  void startsANewTraceForTheRouteCalledFromOutside() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "00"))
        .contentType(ContentType.JSON).header("Idempotency-Key", "evt-trace")
        .body("{\"title\":\"Pedido\"}").when()
        .post("/v1/workspaces/w-1/inbound-integrations/int-1/events");

    SpanData server = recorded.awaitNamed(
        "POST /v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events");
    assertNotEquals(traceId, server.getTraceId());
    assertFalse(server.getParentSpanContext().isValid());
  }

  /** Liga o tracing e aponta o cliente REST para um {@code access} falso. */
  public static class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      String access = FakeAccess.serve("workspace:manage");
      Map<String, String> overrides = new HashMap<>(Traces.sentTo(access));
      overrides.put("quarkus.rest-client.access.url", access);
      overrides.put("quarkus.arc.exclude-types",
          InMemoryGrants.class.getName());
      return overrides;
    }
  }
}
