package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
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
class TaskDecisionsResourceTest extends ResourceTestBase {

  private static final String DECISIONS = TASKS + "/r-1.token-1/decisions";
  private static final TaskId TASK = new TaskId("r-1.token-1");
  private static final String CHOOSE = """
      {"action":"choose","exits":["x-ok"],"values":{"f-note":"ok"},\
      "note":"Pode comprar"}""";

  private static Response decide(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(DECISIONS);
  }

  private HumanTask withState(HumanTask task, TaskState state) {
    HumanTask changed = new HumanTask(task.id(), task.workspace(), task.run(),
        task.activation(), task.card(), task.board(), task.process(),
        task.step(), task.stepName(), task.form(), state, task.runPause(),
        task.decided(), task.openedAt(), task.revision());
    tasks.put(WORKSPACE, changed);
    return changed;
  }

  @Test
  void decidesTheTaskAndAnswersTheReceiptOfTheDelivery() {
    store("token-1", "b-1", approvalForm(), 0);

    decide("k-1", CHOOSE).then().statusCode(202)
        .header("Location", "/v1/workspaces/w-1/tasks/r-1.token-1")
        .body("taskId", equalTo("r-1.token-1"))
        .body("state", equalTo("decided"))
        .body("delivery", equalTo("pending"))
        .body("decision.action", equalTo("choose"))
        .body("decision.exits", contains("x-ok"))
        .body("decision.values.'f-note'", equalTo("ok"))
        .body("decision.note", equalTo("Pode comprar"))
        .body("decision.exception", nullValue())
        .body("decision.decidedBy", equalTo("p-ana"));

    TaskDecided decided = assertInstanceOf(TaskDecided.class,
        tasks.facts().get(0));
    assertEquals("k-1", decided.occurrence().cause());
    assertEquals(TaskState.DECIDED, tasks.get(WORKSPACE, TASK).state());
  }

  @Test
  void completesWithTheDecimalAsItCame() {
    store("token-1", "b-1", simpleForm(), 0);

    decide("k-1", "{\"action\":\"complete\",\"values\":{\"f-amount\":"
        + "1500.25,\"f-free\":null,\"f-ok\":true}}").then().statusCode(202);

    Map<String, Object> values = tasks.get(WORKSPACE, TASK).decided()
        .orElseThrow().decision().values();
    assertEquals(new BigDecimal("1500.25"), values.get("f-amount"));
    assertEquals(true, values.get("f-ok"));
    assertEquals(true, values.containsKey("f-free"));
  }

  @Test
  void concludesWithTheRequiredFieldHiddenAndDropsTheValueSentForIt() {
    store("token-1", "b-1", conditionalForm(), 0);

    decide("k-1", "{\"action\":\"complete\",\"values\":{\"f-type\":\"PF\","
        + "\"f-cnpj\":\"11.111.111/0001-11\"}}").then().statusCode(202)
        .body("decision.values.'f-type'", equalTo("PF"))
        .body("decision.values", not(hasKey("f-cnpj")));

    TaskDecided decided = assertInstanceOf(TaskDecided.class,
        tasks.facts().get(0));
    assertEquals(Map.of("f-type", "PF"), decided.values());
  }

  @Test
  void refusesTheRequiredFieldThatShowsAndHasNoValue() {
    store("token-1", "b-1", conditionalForm(), 0);

    decide("k-1", "{\"action\":\"complete\",\"values\":{\"f-type\":\"PJ\"}}")
        .then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.message", equalTo("Preencha o campo CNPJ."));
    assertEquals(0, tasks.writes());
  }

  @Test
  void raisesAnExceptionOfTheStep() {
    store("token-1", "b-1", approvalForm(), 0);

    decide("k-1", "{\"action\":\"raise\",\"exception\":\"e-late\"}").then()
        .statusCode(202).body("decision.action", equalTo("raise"))
        .body("decision.exception", equalTo("e-late"));
  }

