package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AuthenticationTest {

  @Test
  void refusesARequestWithoutAToken() {
    given().when().get("/v1/workspaces/w-1/tasks").then().statusCode(401);
  }

  @Test
  void refusesADecisionWithoutAToken() {
    given().header("Idempotency-Key", "k-1").contentType("application/json")
        .body("{\"action\":\"complete\"}").when()
        .post("/v1/workspaces/w-1/tasks/r-1.token-1/decisions").then()
        .statusCode(401);
  }

  @Test
  void refusesTheInboxClaimsAndAssignmentsWithoutAToken() {
    given().when().get("/v1/workspaces/w-1/me/tasks").then().statusCode(401);
    given().header("Idempotency-Key", "k-1").when()
        .post("/v1/workspaces/w-1/tasks/r-1.token-1/claims").then()
        .statusCode(401);
    given().header("Idempotency-Key", "k-1").when()
        .delete("/v1/workspaces/w-1/tasks/r-1.token-1/claims/current").then()
        .statusCode(401);
    given().header("Idempotency-Key", "k-1").contentType("application/json")
        .body("{\"candidates\":[{\"kind\":\"anyone\"}]}").when()
        .post("/v1/workspaces/w-1/tasks/r-1.token-1/assignments").then()
        .statusCode(401);
  }

  @Test
  void answersTheHealthCheckWithoutAToken() {
    given().when().get("/health").then().statusCode(200);
  }
}
