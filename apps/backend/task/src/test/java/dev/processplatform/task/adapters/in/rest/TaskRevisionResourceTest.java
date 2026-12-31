package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskRevisionResourceTest extends ResourceTestBase {

  private static final String TASK_PATH = TASKS + "/r-1.token-1";
  private static final String PRIORITY = TASK_PATH + "/priority";
  private static final String CLAIM = TASK_PATH + "/claims/current";
  private static final String ASSIGNMENTS = TASK_PATH + "/assignments";
  private static final String TO_ANYONE = "{\"candidates\":[{\"kind\":"
      + "\"anyone\"}]}";

  @BeforeEach
  void storeATaskClaimedByAna() {
    tasks.put(WORKSPACE,
        claimedBy(store("token-1", "b-1", approvalForm(), 0), "p-ana"));
    grant(List.of("tasks:read", "tasks:complete", "tasks:assign"));
  }

  private static RequestSpecification command(String key, String revision) {
    RequestSpecification request = given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON);
    if (revision == null) {
      return request;
    }
    return request.header("If-Match", revision);
  }

  private static ValidatableResponse prioritize(String key, String revision,
      int priority) {
    return command(key, revision).body("{\"priority\":" + priority + "}")
        .when().put(PRIORITY).then();
  }

  private static ValidatableResponse release(String key, String revision) {
    return command(key, revision).when().delete(CLAIM).then();
  }

  private static ValidatableResponse assign(String key, String revision) {
    return command(key, revision).body(TO_ANYONE).when().post(ASSIGNMENTS)
        .then();
  }

  private static void assertPreconditionRequired(ValidatableResponse reply) {
    reply.statusCode(428)
        .body("error.code", equalTo("precondition_required"));
  }

  private static void assertPreconditionFailed(ValidatableResponse reply) {
    reply.statusCode(412).body("error.code", equalTo("precondition_failed"));
  }

  @Test
  void theSecondPersonWhoChangesThePriorityReadTheSameTaskIsRefused() {
    prioritize("k-1", "\"1\"", 1).statusCode(200);

    assertPreconditionFailed(prioritize("k-2", "\"1\"", 9));
    given().when().get(TASK_PATH).then().body("priority", equalTo(1));
  }

  @Test
  void theReadAnswersTheRevisionInTheBodyAndInTheETag() {
    given().when().get(TASK_PATH).then().statusCode(200)
        .header("ETag", "\"1\"").body("revision", equalTo(1));
  }

  @Test
  void theChangeAnswersTheRevisionItSaved() {
    prioritize("k-1", "\"1\"", 1).statusCode(200).header("ETag", "\"2\"")
        .body("revision", equalTo(2));
  }

  @Test
  void readsTheRevisionWithoutQuotesAndWithTheWeakMark() {
    prioritize("k-1", "1", 1).statusCode(200);
    prioritize("k-2", "W/\"2\"", 2).statusCode(200);
  }

  @Test
  void refusesAnIfMatchThatIsNotARevision() {
    prioritize("k-1", "\"abc\"", 1).statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void repeatsTheStoredAnswerAfterTheRevisionMoved() {
    prioritize("k-1", "\"1\"", 1).statusCode(200);

    prioritize("k-1", "\"1\"", 1).statusCode(200)
        .header("ETag", "\"2\"").body("priority", equalTo(1));
  }

  @Test
  void takesTheSameKeyAgainWithTheRevisionReadAfterTheRefusal() {
    assertPreconditionFailed(prioritize("k-1", "\"0\"", 1));

    prioritize("k-1", "\"1\"", 1).statusCode(200);
  }

  @Test
  void refusesWhoHasNoPermissionBeforeAskingForTheRevision() {
    grant(List.of("tasks:read"));

    prioritize("k-1", null, 1).statusCode(403);
  }

  @Test
  void measuresTheRefusedRevision() {
    try (MeasureLines measures = MeasureLines.capture()) {
      assertPreconditionFailed(prioritize("k-1", "\"0\"", 1));

      assertTrue(measures.of("RequestRefusals").getFirst()
          .contains("precondition_failed"));
    }
  }

  @Test
  void refusesAPriorityChangeWithoutTheRevisionThatWasRead() {
    assertPreconditionRequired(prioritize("k-1", null, 1));
  }

  @Test
  void refusesAReleaseWithAStaleRevision() {
    assertPreconditionFailed(release("k-1", "\"0\""));
  }

  @Test
  void refusesAReleaseWithoutTheRevisionThatWasRead() {
    assertPreconditionRequired(release("k-1", null));
  }

  @Test
  void refusesAnAssignmentWithAStaleRevision() {
    assertPreconditionFailed(assign("k-1", "\"0\""));
  }

  @Test
  void refusesAnAssignmentWithoutTheRevisionThatWasRead() {
    assertPreconditionRequired(assign("k-1", null));
  }
}
