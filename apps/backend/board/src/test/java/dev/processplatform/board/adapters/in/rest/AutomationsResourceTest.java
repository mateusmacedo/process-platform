package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;
import dev.processplatform.tracing.fixtures.MeasureLines;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryAutomations;
import dev.processplatform.board.adapters.out.persistence.InMemoryBindings;
import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class AutomationsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final String BOARD = "/v1/workspaces/w-legal/boards/b-compras";
  private static final String RULES = BOARD + "/automations";
  private static final Revision SAVED = new Revision(1);
  private static final Map<String, Object> MOVE_TO_DOING = Map.of("type",
      "move_card", "subject", "EVENT_CARD", "target",
      Map.of("kind", "fixed", "id", "c-doing"));
  private static final Map<String, Object> MOVED = Map.of("kind", "event",
      "type", "card.moved", "version", 1);

  private String rule;

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryAutomations automations;

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryBindings bindings;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storePurchasesWithItsColumns() {
    boards.clear();
    columns.clear();
    automations.clear();
    receipts.clear();
    bindings.clear();
    bindings.put(LEGAL, BindingSamples.version(PURCHASES, BindingSamples.REVIEW,
        1, BindingSamples.terms(DOING)));
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 1, 0, SAVED));
    columns.put(LEGAL, column(TODO, "A fazer", Position.first()));
    columns.put(LEGAL, column(DOING, "Fazendo",
        Position.after(Position.first()).orElseThrow()));
  }

  private static Column column(ColumnId id, String name, Position position) {
    return new Column(id, PURCHASES, name, position, Optional.empty(), false,
        false, 0, Optional.empty(), SAVED);
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private List<String> types() {
    return receipts.facts().stream().map(DomainFact::type).toList();
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  private static Map<String, Object> regra() {
    return Map.of("name", "Move ao fazer", "enabled", true, "trigger", MOVED,
        "actions", List.of(MOVE_TO_DOING));
  }

  private void createRegra() {
    grantInLegal("boards:update", "boards:read");
    String id = json(regra()).when().post(RULES).then().statusCode(201)
        .extract().path("id");
    rule = RULES + "/" + id;
  }

  private String testRun() {
    return rule + "/test-runs";
  }

  @Test
  void createsTheAutomationWithItsLocationAndListsItBack() {
    grantInLegal("boards:update", "boards:read");

    json(regra()).when().post(RULES).then().statusCode(201)
        .header("ETag", "\"1\"")
        .header("Location", notNullValue())
        .body("id", notNullValue())
        .body("name", is("Move ao fazer"))
        .body("trigger.type", is("card.moved"))
        .body("actions[0].target.id", is("c-doing"));

    given().when().get(RULES).then().statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].name", is("Move ao fazer"));
    assertEquals(List.of("automation.created.v1"), types());
  }

  @Test
  void refusesAnAutomationThatDoesNotFitTheBoardWith422AndTheFields() {
    grantInLegal("boards:update");

    json(Map.of("name", " ", "enabled", true, "trigger", Map.of("kind",
        "event", "type", "card.explodiu", "version", 1), "actions",
        List.of(
            Map.of("type", "move_card", "subject", "EVENT_CARD", "target",
                Map.of("kind", "fixed", "id", "c-nenhuma")))))
        .when().post(RULES).then().statusCode(422)
        .body("error.code", is("automation_invalid"))
        .body("error.fields.name", contains("name", "trigger", "actions[0]"));
    assertEquals(List.of(), types());
  }

  @Test
  void createsAScheduledAutomationWithItsIntervalAndSourceColumn() {
    grantInLegal("boards:update");

    json(scheduled("Varredura", 900, "c-doing"))
        .when().post(RULES).then().statusCode(201)
        .body("trigger.kind", is("schedule"))
        .body("trigger.intervalSeconds", is(900))
        .body("trigger.sourceColumnId", is("c-doing"));
  }

  @Test
  void refusesAScheduleWhoseSourceColumnIsNotOnTheBoardWith422() {
    grantInLegal("boards:update");

    json(scheduled("Varredura", 900, "c-nenhuma"))
        .when().post(RULES).then().statusCode(422)
        .body("error.code", is("automation_invalid"))
        .body("error.fields.name", contains("trigger"));
    assertEquals(List.of(), types());
  }

  @Test
  void refusesAScheduleWithoutSourceColumnWith422() {
    grantInLegal("boards:update");

    json(scheduled("Varredura", 900, null))
        .when().post(RULES).then().statusCode(422)
        .body("error.code", is("automation_invalid"))
        .body("error.fields.name", contains("trigger"));
    assertEquals(List.of(), types());
  }

  @Test
  void refusesAScheduleWithBlankSourceColumnOrWithoutIntervalWith422() {
    grantInLegal("boards:update");

    json(scheduled("Varredura", 900, " "))
        .when().post(RULES).then().statusCode(422)
        .body("error.fields.name", contains("trigger"));
    json(Map.of("name", "Varredura", "enabled", true, "trigger",
        Map.of("kind", "schedule", "sourceColumnId", "c-doing"), "actions",
        List.of(Map.of("type", "move_card", "subject", "EVENT_CARD",
            "target", Map.of("kind", "fixed", "id", "c-doing")))))
        .when().post(RULES).then().statusCode(422)
        .body("error.fields.name", contains("trigger"));
    assertEquals(List.of(), types());
  }

  private static Map<String, Object> scheduled(String name, int seconds,
      String sourceColumnId) {
    Map<String, Object> trigger = new HashMap<>();
    trigger.put("kind", "schedule");
    trigger.put("intervalSeconds", seconds);
    trigger.put("sourceColumnId", sourceColumnId);
    return Map.of("name", name, "enabled", true, "trigger", trigger,
        "actions", List.of(Map.of("type", "move_card", "subject",
            "EVENT_CARD", "target", Map.of("kind", "fixed", "id", "c-doing"))));
  }

  @Test
  void createsAnAutomationThatStartsAProcessWhenTheAuthorCanStartIt() {
    grantInLegal("boards:update", "executions:start");
    json(startsTheProcess("contract-review")).when().post(RULES).then()
        .statusCode(201)
        .body("actions[0].type", equalTo("start_process"))
        .body("actions[0].value", equalTo("contract-review"));
  }

  @Test
  void refusesAStartProcessWithoutTheExecutionsStartPermissionWith403() {
    grantInLegal("boards:update");
    json(startsTheProcess("contract-review")).when().post(RULES).then()
        .statusCode(403);
  }

  @Test
  void refusesAnEditStartingAProcessWithoutTheStartPermissionWith403() {
    createRegra();
    grantInLegal("boards:update", "boards:read");
    json(startsTheProcess("contract-review")).header("If-Match", "\"1\"")
        .when().patch(rule).then().statusCode(403);
  }

  @Test
  void refusesAStartProcessOfABindingTheBoardDoesNotPublishWith422() {
    grantInLegal("boards:update", "executions:start");
    json(startsTheProcess("sumiu")).when().post(RULES).then()
        .statusCode(422)
        .body("error.fields.name", hasItem("actions[0]"));
  }

  private static void assertRefusalObserved(CapturedLog log,
      MeasureLines measures) {
    assertEquals(List.of("Write refused: workspace deleted"
        + " effect=automation workspaceId=w-legal"), log.messages());
    assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
    String measure = measures.of("DeletedWorkspaceRefusals").getFirst();
    assertTrue(measure.contains("\"effect\":\"automation\""), measure);
  }

  @Test
  void refusesToCreateAnAutomationOfADeletedWorkspaceWith403() {
    grantInLegal("boards:update", "boards:read");
    automations.refuseWritesWhen(LEGAL::equals);

    try (CapturedLog log = CapturedLog.of(RefusedWrites.class);
        MeasureLines measures = MeasureLines.capture()) {
      json(regra()).when().post(RULES).then().statusCode(403)
          .body("error.code", is("forbidden"));

      assertRefusalObserved(log, measures);
    }
    given().when().get(RULES).then().statusCode(200)
        .body("items", hasSize(0));
  }

  @Test
  void refusesToChangeAnAutomationOfADeletedWorkspaceWith403() {
    createRegra();
    automations.refuseWritesWhen(LEGAL::equals);

    try (CapturedLog log = CapturedLog.of(RefusedWrites.class);
        MeasureLines measures = MeasureLines.capture()) {
      json(Map.of("name", "Outro nome", "enabled", true, "trigger", MOVED,
          "actions", List.of(MOVE_TO_DOING))).header("If-Match", "\"1\"").when()
          .patch(rule).then().statusCode(403)
          .body("error.code", is("forbidden"));

      assertRefusalObserved(log, measures);
    }
    given().when().get(RULES).then().statusCode(200)
        .body("items[0].name", is("Move ao fazer"));
  }

  private static Map<String, Object> startsTheProcess(String binding) {
    return Map.of("name", "Inicia o contrato", "enabled", true, "trigger",
        MOVED, "actions", List.of(Map.of("type", "start_process", "value",
            binding)));
  }

  @Test
  void refusesTheCreationWithoutTheUpdatePermission() {
    grantInLegal("boards:read");

    json(regra()).when().post(RULES).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void editsTheAutomationOnlyWhenTheRevisionIsCurrent() {
    createRegra();

    json(regra()).header("If-Match", "\"9\"").when().patch(rule).then()
        .statusCode(412).body("error.code", is("precondition_failed"));
    json(Map.of("name", "Move ao fazer 2", "enabled", false, "trigger", MOVED,
        "actions", List.of(MOVE_TO_DOING)))
        .header("If-Match", "\"1\"").when().patch(rule).then().statusCode(200)
        .header("ETag", "\"2\"")
        .body("name", is("Move ao fazer 2"))
        .body("enabled", is(false));
  }

  @Test
  void removesTheAutomationAndAnswersNotFoundAfterwards() {
    createRegra();

    given().header("If-Match", "\"1\"").when().delete(rule).then()
        .statusCode(204);
    given().when().get(rule).then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void answersNotFoundForAnAutomationOfAnotherBoard() {
    grantInLegal("boards:read");

    given().when()
        .get(BOARD.replace("b-compras", "b-outro") + "/automations/a-regra")
        .then().statusCode(404);
  }

  @Test
  void answersNotFoundForAnAutomationOfAnotherWorkspace() {
    createRegra();
    AccessClient.JoinedWorkspace legal = new AccessClient.JoinedWorkspace(
        LEGAL.value(), List.of("boards:read"));
    AccessClient.JoinedWorkspace other = new AccessClient.JoinedWorkspace(
        "w-outro", List.of("boards:read"));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(
        new AccessClient.Me("p-ana", List.of(legal, other))));

    given().when()
        .get(rule.replace("/v1/workspaces/w-legal", "/v1/workspaces/w-outro"))
        .then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void theTestRunSaysWhatWouldHappenAndWritesNothing() {
    createRegra();
    int facts = types().size();

    json(Map.of("type", "card.created", "version", 1, "card",
        Map.of("id", "c-1", "column", "c-todo")))
        .when().post(testRun()).then().statusCode(200)
        .body("wouldRun", is(false))
        .body("reason",
            is("O evento de exemplo não é o gatilho da automação."));
    json(Map.of("type", "card.moved", "version", 1, "card",
        Map.of("id", "c-1", "column", "c-todo")))
        .when().post(testRun()).then().statusCode(200)
        .body("wouldRun", is(true))
        .body("plan[0].kind", is("move_card"));
    given().when().get(rule).then().statusCode(200).header("ETag", "\"1\"");
    assertEquals(facts, types().size());
  }

  @Test
  void theTestRunTakesTheTitleSiblingCountsInstantAndCause() {
    createRegra();
    json(Map.of("type", "run.closed", "version", 1, "instant",
        "2026-12-17T12:00:00Z", "cause", "completed", "card",
        Map.of("id", "c-1", "column", "c-todo", "title", "Caixas",
            "siblingsTotal", 3, "siblingsDone", 2)))
        .when().post(testRun()).then().statusCode(200)
        .body("wouldRun", is(false));
  }

  @Test
  void refusesATestRunWithAnInstantThatIsNotIso8601WithInvalidInput() {
    createRegra();
    json(Map.of("type", "card.moved", "version", 1, "instant", "ontem",
        "card", Map.of("id", "c-1", "column", "c-todo")))
        .when().post(testRun()).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesATestRunWhoseDoneSiblingsPassTheTotalWithInvalidInput() {
    createRegra();
    json(Map.of("type", "card.moved", "version", 1, "card",
        Map.of("id", "c-1", "column", "c-todo", "siblingsTotal", 1,
            "siblingsDone", 2)))
        .when().post(testRun()).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void theTestRunNeedsAnEventWithTheCardItAbout() {
    createRegra();

    json(Map.of("type", "card.moved", "version", 1)).when().post(testRun())
        .then().statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void offersTheTemplatesOfTheWorkspace() {
    grantInLegal("boards:read");

    given().when().get("/v1/workspaces/w-legal/automation-templates").then()
        .statusCode(200)
        .body("items", hasSize(4))
        .body("items.key", contains("parentFollowsChildren",
            "parentFollowsArchivedChildren", "processEndMovesCard",
            "childInherits"));
  }
}
