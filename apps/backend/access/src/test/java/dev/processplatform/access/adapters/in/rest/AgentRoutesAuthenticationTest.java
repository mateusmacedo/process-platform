package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AgentRoutesAuthenticationTest {

  @ParameterizedTest
  @ValueSource(strings = {"/agent-profiles", "/workspaces/w-1/agents",
      "/workspaces/w-1/agents/a-1", "/workspaces/w-1/agent-operators"})
  void rejectsRequestsWithoutAToken(String path) {
    given().when().get(path).then().statusCode(401);
  }
}
