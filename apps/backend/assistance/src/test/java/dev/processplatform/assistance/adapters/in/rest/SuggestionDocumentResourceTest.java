package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.process.graph.domain.model.Node;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

/** O desenho em edição que vem no pedido de "Descrever processo". */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SuggestionDocumentResourceTest extends ApiTestBase {

  @Test
  void readsTheEditingDocumentInsteadOfTheStoredDraft() {
    String id = accepted("key-1", document("Início"));

    assertEquals(List.of("start", "end"),
        store.data()
            .stored(Scenario.WORKSPACE, new SuggestionId(id)).material()
            .design().nodes().stream().map(Node::id).toList());
  }

  @ParameterizedTest
  @ValueSource(strings = {"texto", "12"})
  void refusesADocumentThatIsNotADrawing(String unreadable) {
    ask("key-1", unreadable).then().statusCode(400)
        .body("error.code", is("invalid_input"));

    assertEquals(0, store.data().count());
  }

  @Test
  void countsTheDocumentInTheLimitOfTheContext() {
    ask("key-1", document("a".repeat(70_000))).then().statusCode(422)
        .body("error.code", is("context_too_large"));

    assertEquals(0, store.data().count());
  }

  @Test
  void refusesTheSameKeyWithAnotherDocument() {
    accepted("key-1", document("Início"));

    ask("key-1", document("Começo")).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void stillReadsTheProcessWithThePermissionOfThePerson() {
    drafts.failWith(AssistanceError.notFound());

    ask("key-1", document("Início")).then().statusCode(404);

    assertEquals(0, store.data().count());
  }

  @Test
  void refusesTheDescriptionWithoutThePermissionToCreate() {
    grants.allow(Scenario.WORKSPACE, AssistancePermission.READ_PROCESSES);

    ask("key-1", null).then().statusCode(403)
        .body("error.code", is("forbidden"));

    assertEquals(0, store.data().count());
  }

  private static String accepted(String key, Object document) {
    return ask(key, document).then().statusCode(202).extract().path("id");
  }

  private static Response ask(String key, Object document) {
    Map<String, Object> body = new HashMap<>(request(TEXT));
    body.put("intent", "describeProcess");
    body.remove("selection");
    if (document != null) {
      body.put("document", document);
    }
    return keyed(key).contentType(ContentType.JSON).body(body)
        .post(SUGGESTIONS);
  }

  private static Map<String, Object> document(String startLabel) {
    return Map.of("version", 2, "lanes", List.of(), "graph",
        Map.of("nodes",
            List.of(
                node("start", "start", 0,
                    Map.of("label", startLabel, "trigger", "manual")),
                node("end", "end", 280,
                    Map.of("label", "Fim", "outcome", "completed"))),
            "edges",
            List.of(Map.of("id", "start-end", "source", "start", "target",
                "end", "sourceHandle", "out", "targetHandle", "in"))));
  }

  private static Map<String, Object> node(String id, String type, int y,
      Map<String, Object> data) {
    return Map.of("id", id, "type", type, "position",
        Map.of("x", 40, "y", y), "data", data);
  }
}
