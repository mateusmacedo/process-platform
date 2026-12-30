package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Permission;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class PermissionsResourceTest {

  @Test
  void rejectsRequestsWithoutAToken() {
    given().when().get("/permissions").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-gabi")
  void listsTheWholeCatalog() {
    given().when().get("/permissions").then().statusCode(200)
        .body("$", hasSize(Permission.all().size()))
        .body("$", hasItems("workspace:manage", "processes:publish",
            "executions:manage", "executions:migrate",
            "executions:override-check", "tasks:complete", "suggestions:read",
            "suggestions:manage"));
  }
}
