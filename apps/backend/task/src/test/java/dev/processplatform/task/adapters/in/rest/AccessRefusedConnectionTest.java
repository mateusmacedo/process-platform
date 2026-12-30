package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;

/**
 * A conexão recusada: no perfil de teste, o endereço do {@code access} é uma
 * porta onde ninguém escuta.
 */
@QuarkusTest
class AccessRefusedConnectionTest {

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = @Claim(key = "sub", value = "sub-ana"))
  void answersUnavailableWhenTheConnectionIsRefused() {
    Response response = given().header("X-Request-Id", "req-326").when()
        .get("/v1/workspaces/w-1/me/tasks");

    assertEquals(503, response.statusCode(), response.asString());
    assertEquals("access_unavailable", response.path("error.code"));
    assertEquals("req-326", response.path("error.requestId"));
  }
}
