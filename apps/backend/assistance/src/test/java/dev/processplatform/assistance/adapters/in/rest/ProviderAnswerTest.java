package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/** Com os fornecedores ligados, a resposta não é apresentada como teste. */
@QuarkusTest
@TestProfile(ProviderAnswerTest.ProvidersOn.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class ProviderAnswerTest extends ApiTestBase {

  @Test
  void doesNotCallTheAnswerOfAProviderATest() {
    String id = createdId("key-1");

    given().get(SUGGESTIONS + "/" + id).then().statusCode(200)
        .body("testAnswer", is(false));
  }

  public static class ProvidersOn implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("assistance.inference", "providers");
    }
  }
}
