package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskAssignmentsResourceTest extends ResourceTestBase {

  private static final String ASSIGNMENTS = TASKS
      + "/r-1.token-1/assignments";
  private static final List<String> ASSIGNER = List.of("tasks:read",
      "tasks:assign");
  private static final TaskId TASK_ID = new TaskId("r-1.token-1");

  @BeforeEach
  void storeATaskClaimedByAnaAndAllowAssigning() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-ana"));
    grant(ASSIGNER);
  }

  private static Response assign(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(ASSIGNMENTS);
  }

  @Test
  void assignsTheTaskToAMemberAndFreesIt() {
    assign("k-1", "{\"kind\":\"person\",\"id\":\"p-bruno\"}").then()
        .statusCode(200).body("assignee.kind", equalTo("person"))
        .body("assignee.id", equalTo("p-bruno"))
        .body("claim", nullValue());
  }

  @Test
  void assignsTheTaskToARoleOrToAnyMember() {
    assign("k-1", "{\"kind\":\"role\",\"id\":\"role-buyers\"}").then()
        .statusCode(200).body("assignee.kind", equalTo("role"))
        .body("assignee.id", equalTo("role-buyers"));

    assign("k-2", "{\"kind\":\"anyone\"}").then().statusCode(200)
        .body("assignee.kind", equalTo("anyone"))
        .body("assignee.id", nullValue());
  }

  @Test
  void repeatsTheAnswerForTheSameKeyWithoutAssigningAgain() {
    String first = assign("k-1", "{\"kind\":\"person\",\"id\":\"p-bruno\"}")
        .then().statusCode(200).extract().asString();

    String second = assign("k-1",
        "{\"kind\":\"person\",\"id\":\"p-bruno\"}").then().statusCode(200)
        .extract().asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void refusesAPersonWhoIsNotAMemberOfTheWorkspace() {
    outsider("p-carla");

    assign("k-1", "{\"kind\":\"person\",\"id\":\"p-carla\"}").then()
        .statusCode(422).body("error.code", equalTo("assignee_not_member"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesWhoDoesNotAssignTheTasks() {
    grant(ALL);

    assign("k-1", "{\"kind\":\"person\",\"id\":\"p-bruno\"}").then()
        .statusCode(403).body("error.code", equalTo("forbidden"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAnAssigneeWithoutTheIdItNeedsOrWithOneItDoesNot() {
    assign("k-1", "{\"kind\":\"person\"}").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    assign("k-5", "{\"kind\":\"role\",\"id\":\" \"}").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    assign("k-2", "{\"kind\":\"anyone\",\"id\":\"p-bruno\"}").then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    assign("k-3", "{\"kind\":\"group\",\"id\":\"g-1\"}").then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    assign("k-4", "{}").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAClosedTaskWithTaskClosed() {
    HumanTask closed = tasks.get(WORKSPACE, TASK_ID)
        .close(new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-closed"), OPENED))
        .state();
    tasks.put(WORKSPACE, closed);

    assign("k-1", "{\"kind\":\"person\",\"id\":\"p-bruno\"}").then()
        .statusCode(409).body("error.code", equalTo("task_closed"));
  }

  @Test
  void refusesAnAssignmentWithoutTheIdempotencyKey() {
    given().contentType(ContentType.JSON).body("{\"kind\":\"anyone\"}")
        .when().post(ASSIGNMENTS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }
}
