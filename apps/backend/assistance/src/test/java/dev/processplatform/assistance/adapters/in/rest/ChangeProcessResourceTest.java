package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class ChangeProcessResourceTest extends ApiTestBase {

  @Inject
  StubCatalog catalog;

  @BeforeEach
  void offerTheCatalog() {
    catalog.clear();
  }

  @Test
  void keepsTheWholeDesignAndTheActivitiesOfTheWorkspace() {
    String id = ask("muda-1", "changeProcess").then().statusCode(202)
        .extract().path("id");

    Suggestion kept = store.data().stored(Scenario.WORKSPACE,
        new SuggestionId(id));
    assertEquals(SuggestionIntent.CHANGE_PROCESS, kept.intent());
    assertEquals(Purchase.graph().nodes().size(),
        kept.material().design().nodes().size());
    assertEquals(List.of(StubCatalog.RESERVE), kept.material().activities());
  }

  @Test
  void readsNoActivityForARequestThatDoesNotDraw() {
    catalog.failWith(AssistanceError.forbidden());

    create("muda-2", TEXT).then().statusCode(202);
  }

  @Test
  void refusesWhoCannotReadTheCatalog() {
    catalog.failWith(AssistanceError.forbidden());

    ask("muda-3", "changeProcess").then().statusCode(403);
  }

  @Test
  void refusesWhoCannotChangeProcesses() {
    grants.clear();
    grants.actAs(FakeGrants.ANA);
    grants.allow(Scenario.WORKSPACE, AssistancePermission.READ_PROCESSES);

    ask("muda-4", "changeProcess").then().statusCode(403);
  }

  @Test
  void refusesAnIntentThatDoesNotExist() {
    ask("muda-5", "apagarProcesso").then().statusCode(400).body("error.code",
        is("invalid_input"));
  }

  private static Response ask(String key, String intent) {
    Map<String, Object> body = new HashMap<>(
        request("Troque o nome da última etapa"));
    body.put("intent", intent);
    body.remove("selection");
    return keyed(key).contentType(ContentType.JSON).body(body)
        .post(SUGGESTIONS);
  }
}
