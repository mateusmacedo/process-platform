package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TaskForm;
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
class RunAdHocActivitiesResourceTest extends ResourceTestBase {

  private static final String AD_HOC = RUNS + "/r-1/ad-hoc-activities";
  private static final String DUE = "2999-12-28T21:00:00Z";
  private static final String CALL = "{\"name\":\"Ligar para o fornecedor\","
      + "\"instructions\":\"Confirmar o prazo.\",\"dueAt\":\"" + DUE
      + "\",\"candidates\":[{\"kind\":\"group\",\"id\":\"g-buyers\"}]}";

  private static Response open(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(AD_HOC);
  }

  private static Response cancel(String key, String activation) {
    return given().header("Idempotency-Key", key).when()
        .post(AD_HOC + "/" + activation + "/cancellations");
  }

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private ProcessRun storeWithAdHoc() {
    TaskForm form = new TaskForm(TaskForm.StepKind.AD_HOC,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of());
    ProcessRun run = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.StepOpened(
            new ActivationId("ad-hoc-1"), "ad-hoc-1", "Conferir", form,
            Optional.empty(), Optional.empty()), bySystem("evt-open"))
        .state();
    runs.put(WORKSPACE, run);
    return run;
  }

  @Test
  void recordsTheTaskForTheWorkerAndAnswersWithTheRequest() {
    storeWithAdHoc();

    open("k-1", CALL).then().statusCode(202).body("requestId", is("k-1"));

    RunFact.AdHocActivityRequested fact = (RunFact.AdHocActivityRequested) runs
        .facts().get(0);
    assertEquals("run.ad-hoc-activity-requested.v1", fact.type());
    assertEquals("p-ana", fact.occurrence().actor());
    assertEquals("k-1", fact.requestId());
    assertEquals("Ligar para o fornecedor", fact.name());
    assertEquals(Optional.of("Confirmar o prazo."), fact.instructions());
    assertEquals(Optional.of(Instant.parse(DUE)), fact.dueAt());
    assertEquals(new TaskCandidates(List.of(
        new TaskCandidate(TaskCandidate.Kind.GROUP, "g-buyers"))),
        fact.candidates());
  }

  @Test
  void theNameIsEnough() {
    storeWithAdHoc();

    open("k-1", "{\"name\":\"Ligar\"}").then().statusCode(202);

    RunFact.AdHocActivityRequested fact = (RunFact.AdHocActivityRequested) runs
        .facts().get(0);
    assertEquals(new TaskCandidates(List.of()), fact.candidates());
    assertEquals(Optional.empty(), fact.dueAt());
  }

  @Test
  void theSameRequestAgainAnswersTheSameReceiptWithoutWriting() {
    storeWithAdHoc();
    open("k-1", CALL).then().statusCode(202);

    open("k-1", CALL).then().statusCode(202).body("requestId", is("k-1"));

    assertEquals(1, runs.writes());
    open("k-1", "{\"name\":\"Outra\"}").then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void theRunShowsWhichTaskIsAdHocAndItIsCancelled() {
    storeWithAdHoc();
    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].activationId", is("ad-hoc-1"))
        .body("activations[0].waiting", is("person"))
        .body("activations[0].adHoc", is(true));

    cancel("k-1", "ad-hoc-1").then().statusCode(202)
        .body("requestId", is("k-1"));

    RunFact.AdHocActivityCancelRequested fact = (RunFact.AdHocActivityCancelRequested) runs
        .facts().get(0);
    assertEquals("run.ad-hoc-activity-cancel-requested.v1", fact.type());
    assertEquals("ad-hoc-1", fact.activationId());
    assertEquals("k-1", fact.requestId());
  }

  @Test
  void onlyAnOpenAdHocTaskIsCancelled() {
    storeWithAdHoc();

    cancel("k-1", "ad-hoc-9").then().statusCode(409)
        .body("error.code", is("activation_not_waiting"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aPausedOrClosedRunRefusesTheRequest() {
    ProcessRun run = storeWithAdHoc();
    runs.put(WORKSPACE, run
        .reconcile(new EngineState.Paused(), bySystem("evt-paused")).state());
    open("k-1", CALL).then().statusCode(409)
        .body("error.code", is("run_paused"));

    runs.put(WORKSPACE, run.reconcile(new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()),
        bySystem("evt-fail")).state());
    open("k-2", CALL).then().statusCode(409)
        .body("error.code", is("run_closed"));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}", "{\"name\":\" \"}",
      "{\"name\":\"Ligar\",\"dueAt\":\"2999-12-28\"}",
      "{\"name\":\"Ligar\",\"dueAt\":\"2020-01-01T00:00:00Z\"}",
      "{\"name\":\"Ligar\",\"candidates\":[null]}",
      "{\"name\":\"Ligar\",\"candidates\":[{\"kind\":\"group\"}]}",
      "{\"name\":\"Ligar\",\"candidates\":"
          + "[{\"kind\":\"card-assignee\",\"id\":\"x\"}]}",
      "{\"name\":\"Ligar\",\"candidates\":"
          + "[{\"kind\":\"role\",\"id\":\"r-1\"},"
          + "{\"kind\":\"role\",\"id\":\"r-1\"}]}"})
  void anInvalidRequestIsRefused(String body) {
    storeWithAdHoc();

    open("k-1", body).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    assertEquals(0, runs.writes());
  }

  @Test
  void theTextsHaveALimitAndTheKeyIsNeeded() {
    storeWithAdHoc();

    open("k-1", "{\"name\":\"" + "x".repeat(AdHocCommand.MAX_NAME + 1)
        + "\"}").then().statusCode(400);
    open("k-2", "{\"name\":\"Ligar\",\"instructions\":\""
        + "x".repeat(AdHocCommand.MAX_INSTRUCTIONS + 1) + "\"}").then()
        .statusCode(400);
    given().contentType(ContentType.JSON).body(CALL).when().post(AD_HOC)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aRunStillStartingIsNotFound() {
    open("k-1", CALL).then().statusCode(404)
        .body("error.code", is("not_found"));
  }
}
