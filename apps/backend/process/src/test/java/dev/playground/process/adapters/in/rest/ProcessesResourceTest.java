package dev.playground.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ProcessesResourceTest {

  private static final String LIST = "/v1/workspaces/w-1/processes";

  @Test
  void refusesARequestWithoutAToken() {
    given().when().get(LIST).then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = {
      @Claim(key = "iss", value = "https://issuer.test/pool"),
      @Claim(key = "sub", value = "sub-ana")})
  void answersAnEmptyPageToAnAuthenticatedPerson() {
    given().when().get(LIST).then().statusCode(200).body("items", empty())
        .body("nextCursor", nullValue());
  }

  @Test
  void answersTheHealthCheckWithoutAToken() {
    given().when().get("/health").then().statusCode(200);
  }
}
