package dev.playground.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import dev.playground.run.core.domain.model.Actor;
import dev.playground.run.core.domain.model.ActivationId;
import dev.playground.run.core.domain.model.Authorship;
import dev.playground.run.core.domain.model.Closing;
import dev.playground.run.core.domain.model.EngineState;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.InterpreterEffect;
import dev.playground.run.core.domain.model.Outcome;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.StepStates;
import dev.playground.run.core.domain.model.TaskForm;
import dev.playground.run.core.domain.model.TimelineEntry;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class RunsResourceTest extends ResourceTestBase {

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private ProcessRun waitingForAna(ProcessRun run) {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of());
    ProcessRun opened = run.project(new InterpreterEffect.StepOpened(
        new ActivationId("token-1"), "n-buy", "Comprar", form,
        Optional.empty(), Optional.empty()),
        bySystem("evt-step")).state();
    ProcessRun waiting = opened.project(
        new InterpreterEffect.MilestoneReached(new ActivationId("milestone-1"),
            "n-buy", "Comprar", "approved"),
        bySystem("evt-step")).state();
    runs.put(WORKSPACE, waiting);
    return waiting;
  }

  @Test
  void answersAnEmptyPageWhenTheWorkspaceHasNoRuns() {
    given().when().get(RUNS).then().statusCode(200).body("items", empty())
        .body("nextCursor", nullValue());
  }

  @Test
  void listsTheRunsByLifecycleAndStart() {
    store("r-2", "c-1", 2);
    store("r-1", "c-2", 1);
    ProcessRun closed = store("r-3", "c-1", 3)
        .reconcile(new EngineState.Closed(Closing.Cause.COMPLETED,
            Optional.of(new Outcome(Outcome.Kind.COMPLETED, "Comprado")),
            Optional.empty()), bySystem("evt-end"))
        .state();
    runs.put(WORKSPACE, closed);

    given().when().get(RUNS).then().statusCode(200)
        .body("items.runId", contains("r-1", "r-2", "r-3"))
        .body("items[2].lifecycle", is("closed"))
        .body("items[2].closing.cause", is("completed"))
        .body("items[2].closing.outcome.label", is("Comprado"));
    given().queryParam("state", "active").when().get(RUNS).then()
        .statusCode(200).body("items.runId", contains("r-1", "r-2"));
    given().queryParam("state", "").queryParam("cursor", "").when().get(RUNS)
        .then().statusCode(200).body("items", hasSize(3));
  }

  @Test
  void pagesWithTheCursorOfThePreviousPage() {
    for (int index = 0; index < 22; index++) {
      store("r-" + (100 + index), "c-1", index);
    }

    String cursor = given().when().get(RUNS).then().statusCode(200)
        .body("items", hasSize(20)).body("nextCursor", notNullValue())
        .extract().path("nextCursor");

    given().queryParam("cursor", cursor).when().get(RUNS).then()
        .statusCode(200).body("items.runId", contains("r-120", "r-121"))
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesAnUnknownLifecycle() {
    given().queryParam("state", "running").when().get(RUNS).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void showsTheRunWithItsStepsAndVersion() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("runId", is("r-1")).body("cardId", is("c-1"))
        .body("boardId", is("b-1")).body("processId", is("p-buy"))
        .body("processVersion", is(2)).body("processName", is("Compras"))
        .body("bindingKey", is("k-buy")).body("bindingVersion", is(3))
        .body("milestones", contains("approved"))
        .body("trigger", is("column")).body("startedBy", is("p-bruno"))
        .body("startedAt", is("2026-12-10T12:00:00Z"))
        .body("lifecycle", is("active"))
        .body("activations[0].taskId", is("r-1.token-1"))
        .body("activations[0].waiting", is("person"))
        .body("activations[0].stepName", is("Comprar"))
        .body("activations[1].taskId", nullValue())
        .body("activations[1].waiting", is("milestone"))
        .body("activations[1].milestone", is("approved"))
        .body("pending", nullValue()).body("closing", nullValue());
  }

  @Test
  void showsTheItemOfTheTaskOfAForEach() {
    TaskForm form = new TaskForm(TaskForm.StepKind.FOR_EACH,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.of(new TaskForm.Item(1, "Gráfica Sul")));
    runs.put(WORKSPACE, store("r-1", "c-1", 0).project(
        new InterpreterEffect.StepOpened(new ActivationId("token-4"),
            "n-quote", "Cotar", form, Optional.empty(), Optional.empty()),
        bySystem("evt-item")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].item.index", is(1))
        .body("activations[0].item.value", is("Gráfica Sul"));
  }

  @Test
  void showsTheStateOfEachStepForTheDiagram() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("n-start", StepStates.State.DONE);
    states.put("n-buy", StepStates.State.ACTIVE);
    states.put("sub/n-join", StepStates.State.WAITING);
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0))
        .markSteps(new StepStates(states, List.of("n-start:out"), Map.of(),
            Map.of("n-loop", new StepStates.Progress(2, 3)))));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("stepStates.states.'n-start'", is("done"))
        .body("stepStates.states.'n-buy'", is("active"))
        .body("stepStates.states.'sub/n-join'", is("waiting"))
        .body("stepStates.takenExits", contains("n-start:out"))
        .body("stepStates.progress.'n-loop'.done", is(2))
        .body("stepStates.progress.'n-loop'.total", is(3));
  }

  @Test
  void showsTheDataEachStepLeftForTheNextOnes() {
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    data.put("n-order", new StepStates.StepData(
        Map.of("valor", 500.0, "urgente", true), Optional.of("Baixo"),
        Optional.of("Sem pressa"), Map.of()));
    data.put("sub", new StepStates.StepData(Map.of(), Optional.empty(),
        Optional.empty(), Map.of("pedido", "P-1")));
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).markSteps(
        new StepStates(Map.of("n-order", StepStates.State.DONE), List.of(),
            data)));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("data.'n-order'.values.valor", is(500.0f))
        .body("data.'n-order'.values.urgente", is(true))
        .body("data.'n-order'.exit", is("Baixo"))
        .body("data.'n-order'.note", is("Sem pressa"))
        .body("data.sub.exit", nullValue())
        .body("data.sub.inputs.pedido", is("P-1"));
  }

  @Test
  void leavesTheStateOfEachStepOutBeforeTheWorkflowSendsIt() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("stepStates", nullValue()).body("data", nullValue());
  }

  @Test
  void aRunStillStartingIsNotFound() {
    given().when().get(RUNS + "/r-9").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void listsTheTimelineFromTheNewest() {
    store("r-1", "c-1", 0);
    RunId run = new RunId("r-1");
    timeline.append(WORKSPACE, run, new TimelineEntry("e-1", "run.started.v1",
        "p-bruno", STARTED, "corr-1", "evt-r-1", "{\"runId\":\"r-1\"}"));
    timeline.append(WORKSPACE, run, new TimelineEntry("e-2", "run.paused.v1",
        "p-ana", STARTED.plusSeconds(60), "corr-2", "k-pause",
        "{\"runId\":\"r-1\"}"));

    given().when().get(RUNS + "/r-1/timeline").then().statusCode(200)
        .body("items.eventId", contains("e-2", "e-1"))
        .body("items[0].type", is("run.paused.v1"))
        .body("items[0].actor", is("p-ana"))
        .body("items[0].occurredAt", is("2026-12-10T12:01:00Z"))
        .body("items[0].correlationId", is("corr-2"))
        .body("items[0].causationId", is("k-pause"))
        .body("items[0].body.runId", is("r-1"))
        .body("nextCursor", nullValue());
  }

  @Test
  void theTimelineOfARunStillStartingIsNotFound() {
    given().when().get(RUNS + "/r-9/timeline").then().statusCode(404);
  }

  @Test
  void listsTheRunsOfACard() {
    store("r-1", "c-1", 0);
    store("r-2", "c-2", 1);
    store("r-3", "c-1", 2);

    given().when().get("/v1/workspaces/w-1/cards/c-1/runs").then()
        .statusCode(200).body("items.runId", contains("r-1", "r-3"))
        .body("nextCursor", nullValue());
  }

  @Test
  void readingNeedsTheReadPermission() {
    store("r-1", "c-1", 0);
    grant(List.of("executions:manage"));

    given().when().get(RUNS).then().statusCode(403)
        .body("error.code", is("forbidden"));
    given().when().get(RUNS + "/r-1").then().statusCode(403);
    given().when().get(RUNS + "/r-1/timeline").then().statusCode(403);
    given().when().get("/v1/workspaces/w-1/cards/c-1/runs").then()
        .statusCode(403);
  }
}
