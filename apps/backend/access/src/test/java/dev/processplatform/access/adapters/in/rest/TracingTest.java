package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import static dev.processplatform.tracing.fixtures.Traces.PARENT_ID;
import static dev.processplatform.tracing.fixtures.Traces.newTraceId;
import static dev.processplatform.tracing.fixtures.Traces.traceparent;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.lessThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.Map;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * O trace de um pedido no serviço no ar: a rota como modelo, o pai recebido do
 * BFF, a linha de log e o Collector que recebe o envio e nunca responde.
 */
@QuarkusTest
@TestProfile(TracingTest.TracedProfile.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TracingTest {

  private static final String PATH = "/workspaces/w-1/members/pessoa-1";
  private static final String GROUP = "/workspaces/w-1/groups/grupo-1";

  @Inject
  RecordedSpans recorded;

  @ConfigProperty(name = "OTEL_EXPORTER_OTLP_ENDPOINT")
  String collectorUrl;

  private RequestLines lines;

  @Inject
  InMemoryIdentityAdministration identities;

  @BeforeEach
  void signInAndCaptureTheRequestLines() {
    identities.enroll(
        new ExternalIdentity("https://issuer.test/pool", "sub-ana"),
        new Profile("", ""));
    lines = RequestLines.capture();
  }

  @AfterEach
  void stopCapturing() {
    lines.release();
  }

  @Test
  void namesTheSpanByTheRouteAndKeepsTheReceivedTrace() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header(IfMatch.HEADER, "1").when().delete(PATH);

    SpanData server = recorded.await(traceId, SpanKind.SERVER);
    assertEquals(PARENT_ID, server.getParentSpanId());
    assertEquals("DELETE /workspaces/{id}/members/{personId}",
        server.getName());
  }

  @Test
  void namesTheSpansOfTheDirectoryByTheirRoutes() {
    String group = newTraceId();
    String attributes = newTraceId();

    given().header("traceparent", traceparent(group, "01"))
        .header(IfMatch.HEADER, "1").when().delete(GROUP);
    given().header("traceparent", traceparent(attributes, "01"))
        .header(IfMatch.HEADER, "1").contentType(ContentType.JSON)
        .body("{\"attributes\":{}}").when()
        .put(PATH + "/attributes");

    assertEquals("DELETE /workspaces/{id}/groups/{groupId}",
        recorded.await(group, SpanKind.SERVER).getName());
    assertEquals("PUT /workspaces/{id}/members/{personId}/attributes",
        recorded.await(attributes, SpanKind.SERVER).getName());
  }

  @Test
  void writesTheTraceIdAndTheRequestIdInTheRequestLine() {
    String traceId = newTraceId();

    given().header("traceparent", traceparent(traceId, "01"))
        .header("X-Request-Id", "req-trace").header(IfMatch.HEADER, "1").when()
        .delete(PATH);

    assertEquals("req-trace", lines.lineOf(traceId).requestId());
  }

  @Test
  void writesTheCodeOfTheRefusalInTheRequestLineAndInTheMeasure() {
    String refused = newTraceId();

    try (MeasureLines measures = MeasureLines.capture()) {
      given().header("traceparent", traceparent(refused, "01"))
          .header(IfMatch.HEADER, "1")
          .when().delete(GROUP).then().statusCode(403);

      assertEquals("forbidden", lines.lineOf(refused).code());
      assertEquals(1, measures.of("RequestRefusals").size());
      String measure = measures.of("RequestRefusals").getFirst();
      assertTrue(measure.contains("\"code\":\"forbidden\""), measure);
      assertTrue(measure.contains("\"status\":\"403\""), measure);
      assertTrue(
          measure.contains("\"route\":\"/workspaces/{id}/groups/{groupId}\""),
          measure);
    }
  }

  @Test
  void answersInTimeWhileTheCollectorHoldsTheExport() {
    given().when().get("/permissions").then().statusCode(200);
    FakeAccess.awaitAnExport(collectorUrl);

    given().when().get("/permissions").then().statusCode(200)
        .time(lessThan(3_000L));
  }

  /** Liga o tracing e aponta o envio para o Collector falso. */
  public static class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Traces.sentTo(FakeAccess.serve());
    }
  }
}
