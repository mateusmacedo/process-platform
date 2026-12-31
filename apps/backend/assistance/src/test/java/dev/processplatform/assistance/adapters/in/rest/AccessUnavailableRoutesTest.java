package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * Com o {@code access} fora do ar, toda rota responde 503 e nada é gravado nem
 * enfileirado.
 */
@QuarkusTest
@TestProfile(AccessUnavailableRoutesTest.RealGrants.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class AccessUnavailableRoutesTest {

  private static final String WS = "/v1/workspaces/w-1";
  private static final String BASE = WS + "/assistance";
  private static final String ONE = BASE + "/suggestions/s-1";

  @Inject
  StubStore store;

  @BeforeEach
  void startEmpty() {
    store.clear();
  }

  static Stream<Arguments> routes() {
    return Stream.of(Arguments.of("POST", BASE + "/suggestions"),
        Arguments.of("GET", BASE + "/suggestions?state=open"),
        Arguments.of("GET", ONE), Arguments.of("POST", ONE + "/cancel"),
        Arguments.of("POST", ONE + "/stop"),
        Arguments.of("POST", ONE + "/resolution"),
        Arguments.of("GET", BASE + "/settings"),
        Arguments.of("PUT", BASE + "/settings"),
        Arguments.of("GET", WS + "/changes"));
  }

  @ParameterizedTest
  @MethodSource("routes")
  void answers503WithoutLeakingWhatTheAccessSaid(String method, String path) {
    RequestSpecification request = given()
        .header("Idempotency-Key", "key-1").header("If-Match", "\"0\"");
    if (method.equals("POST") && path.endsWith("/suggestions")) {
      request.contentType(ContentType.JSON)
          .body(ApiTestBase.request("texto"));
    }
    if (path.endsWith("/resolution")) {
      request.contentType(ContentType.JSON)
          .body(Map.of("resolution", "discarded"));
    }
    if (method.equals("PUT")) {
      request.contentType(ContentType.JSON)
          .body(Map.of("enabled", true, "provider", "anthropic"));
    }

    request.request(method, path).then().statusCode(503)
        .body("error.code", is("access_unavailable"))
        .body(not(containsString("segredo-do-access")));

    assertEquals(0, store.data().count());
    assertEquals(List.of(), store.data().sent());
  }

  /** Tira o dublê das permissões, para o pedido passar pelo cliente real. */
  public static class RealGrants implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("quarkus.arc.exclude-types", StubGrants.class.getName(),
          "quarkus.rest-client.access.url", FailingAccessServer.serve());
    }
  }
}
