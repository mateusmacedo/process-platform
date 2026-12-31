package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
class TaskPriorityResourceTest extends ResourceTestBase {

  private static final String TASK_PATH = TASKS + "/r-1.token-1";
  private static final String PRIORITY = TASK_PATH + "/priority";
  private static final List<String> ASSIGNER = List.of("tasks:read",
      "tasks:assign");
  private static final TaskId TASK_ID = new TaskId("r-1.token-1");

  @BeforeEach
  void storeAnOpenTaskAndAllowAssigning() {
    store("token-1", "b-1", approvalForm(), 0);
    grant(ASSIGNER);
  }

  private Response prioritize(String key, String body) {
    return given().header("Idempotency-Key", key)
        .header("If-Match", revisionOf("r-1.token-1"))
        .contentType(ContentType.JSON).body(body).when().put(PRIORITY);
  }

  @Test
  void anOpenedTaskShowsTheDefaultPriorityAndItsActivityState() {
    given().when().get(TASK_PATH).then().statusCode(200)
        .body("priority", equalTo(5))
        .body("activityState", equalTo("active"))
        .body("actualOwner", nullValue())
        .body("state", equalTo("open"));
  }

  @Test
  void changesThePriorityOfTheTask() {
    prioritize("k-1", "{\"priority\":1}").then().statusCode(200)
        .body("priority", equalTo(1))
        .body("activityState", equalTo("active"));

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("priority", equalTo(1));
  }

  @Test
  void acceptsTheEndsOfTheScale() {
    prioritize("k-1", "{\"priority\":0}").then().statusCode(200)
        .body("priority", equalTo(0));
    prioritize("k-2", "{\"priority\":10}").then().statusCode(200)
        .body("priority", equalTo(10));
  }

  @Test
  void showsTheActualOwnerAndTheCompletedActivityAfterTheDecision() {
    grant(ALL);
    given().header("Idempotency-Key", "k-decide")
        .contentType(ContentType.JSON)
        .body("{\"action\":\"choose\",\"exits\":[\"x-ok\"],"
            + "\"values\":{\"f-note\":\"ok\"}}")
        .when().post(TASK_PATH + "/decisions").then().statusCode(202);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("state", equalTo("decided"))
        .body("activityState", equalTo("completed"))
        .body("actualOwner", equalTo("p-ana"));
  }

  @Test
  void repeatsTheAnswerForTheSameKeyWithoutChangingAgain() {
    String first = prioritize("k-1", "{\"priority\":2}").then()
        .statusCode(200).extract().asString();

    String second = prioritize("k-1", "{\"priority\":2}").then()
        .statusCode(200).extract().asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void refusesTheSameKeyWithAnotherPriority() {
    prioritize("k-1", "{\"priority\":2}").then().statusCode(200);

    prioritize("k-1", "{\"priority\":3}").then().statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
  }

  @Test
  void refusesWhoDoesNotAssignTheTasks() {
    grant(ALL);

    prioritize("k-1", "{\"priority\":1}").then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    assertEquals(0, tasks.writes());
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"priority\":null}", "{\"priority\":-1}",
      "{\"priority\":11}"})
  void refusesAPriorityOutOfTheScale(String body) {
    prioritize("k-1", body).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.fields[0].name", equalTo("priority"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAClosedTaskWithTaskClosed() {
    HumanTask closed = tasks.get(WORKSPACE, TASK_ID)
        .close(new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-closed"), OPENED))
        .state();
    tasks.put(WORKSPACE, closed);

    prioritize("k-1", "{\"priority\":1}").then().statusCode(409)
        .body("error.code", equalTo("task_closed"));
    given().when().get(TASK_PATH).then().statusCode(200)
        .body("activityState", equalTo("terminated"));
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    given().header("If-Match", "0").header("Idempotency-Key", "k-1")
        .contentType(ContentType.JSON)
        .body("{\"priority\":1}").when()
        .put(TASKS + "/r-9.token-9/priority").then().statusCode(404)
        .body("error.code", equalTo("not_found"));
  }

  @Test
  void refusesAChangeWithoutTheIdempotencyKey() {
    given().contentType(ContentType.JSON).body("{\"priority\":1}").when()
        .put(PRIORITY).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }
}
