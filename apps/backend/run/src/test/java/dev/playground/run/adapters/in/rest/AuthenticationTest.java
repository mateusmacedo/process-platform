package dev.playground.run.adapters.in.rest;

import static io.restassured.RestAssured.given;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

@QuarkusTest
class AuthenticationTest {

  @Test
  void refusesARequestWithoutAToken() {
    given().when().get("/v1/workspaces/w-1/runs").then().statusCode(401);
  }

  @Test
  void refusesAnInterventionWithoutAToken() {
    given().header("Idempotency-Key", "k-1").contentType("application/json")
        .body("{}").when().post("/v1/workspaces/w-1/runs/r-1/cancellations")
        .then().statusCode(401);
  }

  @Test
  void answersTheHealthCheckWithoutAToken() {
    given().when().get("/health").then().statusCode(200);
  }
}
