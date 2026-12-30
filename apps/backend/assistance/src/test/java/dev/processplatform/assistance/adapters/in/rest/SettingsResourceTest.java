package dev.processplatform.assistance.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.hasKey;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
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
class SettingsResourceTest extends ApiTestBase {

  @Test
  void readsTheSettingsWithTheRevisionInTheEtag() {
    given().get(SETTINGS).then().statusCode(200).header("ETag", "\"1\"")
        .body("enabled", is(true)).body("provider", is("anthropic"));
  }

  @Test
  void turnsTheAssistanceOffAndRefusesNewRequests() {
    change("put-1", "\"1\"", false, "anthropic").then().statusCode(200)
        .header("ETag", "\"2\"").body("enabled", is(false));

    create("key-1", TEXT).then().statusCode(409)
        .body("error.code", is("assistance_disabled"));
  }

  @Test
  void requiresTheRevisionThePersonRead() {
    keyed("put-1").contentType(ContentType.JSON).body(body(false, "anthropic"))
        .put(SETTINGS).then().statusCode(428)
        .body("error.code", is("precondition_required"));
    change("put-2", "\"9\"", false, "anthropic").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void requiresTheIdempotencyKeyToChange() {
    given().header("If-Match", "\"1\"").contentType(ContentType.JSON)
        .body(body(false, "anthropic")).put(SETTINGS).then().statusCode(400);

    given().get(SETTINGS).then().body("enabled", is(true));
  }

  @Test
  void doesNotTurnOnWithoutAProvider() {
    store.clear();

    keyed("put-1").header("If-Match", "\"0\"").contentType(ContentType.JSON)
        .body(Map.of("enabled", true)).put(SETTINGS).then().statusCode(409)
        .body("error.code", is("provider_required"));
  }

  @Test
  void letsAMemberReadButOnlyTheAdministratorChange() {
    grants.allow(Scenario.WORKSPACE, AssistancePermission.READ_PROCESSES);

    given().get(SETTINGS).then().statusCode(200);
    change("put-1", "\"1\"", false, "anthropic").then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void refusesTheChangeOfADeletedWorkspace() {
    store.closeWorkspace();

    change("put-1", "\"1\"", false, "anthropic").then().statusCode(403)
        .body("error.code", is("workspace_deleted"));
  }

  @Test
  void showsTheLimitAndTheCommittedSpendOfTheMonth() {
    given().get(SETTINGS).then().statusCode(200)
        .body("spendLimitMicrosUsd", notNullValue())
        .body("spendCommittedMicrosUsd", notNullValue())
        .body("spendMonth", matchesPattern("\\d{4}-\\d{2}"));
  }

  @Test
  void neitherShowsNorReadsTheSpendForWhoCannotManageTheWorkspace() {
    grants.allow(Scenario.WORKSPACE, AssistancePermission.READ_PROCESSES);

    given().get(SETTINGS).then().statusCode(200).body("enabled", is(true))
        .body("$", not(hasKey("spendLimitMicrosUsd")))
        .body("$", not(hasKey("spendCommittedMicrosUsd")))
        .body("$", not(hasKey("spendMonth")));

    assertEquals(0, store.spendReads());
  }

  @Test
  void ignoresTheSpendSentInTheChange() {
    keyed("put-1").header("If-Match", "\"1\"").contentType(ContentType.JSON)
        .body(Map.of("enabled", false, "provider", "anthropic",
            "spendCommittedMicrosUsd", 987_654_321))
        .put(SETTINGS).then().statusCode(200)
        .body("spendCommittedMicrosUsd", not(987_654_321))
        .body("enabled", is(false));
  }

  @Test
  void stillReadsAndChangesWhenTheSpendCannotBeRead() {
    store.loseTheSpend();

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      change("put-1", "\"1\"", false, "anthropic").then().statusCode(200)
          .body("enabled", is(false))
          .body("$", not(hasKey("spendLimitMicrosUsd")))
          .body("$", not(hasKey("spendCommittedMicrosUsd")))
          .body("$", not(hasKey("spendMonth")));

      given().get(SETTINGS).then().statusCode(200)
          .body("$", not(hasKey("spendMonth")));

      assertEquals(2, lines.containing("Spend not read workspaceId=").size());
    }
  }

  private static Response change(String key, String revision, boolean enabled,
      String provider) {
    return keyed(key).header("If-Match", revision)
        .contentType(ContentType.JSON).body(body(enabled, provider))
        .put(SETTINGS);
  }

  private static Map<String, Object> body(boolean enabled, String provider) {
    return Map.of("enabled", enabled, "provider", provider);
  }
}
