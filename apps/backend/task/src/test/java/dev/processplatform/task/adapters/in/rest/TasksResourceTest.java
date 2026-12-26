package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.application.service.ListTasks;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskState;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TasksResourceTest extends ResourceTestBase {

  private static final RoleId BUYERS = new RoleId("role-buyers");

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
  void showsTheItemOfTheTaskOfAForEach() {
    store("token-1", "b-1", itemForm(), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("nodeKind", equalTo("for-each"))
        .body("item.index", equalTo(1))
        .body("item.value", equalTo("Gráfica Sul"));
    store("token-2", "b-1", approvalForm(), 2);
    given().when().get(TASKS + "/r-1.token-2").then().statusCode(200)
        .body("item", nullValue());
  }

  @Test
  void showsWhatToUndoOfACompensationTask() {
    store("token-1", "b-1", new TaskForm(StepKind.COMPENSATION,
        Resolution.COMPLETE, List.of(), List.of(), List.of(), Map.of(),
        Optional.empty(), Optional.of("Estornar o pagamento")), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("nodeKind", equalTo("compensation"))
        .body("description", equalTo("Estornar o pagamento"));
    store("token-2", "b-1", approvalForm(), 2);
    given().when().get(TASKS + "/r-1.token-2").then().statusCode(200)
        .body("description", nullValue());
  }

  @Test
  void showsThatTheTaskIsAdHoc() {
    store("ad-hoc-1", "b-1", new TaskForm(StepKind.AD_HOC,
        Resolution.COMPLETE, List.of(), List.of(), List.of(), Map.of()), 1);

    given().when().get(TASKS + "/r-1.ad-hoc-1").then().statusCode(200)
        .body("nodeKind", equalTo("ad-hoc"))
        .body("resolution", equalTo("complete"));
  }

  @Test
  void showsTheKeyAndTheVisibilityRuleOfTheConditionalForm() {
    store("token-1", "b-1", conditionalForm(), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("fields.key", contains("tipo", "cnpj"))
        .body("fields[0]", not(hasKey("visibleWhen")))
        .body("fields[1].visibleWhen", equalTo("formulario.tipo == \"PJ\""))
        .body("initialValues.'f-cnpj'", equalTo("00.000.000/0001-00"));
  }

  @Test
  void leavesTheKeyAndTheRuleOutOfAFormWithoutRules() {
    store("token-1", "b-1", simpleForm(), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("fields[0]", not(hasKey("key")))
        .body("fields[0]", not(hasKey("visibleWhen")));
  }

  @Test
  void showsTheListFieldWithTheTypeOfItsItemsAndItsInitialTexts() {
    store("token-1", "b-1", listForm(), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("fields[0].type", equalTo("list"))
        .body("fields[0].itemType", equalTo("number"))
        .body("fields[0]", not(hasKey("options")))
        .body("initialValues.'f-items'", contains("1500", "2.5"));
  }

  @Test
  void showsTheSubfieldsOnlyInTheGroup() {
    store("token-1", "b-1", partnersForm(), 1);

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("fields[0].type", equalTo("group"))
        .body("fields[0].fields.id",
            contains("s-name", "s-share", "s-role"))
        .body("fields[0].fields[0].required", equalTo(true))
        .body("fields[0].fields[0]", not(hasKey("fields")))
        .body("fields[0].fields[2].options",
            contains("Administrador", "Cotista"));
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
        .body("fields[0]", not(hasKey("itemType")))
        .body("fields[0]", not(hasKey("fields")))
        .body("fields[1].options", contains("Compra", "Serviço"))
        .body("initialValues.'f-kind'", equalTo("Compra"))
        .body("decision", nullValue())
        .body("openedAt", equalTo("2026-12-10T12:01:00Z"))
        .body("$", not(hasKey("activationId")))
        .body("$", not(hasKey("runVersion")))
        .body("$", not(hasKey("revision")))
        .body("candidates.kind", contains("anyone"))
        .body("candidates[0].id", nullValue())
        .body("eligible", equalTo(true)).body("claim", nullValue())
        .body("dueAt", nullValue());
  }

  @Test
  void showsWhoAnswersWhoClaimedAndWhenTheTaskIsDue() {
    tasks.put(WORKSPACE,
        claimedBy(store("token-1", TaskAssignee.role(BUYERS),
            Optional.of(Instant.parse("2026-12-20T18:00:00Z"))), "p-ana"));
    roles("p-ana", "role-buyers");

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("candidates.kind", contains("role"))
        .body("candidates.id", contains("role-buyers"))
        .body("eligible", equalTo(true))
        .body("claim.personId", equalTo("p-ana"))
        .body("claim.claimedAt", equalTo("2026-12-10T12:00:00Z"))
        .body("dueAt", equalTo("2026-12-20T18:00:00Z"));
  }

  @Test
  void hidesTheTaskOfARoleThePersonDoesNotHave() {
    store("token-1", TaskAssignee.role(BUYERS), Optional.empty());

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(404)
        .body("error.code", equalTo("not_found"));
  }

  @Test
  void listsOnlyTheTasksThePersonSeesUnlessSheAssignsThem() {
    store("token-1", TaskAssignee.role(BUYERS), Optional.empty());
    store("token-2", TaskAssignee.person(new PersonId("p-ana")),
        Optional.empty());

    given().when().get(TASKS).then().statusCode(200)
        .body("items.taskId", contains("r-1.token-2"));

    grant(List.of("tasks:read", "tasks:assign"));

    given().when().get(TASKS).then().statusCode(200)
        .body("items.taskId", contains("r-1.token-1", "r-1.token-2"))
        .body("items.eligible", contains(false, true));
  }

  @Test
  void tellsWhoAssignsTheTasksWhetherTheyAnswerForTheTask() {
    storeFor("token-1", TaskAssignee.person(new PersonId("p-bruno")),
        TaskAssignee.group(
            new GroupRef(GroupKind.UNIT, new GroupId("u-1"))));
    grant(List.of("tasks:read", "tasks:assign"));

    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("candidates.kind", contains("person", "unit"))
        .body("candidates.id", contains("p-bruno", "u-1"))
        .body("eligible", equalTo(false));

    group("p-ana", "unit", "u-1");
    given().when().get(TASKS + "/r-1.token-1").then().statusCode(200)
        .body("eligible", equalTo(true));
  }

  @Test
  void acceptsTheExpiredState() {
    store("token-1", "b-1", approvalForm(), 1);

    given().queryParam("state", "expired").when().get(TASKS).then()
        .statusCode(200).body("items", empty());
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
