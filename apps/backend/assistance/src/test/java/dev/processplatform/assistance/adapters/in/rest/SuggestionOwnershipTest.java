package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionChange;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/** A sugestão da Ana, pedida por outra pessoa, com e sem as permissões. */
@QuarkusTest
@TestSecurity(user = "sub-bruno")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SuggestionOwnershipTest extends ApiTestBase {

  private static final AssistancePermission INTENT = AssistancePermission.UPDATE_PROCESSES;
  private static final AssistancePermission READ = AssistancePermission.READ_SUGGESTIONS;
  private static final AssistancePermission MANAGE = AssistancePermission.MANAGE_SUGGESTIONS;

  static Stream<Arguments> outsiders() {
    return Stream.of(Arguments.of((Object) new AssistancePermission[]{INTENT}),
        Arguments.of((Object) new AssistancePermission[]{READ}),
        Arguments.of((Object) new AssistancePermission[]{MANAGE, INTENT}));
  }

  @ParameterizedTest
  @MethodSource("outsiders")
  void doesNotShowNorChangeItWithoutBothReadAndTheIntent(
      AssistancePermission[] permissions) {
    Suggestion ofAna = bruno(permissions);
    String one = SUGGESTIONS + "/" + ofAna.id().value();

    given().get(one).then().statusCode(404).body("error.code",
        is("not_found"));
    keyed("cancel-1").post(one + "/cancel").then().statusCode(404);
    keyed("stop-1").post(one + "/stop").then().statusCode(404);
    given().queryParam("state", "open").get(SUGGESTIONS).then()
        .statusCode(200).body("items", empty());

    assertEquals(SuggestionStatus.PENDING, stored(ofAna).status());
    assertEquals(List.of(), store.stopRequests());
  }

  @Test
  void letsAReaderSeeButNotCancelNorStop() {
    Suggestion ofAna = bruno(READ, INTENT);
    String one = SUGGESTIONS + "/" + ofAna.id().value();

    given().get(one).then().statusCode(200).body("status", is("pending"));
    keyed("cancel-1").post(one + "/cancel").then().statusCode(404);
    keyed("stop-1").post(one + "/stop").then().statusCode(404);
    given().queryParam("state", "open").get(SUGGESTIONS).then()
        .statusCode(200).body("items.id", contains(ofAna.id().value()));

    assertEquals(SuggestionStatus.PENDING, stored(ofAna).status());
  }

  @Test
  void letsAManagerCancelAndRecordsWhoDidIt() {
    Suggestion ofAna = bruno(READ, MANAGE, INTENT);

    try (CapturedLines lines = CapturedLines.of("dev.processplatform");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      keyed("cancel-1")
          .post(SUGGESTIONS + "/" + ofAna.id().value() + "/cancel").then()
          .statusCode(200);

      assertTrue(
          lines.containing(ofAna.id().value()).stream()
              .anyMatch(line -> line.contains(FakeGrants.BRUNO.value())),
          () -> lines.all().toString());
      assertFalse(measures.containing("SuggestionCancellations").isEmpty(),
          () -> measures.all().toString());
    }
    assertEquals(SuggestionStatus.CANCELLED, stored(ofAna).status());
  }

  @Test
  void showsOnlyTheChangesThePersonMaySee() {
    Suggestion ofAna = bruno(INTENT);
    store.addChange(Scenario.WORKSPACE, new SuggestionChange(ofAna.id(),
        FakeGrants.ANA, ofAna.intent(), 4));

    given().get(WS + "/changes").then().statusCode(200).body("items", empty())
        .body("cursor", is("cursor-1"));

    grants.allow(Scenario.WORKSPACE, READ, INTENT);
    given().get(WS + "/changes").then().statusCode(200)
        .body("items.resource.id", contains(ofAna.id().value()))
        .body("items[0].resource.type", is("suggestion"))
        .body("items[0].resource.revision", is(4));
  }

  private Suggestion bruno(AssistancePermission... permissions) {
    Suggestion ofAna = seeded("key-1", Duration.ofSeconds(5));
    grants.allow(Scenario.WORKSPACE, permissions);
    grants.actAs(FakeGrants.BRUNO);
    return ofAna;
  }

  private Suggestion stored(Suggestion suggestion) {
    return store.data().stored(Scenario.WORKSPACE, suggestion.id());
  }
}
