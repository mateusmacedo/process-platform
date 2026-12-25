package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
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
class RunMessagesResourceTest extends ResourceTestBase {

  private static final String MESSAGES = RUNS + "/r-1/messages";
  private static final String PAID = "{\"activationId\":\"token-2\","
      + "\"messageName\":\"pagamento\","
      + "\"values\":{\"valor\":10,\"cliente\":\"Ana\"}}";
  private static final String BARE = "{\"activationId\":\"token-2\","
      + "\"messageName\":\"pagamento\"}";

  private static Response post(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(MESSAGES);
  }

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private ProcessRun storeWaiting() {
    MessageListener listener = new MessageListener(
        new MessageSubscription("n-wait", "token-2", "pagamento"),
        "Esperar pagamento", Optional.empty());
    ProcessRun waiting = store("r-1", "c-1", 0).project(
        new InterpreterEffect.MessageListeners(List.of(listener)),
        bySystem("evt-wait")).state();
    runs.put(WORKSPACE, waiting);
    return waiting;
  }

  private RunFact.MessageRequested onlyRequest() {
    assertEquals(1, runs.facts().size());
    return (RunFact.MessageRequested) runs.facts().get(0);
  }

  @Test
  void recordsTheMessageForTheWorkerAndAnswersWithTheReceipt() {
    storeWaiting();

    post("k-1", PAID).then().statusCode(202)
        .body("activationId", is("token-2"))
        .body("messageName", is("pagamento"))
        .body("receivedAt", notNullValue());

    RunFact.MessageRequested fact = onlyRequest();
    assertEquals("p-ana", fact.occurrence().actor());
    assertEquals("k-1", fact.messageId());
    assertEquals("token-2", fact.activationId());
    assertEquals(Map.of("valor", 10.0, "cliente", "Ana"), fact.values());
  }

  @Test
  void theMessageWithoutALoadGoesWithoutValues() {
    storeWaiting();

    post("k-1", BARE).then().statusCode(202);

    assertEquals(Map.of(), onlyRequest().values());
  }

  @Test
  void theSameMessageAgainAnswersTheSameReceiptWithoutWriting() {
    storeWaiting();
    String first = post("k-1", PAID).then().statusCode(202).extract()
        .path("receivedAt");

    post("k-1", PAID).then().statusCode(202)
        .body("activationId", is("token-2"))
        .body("messageName", is("pagamento"))
        .body("receivedAt", is(first));

    assertEquals(1, runs.writes());
  }

  @Test
  void theKeyReusedForAnotherLoadIsRefused() {
    storeWaiting();
    post("k-1", PAID).then().statusCode(202);

    post("k-1", BARE).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void aMessageThatTheActivationDoesNotAwaitIsRefused() {
    storeWaiting();

    post("k-1", BARE.replace("token-2", "token-9")).then().statusCode(409)
        .body("error.code", is("activation_not_waiting"));
    post("k-2", BARE.replace("pagamento", "estorno")).then().statusCode(409)
        .body("error.code", is("activation_not_waiting"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aMessageForAClosedRunIsRefused() {
    runs.put(WORKSPACE, storeWaiting()
        .reconcile(new EngineState.Closed(Closing.Cause.FAILED,
            Optional.empty(), Optional.empty()), bySystem("evt-fail"))
        .state());

    post("k-1", PAID).then().statusCode(409)
        .body("error.code", is("run_closed"));
  }

  @Test
  void aMessageNeedsTheKeyTheActivationAndAShortName() {
    storeWaiting();

    given().contentType(ContentType.JSON).body(PAID).when().post(MESSAGES)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    post("k-1", "{\"messageName\":\"pagamento\"}").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    post("k-2", BARE.replace("pagamento", " ")).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    post("k-3", BARE.replace("pagamento", "x".repeat(501))).then()
        .statusCode(400).body("error.code", is("invalid_input"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aValueThatIsAnObjectIsRefused() {
    storeWaiting();

    post("k-1", "{\"activationId\":\"token-2\","
        + "\"messageName\":\"pagamento\","
        + "\"values\":{\"anexo\":{\"key\":\"k\"}}}").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aMessageNeedsTheManagePermission() {
    storeWaiting();
    grant(List.of("executions:read"));

    post("k-1", PAID).then().statusCode(403)
        .body("error.code", is("forbidden"));
    assertEquals(0, runs.writes());
  }

  @Test
  void aMessageForARunStillStartingIsNotFound() {
    post("k-1", PAID).then().statusCode(404)
        .body("error.code", is("not_found"));
  }
}
