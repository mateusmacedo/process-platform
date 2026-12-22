package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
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
class RunInterventionsResourceTest extends ResourceTestBase {

  private static final String RUN = RUNS + "/r-1";
  private static final String BECAUSE = "{\"reason\":\"Pedido duplicado\"}";

  private static Response post(String path, String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(RUN + path);
  }

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private void inEngine(ProcessRun run, EngineState state) {
    runs.put(WORKSPACE, run.reconcile(state, bySystem("evt-engine")).state());
  }

  @Test
  void asksTheCancellationWithTheReasonAndAnswersTheRunBeingCancelled() {
    store("r-1", "c-1", 0);

    post("/cancellations", "k-1", BECAUSE).then().statusCode(202)
        .header("Location", "/v1/workspaces/w-1/runs/r-1")
        .body("runId", is("r-1")).body("lifecycle", is("cancelling"))
        .body("pending.kind", is("cancel"))
        .body("pending.requestedBy", is("p-ana"))
        .body("pending.reason", is("Pedido duplicado"));

    RunFact.CancellationRequested fact = (RunFact.CancellationRequested) runs
        .facts().get(0);
    assertEquals("run.cancel-requested.v1", fact.type());
    assertEquals("p-ana", fact.occurrence().actor());
    assertEquals("k-1", fact.occurrence().cause());
    assertEquals(Optional.of("Pedido duplicado"), fact.reason());
  }

  @Test
  void cancellingAClosedRunIsRefused() {
    inEngine(store("r-1", "c-1", 0), new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()));

    post("/cancellations", "k-1", "{}").then().statusCode(409)
        .body("error.code", is("run_closed"));
  }

  @Test
  void asksThePauseWithoutAReason() {
    store("r-1", "c-1", 0);

    post("/pauses", "k-1", "{}").then().statusCode(202)
        .body("lifecycle", is("active")).body("pending.kind", is("pause"))
        .body("pending.reason", nullValue());

    assertEquals("run.pause-requested.v1", runs.facts().get(0).type());
  }

  /** A execução "r-1" como filha de "r-0". */
  private void storeChild() {
    ProcessRun mother = store("r-0", "c-1", 0);
    ActivationId origin = new ActivationId("token-1");
    runs.put(WORKSPACE, ProcessRun.startChild(
        new ChildStart(WORKSPACE, new RunId("r-1"),
            new ParentRun(mother.id(), origin), new ProcessRef("p-pay", 3)),
        mother, Optional.empty(), bySystem("rec-1")).state());
  }

  @Test
  void pausingOrResumingAChildIsRefusedButCancellingIsAccepted() {
    storeChild();

    post("/pauses", "k-1", "{}").then().statusCode(409)
        .body("error.code", is("run_is_child"));
    post("/resumptions", "k-2", "{}").then().statusCode(409)
        .body("error.code", is("run_is_child"));
    post("/cancellations", "k-3", "{}").then().statusCode(202)
        .body("lifecycle", is("cancelling"));
  }

  @Test
  void pausingAPausedRunIsRefused() {
    inEngine(store("r-1", "c-1", 0), new EngineState.Paused());

    post("/pauses", "k-1", "{}").then().statusCode(409)
        .body("error.code", is("run_paused"));
  }

  @Test
  void asksTheResumptionOfAPausedRun() {
    inEngine(store("r-1", "c-1", 0), new EngineState.Paused());

    post("/resumptions", "k-1", "{}").then().statusCode(202)
        .body("lifecycle", is("paused")).body("pending.kind", is("resume"));

    assertEquals("run.resume-requested.v1", runs.facts().get(0).type());
  }

  @Test
  void resumingARunThatIsNotPausedIsRefused() {
    store("r-1", "c-1", 0);

    post("/resumptions", "k-1", "{}").then().statusCode(409)
        .body("error.code", is("run_not_paused"));
  }

  @Test
  void theSameRequestAgainAnswersFromTheReceiptWithoutWriting() {
    store("r-1", "c-1", 0);
    post("/pauses", "k-1", "{}").then().statusCode(202);

    post("/pauses", "k-1", "{}").then().statusCode(202)
        .body("pending.kind", is("pause"));

    assertEquals(1, runs.writes());
  }

  @Test
  void theKeyReusedForAnotherRequestIsRefused() {
    store("r-1", "c-1", 0);
    post("/pauses", "k-1", "{}").then().statusCode(202);

    post("/pauses", "k-1", BECAUSE).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void anInterventionNeedsTheKeyAndAShortReason() {
    store("r-1", "c-1", 0);
    String longReason = "{\"reason\":\"" + "x".repeat(501) + "\"}";

    given().contentType(ContentType.JSON).body("{}").when()
        .post(RUN + "/pauses").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    post("/pauses", "k-1", longReason).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void anInterventionNeedsTheManagePermission() {
    store("r-1", "c-1", 0);
    grant(List.of("executions:read"));

    post("/cancellations", "k-1", "{}").then().statusCode(403)
        .body("error.code", is("forbidden"));
    assertEquals(0, runs.writes());
  }

  @Test
  void anInterventionOnARunStillStartingIsNotFound() {
    post("/cancellations", "k-1", "{}").then().statusCode(404)
        .body("error.code", is("not_found"));
  }
}
