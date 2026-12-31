package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SuggestionResolutionResourceTest extends ApiTestBase {

  private static final String APPLIED = """
      {"resolution":"applied","validation":{"errors":1,"warnings":2}}""";
  private static final String DISCARDED = """
      {"resolution":"discarded","validation":null}""";

  @Test
  void storesTheOutcomeAndAnswersWithoutBody() {
    String id = createdId("key-1");

    resolve(id, "resolution-1", APPLIED).then().statusCode(204);

    RecordedResolution stored = recorded(id);
    assertEquals(SuggestionResolution.APPLIED, stored.resolution());
    assertEquals(new ValidationTally(1, 2), stored.validation());
  }

  @Test
  void storesAnOutcomeThatValidatedNothing() {
    String id = createdId("key-1");

    resolve(id, "resolution-1", DISCARDED).then().statusCode(204);

    assertNull(recorded(id).validation());
  }

  @Test
  void writesOneLineAndOneMeasureWithoutTheTextOfThePerson() {
    String id = createdId("key-1");

    try (CapturedLines lines = CapturedLines.of("dev.processplatform");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      resolve(id, "resolution-1", APPLIED).then().statusCode(204);

      List<String> written = lines.containing("suggestion_resolved");
      assertEquals(1, written.size(), () -> lines.all().toString());
      for (String field : List.of(id, "editBranch", "applied",
          "validationErrors=1", "validationWarnings=2")) {
        assertEquals(1, written.stream().filter(line -> line.contains(field))
            .count(), field + " " + written);
      }
      List<String> counted = measures
          .containing("\"SuggestionResolutions\":1");
      assertEquals(1, counted.size(), () -> measures.all().toString());
      assertEquals(1,
          counted.stream()
              .filter(line -> line.contains("\"editBranch\"")
                  && line.contains("\"applied\""))
              .count(),
          counted.toString());
      assertEquals(List.of(), lines.containing(TEXT));
      assertEquals(List.of(), measures.containing(TEXT));
    }
  }

  @Test
  void logsTheRepetitionWithoutAnotherOutcomeLineOrMeasure() {
    String id = createdId("key-1");
    resolve(id, "resolution-1", APPLIED).then().statusCode(204);

    try (CapturedLines lines = CapturedLines.of("dev.processplatform");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      resolve(id, "resolution-2", APPLIED).then().statusCode(204);

      assertFalse(lines.containing(id).isEmpty(),
          () -> lines.all().toString());
      assertEquals(List.of(), lines.containing("validationErrors="));
      assertEquals(List.of(), measures.containing("\"SuggestionResolutions\""));
    }
  }

  @Test
  void refusesAnotherOutcomeAndKeepsTheFirst() {
    String id = createdId("key-1");
    resolve(id, "resolution-1", APPLIED).then().statusCode(204);

    try (CapturedLines lines = CapturedLines.of("dev.processplatform");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      resolve(id, "resolution-2", DISCARDED).then().statusCode(409)
          .body("error.code", is("resolution_conflict"));

      assertFalse(lines.containing(id).isEmpty(),
          () -> lines.all().toString());
      assertEquals(List.of(), measures.containing("\"SuggestionResolutions\""));
    }
    assertEquals(SuggestionResolution.APPLIED, recorded(id).resolution());
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"resolution\":\"accepted\"}",
      "{\"validation\":{\"errors\":0,\"warnings\":0}}",
      "{\"resolution\":\"applied\",\"validation\":{\"errors\":-1,\"warnings\":0}}",
      "{\"resolution\":\"applied\",\"validation\":{\"errors\":0,\"warnings\":-1}}",
      "{\"resolution\":\"applied\",\"validation\":{\"errors\":0}}",
      "{\"resolution\":\"applied\",\"validation\":{\"warnings\":0}}"})
  void refusesAnOutcomeItCannotRead(String body) {
    String id = createdId("key-1");

    resolve(id, "resolution-1", body).then().statusCode(400)
        .body("error.code", is("invalid_input"));

    assertNull(recorded(id));
  }

  @Test
  void refusesWithoutTheIdempotencyKeyOrTheBody() {
    String id = createdId("key-1");

    given().contentType(ContentType.JSON).body(APPLIED)
        .post(resolutionOf(id)).then().statusCode(400);
    keyed("resolution-1").contentType(ContentType.JSON).post(resolutionOf(id))
        .then().statusCode(400);

    assertNull(recorded(id));
  }

  @Test
  void refusesSomeoneWhoReadsButDidNotAsk() {
    String id = createdId("key-1");
    grants.actAs(FakeGrants.BRUNO);

    resolve(id, "resolution-1", APPLIED).then().statusCode(403)
        .body("error.code", is("forbidden"));

    assertNull(recorded(id));
  }

  @Test
  void doesNotFindTheSuggestionOfAnotherWorkspace() {
    String id = createdId("key-1");
    grants.allowEverything(Scenario.OTHER_WORKSPACE);
    String other = "/v1/workspaces/w-2/assistance/suggestions/" + id
        + "/resolution";

    keyed("resolution-1").contentType(ContentType.JSON).body(APPLIED)
        .post(other).then().statusCode(404)
        .body("error.code", is("not_found"));

    assertNull(recorded(id));
  }

  @Test
  void hidesAWorkspaceThePersonDoesNotSee() {
    String id = createdId("key-1");
    grants.clear();

    resolve(id, "resolution-1", APPLIED).then().statusCode(404)
        .body("error.code", is("not_found"));

    assertNull(recorded(id));
  }

  private static String resolutionOf(String id) {
    return SUGGESTIONS + "/" + id + "/resolution";
  }

  private static Response resolve(String id, String key, String body) {
    return keyed(key).contentType(ContentType.JSON).body(body)
        .post(resolutionOf(id));
  }

  private RecordedResolution recorded(String id) {
    return store.data()
        .resolutionOf(Scenario.WORKSPACE, new SuggestionId(id)).await()
        .indefinitely();
  }
}
