package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasKey;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.InMemoryAssistance;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.Explanation;
import dev.processplatform.assistance.core.domain.model.FieldSuggestion;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.StepChange;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SuggestionsResourceTest extends ApiTestBase {

  @Test
  void acceptsARequestStoresItAndQueuesOnlyOnce() {
    String id = createdId("key-1");

    assertEquals(1, store.data().count());
    assertEquals(List.of(id),
        store.data().sent().stream().map(SuggestionId::value).toList());
    given().get(SUGGESTIONS + "/" + id).then().statusCode(200)
        .body("id", is(id)).body("status", is("pending"))
        .body("partial", is(false)).body("parts", empty())
        .body("testAnswer", is(true));
  }

  @Test
  void showsTheStageTheRevisionAndTheDeadlineWhileItIsAwaited() {
    String id = createdId("key-1");

    given().get(SUGGESTIONS + "/" + id).then().statusCode(200)
        .body("stage", is("queued")).body("revision", is(1))
        .body("deadline", notNullValue())
        .body("$", not(hasKey("stageTool")));
  }

  @Test
  void repeatingTheSameKeyAnswersTheSameSuggestion() {
    String first = createdId("key-1");

    String again = createdId("key-1");

    assertEquals(first, again);
    assertEquals(1, store.data().count());
  }

  @Test
  void refusesTheSameKeyWithAnotherBody() {
    createdId("key-1");

    create("key-1", "outro texto").then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));

    assertEquals(1, store.data().count());
  }

  @Test
  void refusesEveryWriteWithoutTheIdempotencyKey() {
    String id = createdId("key-1");

    given().contentType(ContentType.JSON).body(request(TEXT))
        .post(SUGGESTIONS).then().statusCode(400);
    given().post(SUGGESTIONS + "/" + id + "/cancel").then().statusCode(400);
    given().post(SUGGESTIONS + "/" + id + "/stop").then().statusCode(400);

    assertEquals(SuggestionStatus.PENDING, onlyStored(id).status());
    assertEquals(List.of(), store.stopRequests());
  }

  @Test
  void refusesANewRequestWhenTheAssistanceIsOff() {
    store.clear();

    try (CapturedLines measures = CapturedLines
        .of("dev.processplatform.metrics")) {
      create("key-1", TEXT).then().statusCode(409)
          .body("error.code", is("assistance_disabled"));

      assertFalse(measures.containing("\"RequestRefusals\":1").isEmpty(),
          () -> measures.all().toString());
    }

    assertEquals(0, store.data().count());
    assertEquals(List.of(), store.data().sent());
  }

  @Test
  void acceptsATextAtTheLimitAndRefusesOneCharacterMore() {
    create("key-1", "a".repeat(4_000)).then().statusCode(202);

    create("key-2", "a".repeat(4_001)).then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.fields[0].name", is("text"));
    assertEquals(1, store.data().count());
  }

  @Test
  void refusesTheRequestWhenTheSpendLimitOfTheMonthIsReached() {
    store.data().spend(Scenario.WORKSPACE, InMemoryAssistance.LIMIT_MICROS,
        Instant.now());

    try (CapturedLines measures = CapturedLines
        .of("dev.processplatform.metrics")) {
      create("key-1", TEXT).then().statusCode(409)
          .body("error.code", is("spend_limit_reached"));

      assertFalse(measures.containing("\"SpendRefusals\":1").isEmpty(),
          () -> measures.all().toString());
      assertEquals(List.of(), measures.containing(TEXT));
    }
    assertEquals(0, store.data().count());
  }

  @Test
  void answers503WhenTheQueueDoesNotAnswer() {
    store.data().takeQueueDown();

    create("key-1", TEXT).then().statusCode(503)
        .body("error.code", is("queue_unavailable"));
  }

  @Test
  void refusesTheFourthOpenRequestOfTheSamePerson() {
    createdId("key-1");
    createdId("key-2");
    createdId("key-3");

    create("key-4", TEXT).then().statusCode(429)
        .body("error.code", is("too_many_suggestions"));

    assertEquals(3, store.data().count());
    createdId("key-1");
  }

  @Test
  void cancellingFreesTheSlotOfAnOpenRequest() {
    String first = createdId("key-1");
    createdId("key-2");
    createdId("key-3");

    keyed("cancel-1").post(SUGGESTIONS + "/" + first + "/cancel").then()
        .statusCode(200);

    createdId("key-4");
  }

  @Test
  void cancelsAPendingSuggestionAndStopsDeliveringItsParts() {
    String id = createdId("key-1");
    seedParts(onlyStored(id).id(), 2);

    keyed("cancel-1").post(SUGGESTIONS + "/" + id + "/cancel").then()
        .statusCode(200);
    keyed("cancel-1").post(SUGGESTIONS + "/" + id + "/cancel").then()
        .statusCode(200);

    given().get(SUGGESTIONS + "/" + id).then().statusCode(200)
        .body("status", is("cancelled")).body("parts", empty());
  }

  @Test
  void asksAPendingSuggestionToStop() {
    String id = createdId("key-1");

    keyed("stop-1").post(SUGGESTIONS + "/" + id + "/stop").then()
        .statusCode(200);

    assertEquals(List.of(onlyStored(id).id()), store.stopRequests());
  }

  @Test
  void doesNotAskAConcludedSuggestionToStop() {
    Suggestion done = seeded("key-1", Duration.ofSeconds(5));
    store.data().seed(done.cancelled());

    keyed("stop-1")
        .post(SUGGESTIONS + "/" + done.id().value() + "/stop").then()
        .statusCode(200);

    assertEquals(List.of(), store.stopRequests());
  }

  @Test
  void showsAsExpiredASuggestionOlderThanItsValidity() {
    Suggestion old = seeded("key-1", Duration.ofHours(2));

    given().get(SUGGESTIONS + "/" + old.id().value()).then().statusCode(200)
        .body("status", is("expired"));
  }

  @Test
  void showsAsTimedOutASuggestionPastItsDeadline() {
    Suggestion late = seeded("key-1", Duration.ofMinutes(3));

    given().get(SUGGESTIONS + "/" + late.id().value()).then().statusCode(200)
        .body("status", is("failed")).body("failure", is("timed_out"))
        .body("$", not(hasKey("unknownData")));
  }

  @Test
  void returnsOnlyThePartsAfterTheOneAlreadySeen() {
    String id = createdId("key-1");
    seedParts(onlyStored(id).id(), 3);
    String one = SUGGESTIONS + "/" + id;

    given().get(one).then().statusCode(200)
        .body("parts.seq", contains(1, 2, 3))
        .body("parts[0].kind", is("understanding"));
    given().queryParam("afterPart", 2).get(one).then()
        .body("parts.seq", contains(3));
    given().queryParam("afterPart", 3).get(one).then().body("parts", empty());
    given().queryParam("afterPart", -1).get(one).then()
        .body("parts.seq", contains(1, 2, 3));
  }

  @Test
  void answersAReadySuggestionWithTheReviewedProposalAndItsWarnings() {
    Suggestion ready = seeded("key-1", Duration.ofSeconds(5));
    store.data().seed(ready.ready(new Proposal(List.of(), List.of(), List.of(),
        new Explanation("Porque sim", List.of(), List.of(),
            new FieldSuggestion("", "")),
        List.of("n-approval"),
        List.of(new StepChange("n-1", Map.of("assignee", "ana"),
            Map.of("assignee", "bia"))),
        false)));

    given().get(SUGGESTIONS + "/" + ready.id().value()).then()
        .statusCode(200).body("status", is("ready"))
        .body("proposal.explanation.text", is("Porque sim"))
        .body("proposal.bypassedApprovals", contains("n-approval"))
        .body("proposal.changedSteps.nodeId", contains("n-1"))
        .body("proposal.changedSteps[0].before.assignee", is("ana"))
        .body("proposal.changedSteps[0].after.assignee", is("bia"));
  }

  @Test
  void answersNoProposalWhileTheSuggestionIsAwaited() {
    String id = createdId("key-1");

    given().get(SUGGESTIONS + "/" + id).then().statusCode(200)
        .body("$", not(hasKey("proposal")));
  }

  @Test
  void refusesToReadAnIdentifierThatIsNotOne() {
    given().get(SUGGESTIONS + "/" + "a".repeat(129)).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesTheRequestOfADeletedWorkspaceThatStillAnswersPermissions() {
    store.closeWorkspace();

    create("key-1", TEXT).then().statusCode(403)
        .body("error.code", is("workspace_deleted"));
    assertEquals(List.of(), store.data().sent());
  }

  @Test
  void hidesAWorkspaceThePersonDoesNotSeeInEveryRoute() {
    String id = createdId("key-1");
    grants.clear();

    create("key-2", TEXT).then().statusCode(404)
        .body("error.code", is("not_found"));
    given().get(SUGGESTIONS + "/" + id).then().statusCode(404);
    given().queryParam("state", "open").get(SUGGESTIONS).then()
        .statusCode(404);
    keyed("cancel-1").post(SUGGESTIONS + "/" + id + "/cancel").then()
        .statusCode(404);
    keyed("stop-1").post(SUGGESTIONS + "/" + id + "/stop").then()
        .statusCode(404);
    given().get(SETTINGS).then().statusCode(404);
    keyed("put-1").header("If-Match", "\"1\"").contentType(ContentType.JSON)
        .body(Map.of("enabled", false, "provider", "anthropic"))
        .put(SETTINGS).then().statusCode(404);
    given().get(WS + "/changes").then().statusCode(404);
  }

  @Test
  void doesNotFindTheSuggestionOfAnotherWorkspace() {
    String id = createdId("key-1");
    grants.allowEverything(Scenario.OTHER_WORKSPACE);
    store.data().seed(enabledSinceYesterday(Scenario.OTHER_WORKSPACE));
    String other = "/v1/workspaces/w-2/assistance/suggestions/" + id;

    given().get(other).then().statusCode(404)
        .body("error.code", is("not_found"));
    keyed("cancel-1").post(other + "/cancel").then().statusCode(404);
    keyed("stop-1").post(other + "/stop").then().statusCode(404);

    assertEquals(SuggestionStatus.PENDING, onlyStored(id).status());
  }

  @Test
  void listsTheOpenRequestsOfTheProcess() {
    String id = createdId("key-1");

    given().queryParam("state", "open")
        .queryParam("processId", Scenario.PROCESS).get(SUGGESTIONS).then()
        .statusCode(200).body("items.id", contains(id));
    given().queryParam("state", "open").queryParam("processId", "p-other")
        .get(SUGGESTIONS).then().statusCode(200)
        .body("items", hasSize(0));
  }

  static Stream<Arguments> coreRefusals() {
    return Stream.of(
        Arguments.of(AssistanceError.forbidden(), 403, "forbidden"),
        Arguments.of(AssistanceError.notFound(), 404, "not_found"),
        Arguments.of(AssistanceError.draftChanged(), 412, "draft_changed"),
        Arguments.of(AssistanceError.contextTooLarge(), 422,
            "context_too_large"));
  }

  @ParameterizedTest
  @MethodSource("coreRefusals")
  void answersEachRefusalWithItsStatusAndCode(AssistanceError refusal,
      int status, String code) {
    drafts.failWith(refusal);

    create("key-1", TEXT).then().statusCode(status).body("error.code",
        is(code));
  }

  private Suggestion onlyStored(String id) {
    return store.data().stored(Scenario.WORKSPACE,
        new SuggestionId(id));
  }
}
