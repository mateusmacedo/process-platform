package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.PartKind;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceProvider;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * O que os testes das rotas dividem: os dublês, esvaziados a cada teste, o
 * espaço w-1 ligado e a Ana com todas as permissões nele.
 */
abstract class ApiTestBase {

  static final String WS = "/v1/workspaces/w-1";
  static final String BASE = WS + "/assistance";
  static final String SUGGESTIONS = BASE + "/suggestions";
  static final String SETTINGS = BASE + "/settings";
  static final String TEXT = "Acima de R$ 5.000 vai para a diretoria";

  @Inject
  StubStore store;

  @Inject
  StubGrants grants;

  @Inject
  StubDrafts drafts;

  @Inject
  StubOpenRequests openRequests;

  @BeforeEach
  void startEmpty() {
    store.clear();
    grants.clear();
    drafts.clear();
    openRequests.clear();
    grants.allowEverything(Scenario.WORKSPACE);
    grants.actAs(FakeGrants.ANA);
    store.data().seed(enabledSinceYesterday(Scenario.WORKSPACE));
  }

  static AssistanceSettings enabledSinceYesterday(WorkspaceId workspace) {
    return AssistanceSettings.untouched(workspace).change(true,
        InferenceProvider.ANTHROPIC, 0, FakeGrants.ANA,
        Instant.now().minus(Duration.ofDays(1)));
  }

  static Map<String, Object> request(String text) {
    return Map.of("intent", "editBranch", "text", text, "answers", List.of(),
        "base",
        Map.of("processId", Scenario.PROCESS, "draftRevision",
            Scenario.REVISION, "editorChange", 3, "levelPath", List.of()),
        "selection", Map.of("nodeId", Purchase.DECISION, "branchId",
            Purchase.HIGH, "fieldId", ""));
  }

  static RequestSpecification keyed(String key) {
    return given().header("Idempotency-Key", key);
  }

  static Response create(String key, String text) {
    return keyed(key).contentType(ContentType.JSON).body(request(text))
        .post(SUGGESTIONS);
  }

  static String createdId(String key) {
    return create(key, TEXT).then().statusCode(202).extract().path("id");
  }

  /** Um pedido da Ana, feito há {@code age}, gravado sem passar pela rota. */
  Suggestion seeded(String key, Duration age) {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
            new IdempotencyKey(key)),
        Scenario.WORKSPACE, FakeGrants.ANA, "hash-" + key);
    Suggestion suggestion = Suggestion.requested(origin,
        Scenario.branchRequest(TEXT), Purchase.graph(), Scenario.LIMITS,
        Instant.now().minus(age));
    store.seed(suggestion);
    return suggestion;
  }

  void seedParts(SuggestionId id, int count) {
    for (int seq = 1; seq <= count; seq++) {
      store.addPart(id, new SuggestionPart(seq, PartKind.UNDERSTANDING, null,
          null, "parte " + seq, null, null, "", 0, ""));
    }
  }
}
