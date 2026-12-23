package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.tracing.fixtures.FakeAccess;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import java.net.URI;
import java.util.Map;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

/** Sem o endereço do Collector, o serviço no ar não participa do trace. */
@QuarkusTest
@TestProfile(TracingOffTest.UntracedProfile.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TracingOffTest {

  @ConfigProperty(name = "quarkus.otel.sdk.disabled")
  boolean disabled;

  @ConfigProperty(name = "quarkus.rest-client.access.url")
  String accessUrl;

  @Test
  void sendsNoTraceToTheAccessWhenThereIsNoCollector() {
    given()
        .header("traceparent",
            "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01")
        .when().get("/v1/workspaces/w-1/runs").then().statusCode(200);

    assertTrue(disabled);
    assertEquals("null|null|null",
        given().when().get(URI.create(accessUrl + "/received")).asString());
  }

  /** Só aponta o cliente REST para um {@code access} falso. */
  public static class UntracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("quarkus.rest-client.access.url",
          FakeAccess.serve("executions:read"));
    }
  }
}
