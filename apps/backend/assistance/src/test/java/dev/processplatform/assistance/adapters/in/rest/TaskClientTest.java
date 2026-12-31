package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

/**
 * Com execução, a tarefa é lida pelo id; sem execução (o {@code run} fora do
 * ar), as tarefas abertas do quadro são listadas.
 */
@QuarkusTest
@TestProfile(ExplanationOwnersTestBase.RealOwners.class)
class TaskClientTest extends ExplanationOwnersTestBase {

  private static final String WAITING = "statements.find { it.kind == 'waiting' }.waiting";
  private static final String GAP = "source_unavailable";

  @Test
  void convertsTheTaskOfTheOwner() {
    explain().then().statusCode(200).body(WAITING + ".taskId", is("t-1"))
        .body(WAITING + ".eligible", is(true))
        .body(WAITING + ".candidates.kind", hasItems("role", "anyone"))
        .body(WAITING + ".candidates[0].id", is("role-buyers"))
        .body(WAITING + ".claimedBy", is("person-9"));

    assertEquals(1, receivedAt(TASK_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void saysThatTheTaskWasRefused() {
    refuses(TASK_PATH, 403);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("unreadable.source", hasItem("tasks"));
  }

  @Test
  void ignoresTheTaskThatNoLongerExists() {
    refuses(TASK_PATH, 404);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("limitations.code", not(hasItem(GAP)));
  }

  @ParameterizedTest
  @CsvSource({"500, 1", "502, 2", "503, 2", "504, 2"})
  void goesOnWithoutTheTaskThatFails(int status, int calls) {
    refuses(TASK_PATH, status);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("limitations.code", hasItem(GAP));

    assertEquals(calls, receivedAt(TASK_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void goesOnWithoutTheSlowOrUnreadableTask() {
    delays(TASK_PATH, OwnerBodies.TASK);
    assertTaskGap();

    answers(TASK_PATH, "{\"taskId\":\"segredoDoDono");
    assertTaskGap();
  }

  @Test
  void writesWhyTheTaskWasNotRead() {
    refuses(TASK_PATH, 500);
    assertOneSourceLine("service=task reason=status_500");

    answers(TASK_PATH, "{}");
    assertOneSourceLine("service=task reason=");
  }

  @Test
  void writesWhyTheOpenTasksWereNotRead() {
    refuses(RUNS_PATH, 403);
    refuses(TASKS_PATH, 500);
    assertOneSourceLine("service=task reason=status_500");

    answers(TASKS_PATH, OwnerBodies.page("{}", null));
    assertOneSourceLine("service=task reason=");
  }

  @Test
  void asksTheOpenTasksOfTheBoardPageByPage() {
    refuses(RUNS_PATH, 403);
    answers(TASKS_PATH, OwnerBodies.page(
        OwnerBodies.TASK.replace("\"c-1\"", "\"c-9\"")
            .replace("\"t-1\"", "\"t-9\""),
        "p2"));
    answersPage(TASKS_PATH, "p2",
        OwnerBodies.page(OwnerBodies.TASK, null));

    explain().then().statusCode(200)
        .body("statements.findAll { it.kind == 'waiting' }.waiting.taskId",
            is(List.of("t-1")));

    List<String> queries = receivedAt(TASKS_PATH).stream()
        .map(call -> call.get("query")).toList();
    assertEquals(2, queries.size(), queries::toString);
    for (String query : queries) {
      assertTrue(query.contains("state=open"), query);
      assertTrue(query.contains("boardId=b-1"), query);
    }
    assertTrue(queries.get(1).contains("cursor=p2"), queries.get(1));
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void saysThatTheOpenTasksWereRefused() {
    refuses(RUNS_PATH, 403);
    refuses(TASKS_PATH, 403);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("unreadable.source", hasItem("tasks"));
  }

  @ParameterizedTest
  @CsvSource({"404, 1", "500, 1", "502, 2", "503, 2", "504, 2"})
  void goesOnWithoutTheOpenTasksThatFail(int status, int calls) {
    refuses(RUNS_PATH, 403);
    refuses(TASKS_PATH, status);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("limitations.code", hasItem(GAP))
        .body("statements.kind", not(hasItem("waiting")));

    assertEquals(calls, receivedAt(TASKS_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @ValueSource(strings = {"slow", "{\"items\":[segredoDoDono", "{}"})
  void goesOnWithoutTheSlowOrUnreadableList(String body) {
    refuses(RUNS_PATH, 403);
    if (body.equals("slow")) {
      delays(TASKS_PATH, OwnerBodies.page(OwnerBodies.TASK, null));
    } else {
      answers(TASKS_PATH, body);
    }

    assertTaskGap();
  }

  private static void assertTaskGap() {
    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("limitations.code", hasItem(GAP));
  }
}
