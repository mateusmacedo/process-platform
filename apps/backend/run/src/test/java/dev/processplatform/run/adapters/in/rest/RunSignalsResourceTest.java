package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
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
class RunSignalsResourceTest extends ResourceTestBase {

  private static final String SIGNALS = RUNS + "/r-1/signals";
  private static final String PAID = "{\"activationId\":\"token-2\","
      + "\"eventName\":\"pagamento-confirmado\"}";

  private static Response post(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(SIGNALS);
  }

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private ProcessRun storeWaiting() {
    ProcessRun waiting = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.SignalWaitStarted(
            new ActivationId("token-2"), "n-wait", "Esperar pagamento",
            Optional.of("pagamento-confirmado"), Optional.empty()),
            bySystem("evt-wait"))
        .state();
    runs.put(WORKSPACE, waiting);
    return waiting;
  }

  @Test
  void recordsTheSignalForTheWorkerAndAnswersWithTheReceipt() {
    storeWaiting();

    post("k-1", PAID).then().statusCode(202)
        .body("activationId", is("token-2"))
        .body("eventName", is("pagamento-confirmado"))
        .body("receivedAt", notNullValue());

    RunFact.SignalRequested fact = (RunFact.SignalRequested) runs.facts()
        .get(0);
    assertEquals("run.signal-requested.v1", fact.type());
    assertEquals("p-ana", fact.occurrence().actor());
    assertEquals("k-1", fact.signalId());
    assertEquals("token-2", fact.activationId());
  }

  @Test
  void theSameSignalAgainAnswersTheSameReceiptWithoutWriting() {
    storeWaiting();
    String first = post("k-1", PAID).then().statusCode(202).extract()
        .path("receivedAt");

    post("k-1", PAID).then().statusCode(202)
        .body("activationId", is("token-2"))
        .body("eventName", is("pagamento-confirmado"))
        .body("receivedAt", is(first));

    assertEquals(1, runs.writes());
  }

  @Test
  void theKeyReusedForAnotherSignalIsRefused() {
    storeWaiting();
    post("k-1", PAID).then().statusCode(202);

    post("k-1", "{\"activationId\":\"token-2\",\"eventName\":\"outro\"}")
        .then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void aSignalForAnActivationThatDoesNotAwaitItIsRefused() {
    storeWaiting();

    post("k-1", "{\"activationId\":\"token-9\","
        + "\"eventName\":\"pagamento-confirmado\"}").then().statusCode(409)
        .body("error.code", is("activation_not_waiting"));
    post("k-2", "{\"activationId\":\"token-2\",\"eventName\":\"outro\"}")
        .then().statusCode(409)
        .body("error.code", is("activation_not_waiting"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aLateSignalForAWaitThatAlreadyLeftIsRefused() {
    ProcessRun waiting = storeWaiting();
    runs.put(WORKSPACE, waiting.project(new InterpreterEffect.DecisionTaken(
        Optional.of(new ActivationId("token-2")), "n-wait",
        "Esperar pagamento", List.of("expired")), bySystem("evt-expired"))
        .state());

    post("k-1", PAID).then().statusCode(409)
        .body("error.code", is("activation_not_waiting"));
  }

  @Test
  void aPausedRunAcceptsTheSignal() {
    runs.put(WORKSPACE, storeWaiting()
        .reconcile(new EngineState.Paused(), bySystem("evt-paused")).state());

    post("k-1", PAID).then().statusCode(202);
  }

  @Test
  void aSignalForAClosedRunIsRefused() {
    runs.put(WORKSPACE, storeWaiting()
        .reconcile(new EngineState.Closed(Closing.Cause.FAILED,
            Optional.empty(), Optional.empty()), bySystem("evt-fail"))
        .state());

    post("k-1", PAID).then().statusCode(409)
        .body("error.code", is("run_closed"));
  }

  @Test
  void aSignalNeedsTheKeyTheActivationAndAShortEvent() {
    storeWaiting();
    String longEvent = "{\"activationId\":\"token-2\",\"eventName\":\""
        + "x".repeat(501) + "\"}";

    given().contentType(ContentType.JSON).body(PAID).when().post(SIGNALS)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    post("k-1", "{\"eventName\":\"pagamento-confirmado\"}").then()
        .statusCode(400).body("error.code", is("invalid_input"));
    post("k-2", "{\"activationId\":\"token-2\",\"eventName\":\" \"}").then()
        .statusCode(400).body("error.code", is("invalid_input"));
    post("k-3", longEvent).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aSignalNeedsTheManagePermission() {
    storeWaiting();
    grant(List.of("executions:read"));

    post("k-1", PAID).then().statusCode(403)
        .body("error.code", is("forbidden"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aSignalForARunStillStartingIsNotFound() {
    post("k-1", PAID).then().statusCode(404)
        .body("error.code", is("not_found"));
  }
}