  @Test
  void repeatsTheReceiptForTheSameKeyWithoutDecidingAgain() {
    store("token-1", "b-1", approvalForm(), 0);
    String first = decide("k-1", CHOOSE).then().statusCode(202).extract()
        .asString();

    String second = decide("k-1", CHOOSE).then().statusCode(202)
        .header("Location", "/v1/workspaces/w-1/tasks/r-1.token-1").extract()
        .asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void repeatsTheReceiptOfADecisionThatCarriedTheValueOfAHiddenField() {
    store("token-1", "b-1", conditionalForm(), 0);
    String body = "{\"action\":\"complete\",\"values\":{\"f-type\":\"PF\","
        + "\"f-cnpj\":\"11.111.111/0001-11\"}}";
    String first = decide("k-1", body).then().statusCode(202).extract()
        .asString();

    String second = decide("k-1", body).then().statusCode(202).extract()
        .asString();

    assertEquals(first, second);
    assertEquals(1, tasks.writes());
  }

  @Test
  void refusesTheKeyUsedForAnotherDecision() {
    store("token-1", "b-1", approvalForm(), 0);
    decide("k-1", CHOOSE).then().statusCode(202);

    decide("k-1", "{\"action\":\"raise\",\"exception\":\"e-late\"}").then()
        .statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
  }

  @Test
  void refusesATaskSomeoneAlreadyDecidedWithTaskClosed() {
    store("token-1", "b-1", approvalForm(), 0);
    decide("k-1", CHOOSE).then().statusCode(202);

    decide("k-2", CHOOSE).then().statusCode(409)
        .body("error.code", equalTo("task_closed"));
  }

  @Test
  void refusesTheTaskOfAPausedRunWithRunPaused() {
    withState(store("token-1", "b-1", approvalForm(), 0), TaskState.BLOCKED);

    decide("k-1", CHOOSE).then().statusCode(409)
        .body("error.code", equalTo("run_paused"));
  }

  @Test
  void refusesASupersededTaskWithTaskSuperseded() {
    HumanTask task = store("token-1", "b-1", approvalForm(), 0);
    Authorship by = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-x"), OPENED);
    withState(task.decide(new TaskDecision(TaskDecision.Action.RAISE,
        List.of(), Map.of(), Optional.empty(), Optional.of("e-late")), by,
        new CelExpressionEngine()).state(), TaskState.SUPERSEDED);

    decide("k-1", CHOOSE).then().statusCode(409)
        .body("error.code", equalTo("task_superseded"));
  }

  @Test
  void refusesALateDecisionWithTaskExpired() {
    store("token-1", TaskAssignee.anyone(),
        Optional.of(Instant.parse("2020-01-01T00:00:00Z")));

    decide("k-1", CHOOSE).then().statusCode(409)
        .body("error.code", equalTo("task_expired"));
  }

  @Test
  void refusesWhoDoesNotAnswerForTheTaskWithNotAssignee() {
    store("token-1", TaskAssignee.role(new RoleId("role-buyers")),
        Optional.empty());

    decide("k-1", CHOOSE).then().statusCode(403)
        .body("error.code", equalTo("not_assignee"));
  }

  @Test
  void refusesATaskClaimedByAnotherPersonWithNotAssignee() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-bruno"));

    decide("k-1", CHOOSE).then().statusCode(403)
        .body("error.code", equalTo("not_assignee"));
  }

  @Test
  void whoHasTheRoleDecidesTheTaskOfTheRoleAndClaimsIt() {
    store("token-1", TaskAssignee.role(new RoleId("role-buyers")),
        Optional.empty());
    roles("p-ana", "role-buyers");

    decide("k-1", CHOOSE).then().statusCode(202);

    assertEquals("p-ana", tasks.get(WORKSPACE, TASK).claim().orElseThrow()
        .person().value());
  }

