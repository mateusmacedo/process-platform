package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.adapters.out.persistence.InMemoryTaskActivities;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;

/**
 * O histórico da aprovação "token-1": os fatos que as gravações dela
 * deixaram, do mais recente ao mais antigo, de 20 em 20.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskActivityResourceTest extends ResourceTestBase {

  private static final TaskId TOKEN = new TaskId("r-1.token-1");
  private static final String ACTIVITY = TASKS + "/r-1.token-1/activity";

  @Inject
  InMemoryTaskActivities activities;

  @BeforeEach
  void storeTheTask() {
    activities.clear();
    store("token-1", "b-1", approvalForm(), 0);
  }

  private void recordClaims(int count) {
    for (int index = 0; index < count; index++) {
      activities.add(WORKSPACE, TOKEN, new TaskActivity("e-" + (100 + index),
          "task.claimed.v1", "p-ana", OPENED.plusSeconds(index),
          "req-" + index, "key-" + index, "{\"taskId\":\"r-1.token-1\"}"));
    }
  }

  @Test
  void answersEachRecordWithTheAuthorTheInstantTheCorrelationAndTheFact() {
    activities.add(WORKSPACE, TOKEN, new TaskActivity("e-1",
        "task.opened.v1", "system", OPENED, "req-1", "evt-1",
        "{\"taskId\":\"r-1.token-1\",\"step\":\"approve\"}"));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items", hasSize(1)).body("items[0].eventId", is("e-1"))
        .body("items[0].type", is("task.opened.v1"))
        .body("items[0].actor", is("system"))
        .body("items[0].occurredAt", is(OPENED.toString()))
        .body("items[0].correlationId", is("req-1"))
        .body("items[0].causationId", is("evt-1"))
        .body("items[0].body.step", is("approve"))
        .body("nextCursor", nullValue());
  }

  @Test
  void answersTheDecimalOfTheDecisionWithTheDigitsItWasRecordedWith() {
    activities.add(WORKSPACE, TOKEN, new TaskActivity("e-2",
        "task.decided.v1", "p-ana", OPENED, "req-2", "key-2",
        "{\"taskId\":\"r-1.token-1\",\"values\":{\"f-amount\":18500.50}}"));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body(containsString("\"f-amount\":18500.50"));
  }

  @Test
  void pagesTheHistoryFromTheMostRecentTwentyAtATime() {
    recordClaims(21);

    String next = given().when().get(ACTIVITY).then().statusCode(200)
        .body("items", hasSize(20)).body("items[0].eventId", is("e-120"))
        .body("items[19].eventId", is("e-101")).extract()
        .path("nextCursor");

    given().queryParam("cursor", next).when().get(ACTIVITY).then()
        .statusCode(200).body("items.eventId", contains("e-100"))
        .body("nextCursor", nullValue());
  }

  @Test
  void answersAnEmptyHistory() {
    given().queryParam("cursor", "").when().get(ACTIVITY).then()
        .statusCode(200).body("items", empty())
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesACursorOfAnotherList() {
    recordClaims(1);

    given().queryParam("cursor", "e-999").when().get(ACTIVITY).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    given().when().get(TASKS + "/r-1.token-9/activity").then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void answersNotFoundForTheTaskThePersonDoesNotSee() {
    store("token-1", TaskAssignee.role(new RoleId("role-buyers")),
        Optional.empty());

    given().when().get(ACTIVITY).then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void refusesWhoCannotReadTheTasks() {
    grant(List.of("tasks:complete"));

    given().when().get(ACTIVITY).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }
}
