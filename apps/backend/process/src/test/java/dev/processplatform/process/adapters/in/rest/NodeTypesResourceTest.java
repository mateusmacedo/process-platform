package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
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
class NodeTypesResourceTest extends ResourceTestBase {

  private static final String NODE_TYPES = WS + "/node-types";

  @Test
  void answersTheTwentyKindsWithTheirPortsAndFields() {
    given().header("Connection", "close").get(NODE_TYPES).then()
        .statusCode(200).body("items", hasSize(20))
        .body("items.kind", hasItem("human-task"))
        .body("items.find { it.kind == 'decision' }.outputMode",
            equalTo("branches"))
        .body("items.find { it.kind == 'start' }.ports.id",
            equalTo(List.of("out")))
        .body("items.find { it.kind == 'approval' }.ports.id",
            equalTo(List.of("in", "approved", "rejected", "expired")))
        .body("items.find { it.kind == 'human-task' }.ports.id",
            equalTo(List.of("in", "out", "expired")))
        .body("items.find { it.kind == 'loop' }.ports.id",
            equalTo(List.of("in", "next", "exhausted")))
        .body("items.find { it.kind == 'loop' }.outputMode",
            equalTo("passes"));
  }

  @Test
  void refusesAPersonWithoutThePermissionToRead() {
    grant(List.of());

    given().get(NODE_TYPES).then().statusCode(403);
  }
}
