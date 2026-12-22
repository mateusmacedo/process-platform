package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AuthenticationTest {

  @Test
  void refusesARequestWithoutAToken() {
    given().when().get("/v1/workspaces/w-1/boards").then().statusCode(401);
  }

  @Test
  void answersTheHealthCheckWithoutAToken() {
    given().when().get("/health").then().statusCode(200);
  }
}
