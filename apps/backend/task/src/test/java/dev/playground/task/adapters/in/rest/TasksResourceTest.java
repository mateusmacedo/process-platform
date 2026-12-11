package dev.playground.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import dev.playground.task.core.application.service.ListTasks;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.TaskState;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import java.util.List;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TasksResourceTest extends ResourceTestBase {

  private void close(HumanTask task) {
    tasks.put(WORKSPACE, new HumanTask(task.id(), task.workspace(),
        task.run(), task.activation(), task.card(), task.board(),
        task.process(), task.step(), task.stepName(), task.form(),
        TaskState.CLOSED, task.runPause(), task.decided(), task.openedAt(),
        task.revision()));
  }

  @Test
  void answersAnEmptyPageWhenThereAreNoTasks() {
    given().when().get(TASKS).then().statusCode(200).body("items", empty())
        .body("nextCursor", nullValue());
  }

  @Test
  void listsTheOpenTasksFromTheOldestToTheNewest() {
    store("token-2", "b-1", approvalForm(), 5);
    store("token-1", "b-1", approvalForm(), 1);
    close(store("token-3", "b-1", approvalForm(), 3));

    given().queryParam("state", "open").when().get(TASKS).then()
        .statusCode(200)
        .body("items.taskId", contains("r-1.token-1", "r-1.token-2"))
        .body("items[0].state", equalTo("open"))
        .body("items[0].cardId", equalTo("c-1"))
        .body("items[0].stepName", equalTo("Aprovar compra"))
        .body("nextCursor", nullValue());
  }

  @Test
  void listsOnlyTheTasksOfTheBoardForTheStepsView() {
    store("token-1", "b-1", approvalForm(), 1);
    store("token-2", "b-2", approvalForm(), 2);

    given().queryParam("state", "open").queryParam("boardId", "b-2").when()
        .get(TASKS).then().statusCode(200)
        .body("items.taskId", contains("r-1.token-2"));
  }

  @Test
  void treatsEmptyParametersAsAbsent() {
    store("token-1", "b-1", approvalForm(), 1);
    close(store("token-2", "b-1", approvalForm(), 2));

    given().when().get(TASKS + "?state=&boardId=&cursor=").then()
        .statusCode(200)
        .body("items.taskId", contains("r-1.token-2", "r-1.token-1"));
  }

  @Test
  void pagesWithTheCursorOfThePreviousPage() {
    for (int index = 1; index <= ListTasks.PAGE_SIZE + 1; index++) {
      store("token-" + index, "b-1", approvalForm(), index);
    }

    String cursor = given().queryParam("state", "open").when().get(TASKS)
        .then().statusCode(200)
        .body("items.size()", equalTo(ListTasks.PAGE_SIZE))
        .body("nextCursor", notNullValue()).extract().path("nextCursor");

    given().queryParam("state", "open").queryParam("cursor", cursor).when()
        .get(TASKS).then().statusCode(200)
        .body("items.taskId", contains("r-1.token-21"))
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesAnUnknownState() {
    given().queryParam("state", "waiting").when().get(TASKS).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesACursorTheListDidNotGive() {
    given().queryParam("cursor", "nope").when().get(TASKS).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesTheListToWhoCannotReadTheTasks() {
    grant(List.of("tasks:complete"));

    given().when().get(TASKS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  void readsTheTaskByTheIdWithTheDotWithoutTheEngineData() {
    store("token-1", "b-1", approvalForm(), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("taskId", equalTo("r-1.token-1"))
        .body("runId", equalTo("r-1")).body("boardId", equalTo("b-1"))
        .body("processId", equalTo("p-buy"))
        .body("processVersion", equalTo(2))
        .body("step", equalTo("n-approve"))
        .body("nodeKind", equalTo("approval"))
        .body("resolution", equalTo("choose"))
        .body("choices.id", contains("x-ok", "x-no"))
        .body("exceptions.name", contains("Atrasou"))
        .body("fields[0]", not(hasKey("options")))
        .body("fields[1].options", contains("Compra", "Serviço"))
        .body("initialValues.'f-kind'", equalTo("Compra"))
        .body("decision", nullValue())
        .body("openedAt", equalTo("2026-12-10T12:01:00Z"))
        .body("$", not(hasKey("activationId")))
        .body("$", not(hasKey("runVersion")))
        .body("$", not(hasKey("revision")));
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    given().when().get(TASKS + "/r-9.token-9").then().statusCode(404)
        .body("error.code", equalTo("not_found"));
  }

  @Test
  void refusesTheTaskToWhoCannotReadTheTasks() {
    store("token-1", "b-1", approvalForm(), 1);
    grant(List.of());

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(403);
  }

  @Test
  void refusesTheListOfAWorkspaceThePersonDoesNotJoin() {
    store("token-1", "b-1", approvalForm(), 1);

    given().when().get("/v1/workspaces/w-2/tasks").then().statusCode(403);
  }
}
