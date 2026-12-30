package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.application.service.ListTasks;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class MyTasksResourceTest extends ResourceTestBase {

  private static final String MINE = "/v1/workspaces/w-1/me/tasks";

  @BeforeEach
  void storeTasksOfEachAssignee() {
    store("t-ana", "b-1", approvalForm(), 1,
        TaskAssignee.person(new PersonId("p-ana")), Optional.empty());
    store("t-bruno", "b-1", approvalForm(), 2,
        TaskAssignee.person(new PersonId("p-bruno")), Optional.empty());
    store("t-buyers", "b-1", approvalForm(), 3,
        TaskAssignee.role(new RoleId("role-buyers")), Optional.empty());
    store("t-lawyers", "b-1", approvalForm(), 4,
        TaskAssignee.role(new RoleId("role-lawyers")), Optional.empty());
    store("t-anyone", "b-1", approvalForm(), 5, TaskAssignee.anyone(),
        Optional.empty());
  }

  @Test
  void listsTheTasksOfThePersonOfHerRolesAndOfAnyMember() {
    roles("p-ana", "role-buyers");

    given().queryParam("state", "open").when().get(MINE).then()
        .statusCode(200)
        .body("items.taskId",
            contains("r-1.t-ana", "r-1.t-buyers", "r-1.t-anyone"))
        .body("items[1].candidates.kind", contains("role"))
        .body("items.eligible", contains(true, true, true))
        .body("nextCursor", nullValue());
  }

  @Test
  void listsOnceTheTaskThatReachesThePersonByMoreThanOneCandidate() {
    storeFor("t-shared", TaskAssignee.person(new PersonId("p-ana")),
        TaskAssignee.group(
            new GroupRef(GroupKind.GROUP, new GroupId("g-1"))));
    storeFor("t-group", TaskAssignee.person(new PersonId("p-bruno")),
        TaskAssignee.group(
            new GroupRef(GroupKind.GROUP, new GroupId("g-1"))));
    group("p-ana", "group", "g-1");

    given().when().get(MINE).then().statusCode(200).body("items.taskId",
        contains("r-1.t-group", "r-1.t-shared", "r-1.t-ana",
            "r-1.t-anyone"));
  }

  @Test
  void aRoleGainedOrLostCountsAtTheNextRead() {
    given().when().get(MINE).then().statusCode(200)
        .body("items.taskId", contains("r-1.t-ana", "r-1.t-anyone"));

    roles("p-ana", "role-buyers");
    given().when().get(MINE).then().statusCode(200).body("items.taskId",
        contains("r-1.t-ana", "r-1.t-buyers", "r-1.t-anyone"));

    roles("p-ana", "role-lawyers");
    given().when().get(MINE).then().statusCode(200).body("items.taskId",
        contains("r-1.t-ana", "r-1.t-lawyers", "r-1.t-anyone"));
  }

  @Test
  void whoIsNotAMemberSeesOnlyTheirOwnTasksAndTheTasksOfAnyMember() {
    outsider("p-ana");

    given().when().get(MINE).then().statusCode(200)
        .body("items.taskId", contains("r-1.t-ana", "r-1.t-anyone"));
  }

  @Test
  void pagesWithTheCursorOfThePreviousPage() {
    for (int index = 1; index <= ListTasks.PAGE_SIZE; index++) {
      store("t-more-" + index, "b-1", approvalForm(), 10L + index,
          TaskAssignee.anyone(), Optional.empty());
    }

    String cursor = given().when().get(MINE).then().statusCode(200)
        .body("items.size()", equalTo(ListTasks.PAGE_SIZE))
        .body("nextCursor", notNullValue()).extract().path("nextCursor");

    given().queryParam("cursor", cursor).when().get(MINE).then()
        .statusCode(200)
        .body("items.taskId", contains("r-1.t-more-19", "r-1.t-more-20"))
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesAnUnknownStateOrACursorTheListDidNotGive() {
    given().queryParam("state", "waiting").when().get(MINE).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    given().queryParam("cursor", "nope").when().get(MINE).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesWhoCannotReadTheTasks() {
    grant(List.of("tasks:complete"));

    given().when().get(MINE).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  void answersUnavailableWhenTheAccessFails() {
    when(access.member(anyString(), eq("w-1"), eq("p-ana"))).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(503)));

    given().when().get(MINE).then().statusCode(503)
        .body("error.code", equalTo("access_unavailable"));
  }
}
