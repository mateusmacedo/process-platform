package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ActivityTypesResourceTest extends ResourceTestBase {

  private static final String ACTIVITY_TYPES = WS + "/activity-types";

  @Test
  void answersEachVersionOfTheCatalogWithItsFields() {
    given().get(ACTIVITY_TYPES).then().statusCode(200)
        .body("items", hasSize(2))
        .body("items.name", equalTo(List.of("email.send", "http.request")))
        .body("items.find { it.name == 'http.request' }.version", equalTo(1))
        .body("items.find { it.name == 'http.request' }.category",
            equalTo("request"))
        .body("items.find { it.name == 'http.request' }.connectionType",
            equalTo("http"))
        .body("items.find { it.name == 'http.request' }.safeToRepeat",
            equalTo(false))
        .body("items.find { it.name == 'http.request' }.retry.maximumAttempts",
            equalTo(5))
        .body("items.find { it.name == 'http.request' }.input.required",
            equalTo(List.of("method", "path")))
        .body("items.find { it.name == 'email.send' }.category",
            equalTo("message"))
        .body("items.find { it.name == 'email.send' }.output.properties"
            + ".messageId.type", equalTo("string"));
  }

  @Test
  void refusesAPersonWithoutThePermissionToRead() {
    grant(List.of("workspace:manage"));

    given().get(ACTIVITY_TYPES).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }
}