  @Test
  void refusesADecisionTheStepDoesNotAccept() {
    store("token-1", "b-1", approvalForm(), 0);

    decide("k-1", "{\"action\":\"choose\",\"exits\":[\"x-maybe\"],"
        + "\"values\":{\"f-note\":\"ok\"}}").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAValueThatIsNotTextNumberBooleanNullOrList() {
    store("token-1", "b-1", approvalForm(), 0);

    decide("k-1", "{\"action\":\"choose\",\"exits\":[\"x-ok\"],"
        + "\"values\":{\"f-note\":{\"a\":1}}}").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void completesWithTheListAsItCame() {
    store("token-1", "b-1", listForm(), 0);

    decide("k-1", "{\"action\":\"complete\",\"values\":{\"f-items\":"
        + "[1500.5,\"2\"]}}").then().statusCode(202);

    Map<String, Object> values = tasks.get(WORKSPACE, TASK).decided()
        .orElseThrow().decision().values();
    assertEquals(List.of(new BigDecimal("1500.5"), "2"),
        values.get("f-items"));
  }

  @Test
  void refusesAListThatIsNotTextsAndNumbersUpToTheLimit() {
    store("token-1", "b-1", listForm(), 0);
    String tooMany = "[" + "1,".repeat(100) + "1]";

    for (String items : List.of("[[1]]", "[true]", "[null]", tooMany)) {
      decide("k-1", "{\"action\":\"complete\",\"values\":{\"f-items\":"
          + items + "}}").then().statusCode(400)
          .body("error.code", equalTo("invalid_input"));
    }
  }

  @Test
  void refusesAnEmptyListOnARequiredListField() {
    store("token-1", "b-1", listForm(), 0);

    decide("k-1", "{\"action\":\"complete\",\"values\":{\"f-items\":"
        + "[]}}").then().statusCode(400)
        .body("error.message", equalTo("Preencha o campo Itens."));
  }

  private static Response completeWithPartners(String key, String rows) {
    return decide(key, "{\"action\":\"complete\",\"values\":"
        + "{\"f-partners\":" + rows + "}}");
  }

  @Test
  void completesWithTheRowsOfTheGroupAsTheyCame() {
    store("token-1", "b-1", partnersForm(), 0);

    completeWithPartners("k-1",
        "[{\"s-name\":\"Ana\",\"s-share\":60.5},{\"s-name\":\"Bruno\"}]")
        .then().statusCode(202)
        .body("decision.values.'f-partners'.'s-name'",
            contains("Ana", "Bruno"));

    TaskDecided decided = assertInstanceOf(TaskDecided.class,
        tasks.facts().get(0));
    assertEquals(
        Map.of("f-partners",
            List.of(
                Map.of("s-name", "Ana", "s-share",
                    new BigDecimal("60.5")),
                Map.of("s-name", "Bruno"))),
        decided.values());
  }

  @Test
  void repeatsTheReceiptOfADecisionWithRows() {
    store("token-1", "b-1", partnersForm(), 0);
    String rows = "[{\"s-name\":\"Ana\",\"s-share\":60}]";

    completeWithPartners("k-1", rows).then().statusCode(202);
    completeWithPartners("k-1", rows).then().statusCode(202);

    assertEquals(1, tasks.writes());
  }

  @Test
  void saysWhichRowOfTheGroupNeedsCorrection() {
    store("token-1", "b-1", partnersForm(), 0);

    completeWithPartners("k-1",
        "[{\"s-name\":\"Ana\"},{\"s-share\":40}]").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.message",
            equalTo("Preencha o campo Sócios, linha 2: Nome."));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesRowsOutsideTheContract() {
    store("token-1", "b-1", partnersForm(), 0);
    String tooManyRows = "[" + "{\"s-name\":\"Ana\"},".repeat(50)
        + "{\"s-name\":\"Ana\"}]";
    StringBuilder cells = new StringBuilder("\"s-name\":\"Ana\"");
    for (int cell = 1; cell <= 10; cell++) {
      cells.append(",\"s-").append(cell).append("\":1");
    }

    for (String rows : List.of("[{}]", "[{\"s-name\":null}]",
        "[{\"s-name\":[\"Ana\"]}]", "[{\"s-name\":{\"a\":1}}]",
        "[{\"s-name\":\"Ana\"},\"Bruno\"]",
        "[\"Bruno\",{\"s-name\":\"Ana\"}]", "[{" + cells + "}]",
        tooManyRows)) {
      completeWithPartners("k-1", rows).then().statusCode(400)
          .body("error.code", equalTo("invalid_input"));
    }
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAnUnknownAction() {
    store("token-1", "b-1", approvalForm(), 0);

    decide("k-1", "{\"action\":\"approve\"}").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesADecisionWithoutTheIdempotencyKey() {
    store("token-1", "b-1", approvalForm(), 0);

    given().contentType(ContentType.JSON).body(CHOOSE).when().post(DECISIONS)
        .then().statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesWhoCannotCompleteTheTasks() {
    store("token-1", "b-1", approvalForm(), 0);
    grant(List.of("tasks:read"));

    decide("k-1", CHOOSE).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    assertEquals(0, tasks.writes());
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    decide("k-1", CHOOSE).then().statusCode(404)
        .body("error.code", equalTo("not_found"));
  }
}
