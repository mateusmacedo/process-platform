package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskUnclaimed;
import dev.processplatform.task.core.domain.model.TaskId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskClaimsResourceTest extends ResourceTestBase {

  private static final String CLAIMS = TASKS + "/r-1.token-1/claims";
  private static final TaskId TASK = new TaskId("r-1.token-1");

  private static Response claim(String key) {
    return given().header("Idempotency-Key", key).when().post(CLAIMS);
  }

  private Response release(String key) {
    return given().header("Idempotency-Key", key)
        .header("If-Match", revisionOf("r-1.token-1")).when()
        .delete(CLAIMS + "/current");
  }

  private String claimant() {
    return tasks.get(WORKSPACE, TASK).claim().orElseThrow().person().value();
  }

  @Test
  void claimsTheTaskAndAnswersItAsItIsNow() {
    store("token-1", "b-1", approvalForm(), 0);

    claim("k-1").then().statusCode(200)
        .body("taskId", equalTo("r-1.token-1"))
        .body("claim.personId", equalTo("p-ana"));

    TaskClaimed claimed = assertInstanceOf(TaskClaimed.class,
        tasks.facts().get(0));
    assertEquals("k-1", claimed.occurrence().cause());
  }

  @Test
  void ofTwoPeopleClaimingAtOnceOnlyOneWins() {
    store("token-1", "b-1", approvalForm(), 0);
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      HumanTask stored = tasks.get(WORKSPACE, TASK);
      tasks.put(WORKSPACE, claimedBy(stored, "p-bruno"));
    });

    claim("k-1").then().statusCode(409)
        .body("error.code", equalTo("task_already_claimed"));

    assertEquals("p-bruno", claimant());
  }

  @Test
  void aTaskSomeoneElseClaimedRefusesTheClaim() {
    store("token-1", "b-1", approvalForm(), 0);
    actAs("p-bruno", ALL);
    claim("k-bruno").then().statusCode(200);
    actAs("p-ana", ALL);

    claim("k-ana").then().statusCode(409)
        .body("error.code", equalTo("task_already_claimed"));
    assertEquals("p-bruno", claimant());
  }

  @Test
  void claimingAgainTheTaskThePersonHoldsChangesNothing() {
    store("token-1", "b-1", approvalForm(), 0);
    claim("k-1").then().statusCode(200);

    claim("k-2").then().statusCode(200)
        .body("claim.personId", equalTo("p-ana"));

    assertEquals(1, tasks.writes());
  }

  @Test
  void repeatsTheAnswerForTheSameKeyWithoutClaimingAgain() {
    store("token-1", "b-1", approvalForm(), 0);
    String first = claim("k-1").then().statusCode(200).extract().asString();

    String second = claim("k-1").then().statusCode(200).extract().asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void whoDoesNotAnswerForTheTaskCannotClaimIt() {
    store("token-1", TaskAssignee.role(new RoleId("role-buyers")),
        Optional.empty());

    claim("k-1").then().statusCode(403)
        .body("error.code", equalTo("not_eligible"));

    roles("p-ana", "role-buyers");
    claim("k-2").then().statusCode(200)
        .body("claim.personId", equalTo("p-ana"));
  }

  @Test
  void aCandidateByGroupClaimsTheTaskOfSeveralCandidates() {
    storeFor("token-1", TaskAssignee.person(new PersonId("p-bruno")),
        TaskAssignee.group(
            new GroupRef(GroupKind.GROUP, new GroupId("g-1"))));

    claim("k-1").then().statusCode(403)
        .body("error.code", equalTo("not_eligible"));

    group("p-ana", "group", "g-1");
    claim("k-2").then().statusCode(200)
        .body("claim.personId", equalTo("p-ana"))
        .body("actualOwner", equalTo("p-ana"))
        .body("eligible", equalTo(true));
  }

  @Test
  void givesBackTheTaskThePersonClaimed() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-ana"));

    release("k-1").then().statusCode(200).body("claim", nullValue());

    assertInstanceOf(TaskUnclaimed.class, tasks.facts().get(0));
  }

  @Test
  void repeatsTheAnswerOfTheGivingBackForTheSameKey() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-ana"));
    String first = release("k-1").then().statusCode(200).extract()
        .asString();

    String second = release("k-1").then().statusCode(200).extract()
        .asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void onlyWhoClaimedTheTaskGivesItBack() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-bruno"));

    release("k-1").then().statusCode(403)
        .body("error.code", equalTo("not_assignee"));
  }

  @Test
  void refusesAClaimWithoutTheIdempotencyKey() {
    store("token-1", "b-1", approvalForm(), 0);

    given().when().post(CLAIMS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    given().when().delete(CLAIMS + "/current").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesWhoCannotCompleteTheTasks() {
    store("token-1", "b-1", approvalForm(), 0);
    grant(List.of("tasks:read"));

    claim("k-1").then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    release("k-2").then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    assertEquals(0, tasks.writes());
  }
}
