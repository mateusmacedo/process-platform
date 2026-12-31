package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskCandidates;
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
  private static final String ANYONE = "{\"kind\":\"anyone\"}";
  private static final String BRUNO = candidate("person", "p-bruno");

  @BeforeEach
  void storeATaskClaimedByAnaAndAllowAssigning() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-ana"));
    grant(ASSIGNER);
  }

  private static String candidate(String kind, String id) {
    return "{\"kind\":\"" + kind + "\",\"id\":\"" + id + "\"}";
  }

  private Response assign(String key, String... candidates) {
    return send(key,
        "{\"candidates\":[" + String.join(",", candidates) + "]}");
  }

  private Response send(String key, String body) {
    return given().header("Idempotency-Key", key)
        .header("If-Match", revisionOf("r-1.token-1"))
        .contentType(ContentType.JSON).body(body).when().post(ASSIGNMENTS);
  }

  private static void assertRefused(Response response) {
    response.then().statusCode(400).body("error.code",
        equalTo("invalid_input"));
  }

  @Test
  void assignsTheTaskToAMemberAndFreesIt() {
    assign("k-1", BRUNO).then().statusCode(200)
        .body("candidates.kind", contains("person"))
        .body("candidates.id", contains("p-bruno"))
        .body("eligible", equalTo(false)).body("$", not(hasKey("assignee")))
        .body("claim", nullValue());
  }

  @Test
  void assignsTheTaskToARoleOrToAnyMember() {
    assign("k-1", candidate("role", "role-buyers")).then().statusCode(200)
        .body("candidates.kind", contains("role"))
        .body("candidates.id", contains("role-buyers"));

    assign("k-2", ANYONE).then().statusCode(200)
        .body("candidates.kind", contains("anyone"))
        .body("candidates[0].id", nullValue())
        .body("eligible", equalTo(true));
  }

  @Test
  void assignsTheTaskToSeveralCandidatesOfEveryKind() {
    group("p-ana", "position", "pos-1");

    assign("k-1", candidate("unit", "u-1"), candidate("role", "role-buyers"),
        BRUNO, candidate("group", "g-1"), candidate("position", "pos-1"),
        BRUNO).then().statusCode(200)
        .body("candidates.kind",
            contains("group", "person", "position", "role", "unit"))
        .body("candidates.id",
            contains("g-1", "p-bruno", "pos-1", "role-buyers", "u-1"))
        .body("eligible", equalTo(true));

    assertEquals(
        List.of("GROUP#g-1", "PERSON#p-bruno", "POSITION#pos-1",
            "ROLE#role-buyers", "UNIT#u-1"),
        tasks.get(WORKSPACE, TASK_ID).candidates().keys());
  }

  @Test
  void repeatsTheAnswerForTheSameKeyWithoutAssigningAgain() {
    String first = assign("k-1", BRUNO, candidate("group", "g-1")).then()
        .statusCode(200).extract().asString();

    String second = assign("k-1", BRUNO, candidate("group", "g-1")).then()
        .statusCode(200).extract().asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void theRepeatedAnswerTellsWhetherThePersonAnswersForTheTaskNow() {
    String legal = candidate("group", "g-1");
    assign("k-1", legal).then().statusCode(200).body("eligible",
        equalTo(false));
    group("p-ana", "group", "g-1");

    assign("k-1", legal).then().statusCode(200).body("eligible",
        equalTo(true));
  }

  @Test
  void refusesThePeopleWhoAreNotMembersOfTheWorkspace() {
    outsider("p-carla");
    outsider("p-davi");

    assign("k-1", candidate("person", "p-davi"), BRUNO,
        candidate("person", "p-carla")).then().statusCode(422)
        .body("error.code", equalTo("assignee_not_member"))
        .body("error.fields.name", contains("p-carla", "p-davi"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesWhoDoesNotAssignTheTasks() {
    grant(ALL);

    assign("k-1", BRUNO).then().statusCode(403).body("error.code",
        equalTo("forbidden"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesACandidateWithoutTheIdItNeedsOrWithOneItDoesNot() {
    assertRefused(assign("k-1", "{\"kind\":\"person\"}"));
    assertRefused(assign("k-2", candidate("role", " ")));
    assertRefused(assign("k-3", candidate("anyone", "p-bruno")));
    assertRefused(assign("k-4", candidate("organization", "o-1")));
    assertRefused(assign("k-5", "{}"));
    assertRefused(assign("k-6", "null"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAnAssignmentWithoutCandidatesOrWithMoreThanTheTaskTakes() {
    List<String> tooMany = new ArrayList<>();
    for (int index = 0; index <= TaskCandidates.MAX; index++) {
      tooMany.add(candidate("group", "g-" + index));
    }

    assertRefused(assign("k-1"));
    assertRefused(send("k-2", "{}"));
    assertRefused(send("k-3", BRUNO));
    assertRefused(assign("k-4", tooMany.toArray(String[]::new)));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAnyMemberTogetherWithAnotherCandidate() {
    assertRefused(assign("k-1", ANYONE, BRUNO));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAClosedTaskWithTaskClosed() {
    HumanTask closed = tasks.get(WORKSPACE, TASK_ID)
        .close(new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-closed"), OPENED))
        .state();
    tasks.put(WORKSPACE, closed);

    assign("k-1", BRUNO).then().statusCode(409).body("error.code",
        equalTo("task_closed"));
  }

  @Test
  void refusesAnAssignmentWithoutTheIdempotencyKey() {
    given().contentType(ContentType.JSON)
        .body("{\"candidates\":[" + ANYONE + "]}").when().post(ASSIGNMENTS)
        .then().statusCode(400).body("error.code", equalTo("invalid_input"));
  }
}
