package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.adapters.out.persistence.InMemoryBindings;
import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCardTypes;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.persistence.InMemoryStartOccurrences;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.adapters.out.rest.ProcessClient;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class BoardBindingsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final String BINDINGS = "/v1/workspaces/w-legal/boards/b-compras/bindings";
  private static final String REVIEW = BINDINGS + "/contract-review";
  private static final String ACTIVATION = """
      {"triggerColumnId": "c-todo", "processId": "proc-contratos",
       "processVersion": 5,
       "milestones": [{"milestone": "Em análise", "columnId": "c-doing"}],
       "guardedColumnIds": ["c-doing"],
       "manualColumnChangesDuringRun": "blocked"}
      """;
  private static final String BY_EVENT = """
      {"trigger": "event", "triggerColumnId": "c-todo",
       "processId": "proc-contratos", "processVersion": 5}
      """;
  private static final String STARTS = """
      {"graph": {"nodes": [
        {"id": "hand", "type": "start", "data": {"label": "Pedido"}},
        {"id": "desk", "type": "start", "data": {"label": "Balcão"}},
        {"id": "month", "type": "start", "data": {"label": "Todo mês",
          "eventDefinitions": [{"id": "def-month", "type": "timer"}]}},
        {"id": "order", "type": "start", "data": {"label": "Chegou",
          "eventDefinitions": [{"id": "def-order", "type": "message",
            "messageRef": "msg-1"}]}}], "edges": []},
       "declarations": {"messages": [
         {"id": "msg-1", "name": "pedido-recebido"}]}}
      """;

  private static final String SECRET = "valor-que-ninguem-ve";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCardTypes cardTypes;

  @Inject
  InMemoryBindings bindings;

  @Inject
  InMemoryStartOccurrences occurrences;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @InjectMock
  @RestClient
  ProcessClient process;

  @BeforeEach
  void storePurchases() {
    boards.clear();
    columns.clear();
    cardTypes.clear();
    bindings.clear();
    occurrences.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 1, 0, SAVED));
    Position first = Position.first();
    columns.put(LEGAL, new Column(TODO, PURCHASES, "A fazer", first,
        Optional.empty(), false, false, 0, Optional.empty(), SAVED));
    columns.put(LEGAL, new Column(DOING, PURCHASES, "Fazendo",
        Position.after(first).orElseThrow(), Optional.empty(), false, false, 0,
        Optional.empty(), SAVED));
  }

  /**
   * WHY: o fake dos vínculos é o mesmo bean em todas as classes de teste, e o
   * vínculo deixado aqui iniciaria execuções nos movimentos das outras.
   */
  @AfterEach
  void forgetTheBindings() {
    bindings.clear();
    occurrences.clear();
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void publish(boolean active, String document) throws Exception {
    when(process.version(anyString(), anyString(), anyString(), anyInt()))
        .thenReturn(Uni.createFrom().item(new ProcessClient.Version(5, active,
            new ObjectMapper().readTree(document))));
  }

  private void publishReviewing() throws Exception {
    publish(true, """
        {"graph": {"nodes": [{"id": "n1", "type": "task",
          "data": {"milestone": "Em análise"}}], "edges": []}}
        """);
  }

  private void processAnswers(Throwable failure) {
    when(process.version(anyString(), anyString(), anyString(), anyInt()))
        .thenReturn(Uni.createFrom().failure(failure));
  }

  @Test
  void listsTheBindingsInUseOfTheBoard() {
    grantInLegal("boards:read");
    bindings.put(LEGAL, BindingSamples.version(PURCHASES,
        BindingSamples.REVIEW, 2, BindingSamples.terms(TODO)));

    given().when().get(BINDINGS).then().statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].bindingKey", is("contract-review"))
        .body("items[0].version", is(2))
        .body("items[0].trigger.kind", is("column"))
        .body("items[0].trigger.event", is("card.enteredColumn"))
        .body("items[0].trigger.origin", is("human"))
        .body("items[0].trigger.columnId", is("c-todo"))
        .body("items[0].trigger.cardTypeMatch", is("any"))
        .body("items[0].trigger.cardTypeId", nullValue())
        .body("items[0].processVersion", is(5))
        .body("items[0].manualColumnChangesDuringRun", is("allowed"))
        .body("items[0]", not(hasKey("occurrences")));
  }

  @Test
  void showsTheOccurrencesThatDidNotBecomeACard() {
    grantInLegal("boards:read");
    bindings.put(LEGAL,
        BindingSamples.byEvent(PURCHASES, BindingSamples.REVIEW, 2,
            BindingSamples.byEvent(TODO), BindingSamples.timer("month")));
    occurrences.put(LEGAL, waitingOccurrence());
    refuse(Instant.parse("2026-12-26T14:00:00Z"));
    refuse(Instant.parse("2026-12-26T14:05:32Z"));

    String shown = given().when().get(BINDINGS).then().statusCode(200)
        .body("items[0].occurrences.waiting", is(1))
        .body("items[0].occurrences.refused", hasSize(1))
        .body("items[0].occurrences.refused[0].code",
            is("binding_version_replaced"))
        .body("items[0].occurrences.refused[0].count", is(2))
        .body("items[0].occurrences.refused[0].lastAt",
            is("2026-12-26T14:05:32Z"))
        .extract().asString();

    assertFalse(shown.contains(SECRET));
  }

  private static OccurrenceWait waitingOccurrence() {
    RunStartPoint start = RunStartPoint.byEvent("month",
        ProcessStart.Kind.TIMER, "def-month", Map.of("mes", SECRET));
    EventStartRequest request = new EventStartRequest(PURCHASES,
        BindingSamples.REVIEW, 2, new RunId("run-9"), "Compras: Todo mês",
        new EventOccurrence("b-compras/contract-review/month/1", start));
    return new OccurrenceWait(request, TODO,
        Instant.parse("2026-12-26T14:00:00Z"),
        new Causation("evt-9", "correlation-9"), ChainLink.person());
  }

  private void refuse(Instant at) {
    occurrences.put(LEGAL,
        new StartOccurrences.Refused(PURCHASES, BindingSamples.REVIEW,
            OccurrenceRefusal.BINDING_VERSION_REPLACED, at,
            Optional.empty()));
  }

  @Test
  void activatesTheBindingThatStartsByEventWithTheStartsItWaitsFor()
      throws Exception {
    grantInLegal("boards:update", "boards:read");
    publish(true, STARTS);

    given().contentType(ContentType.JSON).body(BY_EVENT).when().put(REVIEW)
        .then().statusCode(200).body("trigger.kind", is("event"))
        .body("trigger.event", is("process.startOccurred"))
        .body("trigger.origin", is("system"))
        .body("trigger.columnId", is("c-todo"))
        .body("trigger.cardTypeMatch", is("default"))
        .body("trigger", not(hasKey("startNodeId")))
        .body("trigger.starts.nodeId", contains("month", "order"))
        .body("trigger.starts[0].kind", is("timer"))
        .body("trigger.starts[0]", not(hasKey("eventName")))
        .body("trigger.starts[1].name", is("Chegou"))
        .body("trigger.starts[1].eventName", is("pedido-recebido"));
    given().when().get(BINDINGS).then().statusCode(200)
        .body("items[0].trigger.starts", hasSize(2));
  }

  @Test
  void asksForTheStartWhenTheProcessHasMoreThanOneWithoutAnEvent()
      throws Exception {
    grantInLegal("boards:update");
    publish(true, STARTS);
    String without = ACTIVATION.replace(
        "\"milestones\": [{\"milestone\": \"Em análise\","
            + " \"columnId\": \"c-doing\"}],",
        "");

    given().contentType(ContentType.JSON).body(without).when().put(REVIEW)
        .then().statusCode(422).body("error.code", is("binding_invalid"))
        .body("error.fields.name", contains("startNodeId"));
    given().contentType(ContentType.JSON)
        .body(without.replace("{\"triggerColumnId\"",
            "{\"startNodeId\": \"desk\", \"triggerColumnId\""))
        .when().put(REVIEW).then().statusCode(200)
        .body("trigger.kind", is("column"))
        .body("trigger.startNodeId", is("desk"))
        .body("trigger", not(hasKey("starts")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"\"startNodeId\": \"hand\"",
      "\"cardTypeMatch\": \"any\"", "\"cardTypeId\": \"t-1\"",
      "\"trigger\": \"timer\""})
  void refusesWhatDoesNotGoWithABindingByEvent(String extra) {
    grantInLegal("boards:update");
    String replaced = extra.startsWith("\"trigger\"")
        ? BY_EVENT.replace("\"trigger\": \"event\"", extra)
        : BY_EVENT.replace("{", "{" + extra + ", ");

    given().contentType(ContentType.JSON).body(replaced).when().put(REVIEW)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    assertEquals(List.of(), bindings.versions());
  }

  @Test
  void acceptsTheStandardTypeInABindingByEvent() throws Exception {
    grantInLegal("boards:update");
    publish(true, STARTS);

    given().contentType(ContentType.JSON)
        .body(BY_EVENT.replace("{", "{\"cardTypeMatch\": \"default\", "))
        .when().put(REVIEW).then().statusCode(200);
  }

  @Test
  void activatesTheFirstVersionWithTheVersionInTheEtag() throws Exception {
    grantInLegal("boards:update");
    publishReviewing();

    given().contentType(ContentType.JSON).body(ACTIVATION).when().put(REVIEW)
        .then().statusCode(200).header("ETag", is("\"1\""))
        .body("bindingKey", is("contract-review"))
        .body("version", is(1))
        .body("processId", is("proc-contratos"))
        .body("milestones[0].milestone", is("Em análise"))
        .body("milestones[0].columnId", is("c-doing"))
        .body("guardedColumnIds", contains("c-doing"))
        .body("manualColumnChangesDuringRun", is("blocked"))
        .body("onAutomatedMoveAtCapacity", is("exceed"))
        .body("activatedBy", is("p-ana"));
    verify(process).version(anyString(), anyString(), anyString(), anyInt());
    assertEquals(1, bindings.versions().size());
  }

  @Test
  void keepsTheVersionThatWaitsForTheSlotOfTheFullColumn() throws Exception {
    grantInLegal("boards:update");
    publishReviewing();

    given().contentType(ContentType.JSON)
        .body(ACTIVATION.replace("\"blocked\"}",
            "\"blocked\", \"onAutomatedMoveAtCapacity\": \"wait\"}"))
        .when().put(REVIEW).then().statusCode(200)
        .body("onAutomatedMoveAtCapacity", is("wait"));
    given().contentType(ContentType.JSON)
        .body(ACTIVATION.replace("\"blocked\"}",
            "\"blocked\", \"onAutomatedMoveAtCapacity\": \"queue\"}"))
        .when().put(REVIEW).then().statusCode(400);

    assertEquals(AutomatedMoveAtCapacity.WAIT,
        bindings.versions().get(0).terms().atCapacity());
  }

  @Test
  void answersTheRepeatedActivationFromTheReceipt() throws Exception {
    grantInLegal("boards:update");
    publishReviewing();

    given().header(FreshKeys.HEADER, "ativar-1").contentType(ContentType.JSON)
        .body(ACTIVATION).when().put(REVIEW).then().statusCode(200);
    given().header(FreshKeys.HEADER, "ativar-1").contentType(ContentType.JSON)
        .body(ACTIVATION).when().put(REVIEW).then().statusCode(200)
        .header("ETag", is("\"1\"")).body("version", is(1));

    assertEquals(1, bindings.versions().size());
  }

  @Test
  void refusesAVersionThatIsNotPublishedWithTheFieldAndTheReason() {
    grantInLegal("boards:update");
    processAnswers(new WebApplicationException(404));

    given().contentType(ContentType.JSON).body(ACTIVATION).when().put(REVIEW)
        .then().statusCode(422).body("error.code", is("binding_invalid"))
        .body("error.fields[0].name", is("processVersion"))
        .body("error.fields[0].message",
            is("A versão 5 do processo não está publicada."));
  }

  @Test
  void refusesADeactivatedVersionAndAnUnknownMilestone() throws Exception {
    grantInLegal("boards:update");
    publish(false, "{\"graph\": {\"nodes\": [], \"edges\": []}}");

    given().contentType(ContentType.JSON).body(ACTIVATION).when().put(REVIEW)
        .then().statusCode(422)
        .body("error.fields.name",
            contains("processVersion", "milestones[0].milestone"));
  }

  @Test
  void endsWithoutEffectWhenTheProcessDoesNotAnswer() {
    grantInLegal("boards:update");
    processAnswers(new ProcessingException("timeout"));

    given().contentType(ContentType.JSON).body(ACTIVATION).when().put(REVIEW)
        .then().statusCode(503).body("error.code", is("process_unavailable"));
    assertEquals(List.of(), bindings.versions());
  }

  @Test
  void refusesThePersonWhoCannotReadTheProcess() {
    grantInLegal("boards:update");
    processAnswers(new WebApplicationException(403));

    given().contentType(ContentType.JSON).body(ACTIVATION).when().put(REVIEW)
        .then().statusCode(403).body("error.code", is("forbidden"));
  }

  @Test
  void refusesAMalformedKeyOrBodyBeforeAskingTheProcess() {
    grantInLegal("boards:update");

    given().contentType(ContentType.JSON).body(ACTIVATION).when()
        .put(BINDINGS + "/Revisao").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    given().contentType(ContentType.JSON)
        .body("{\"triggerColumnId\": \"c-todo\", \"processId\": \"p\","
            + " \"processVersion\": 1, \"cardTypeMatch\": \"catalog\"}")
        .when().put(REVIEW).then().statusCode(400);
    given().contentType(ContentType.JSON)
        .body("{\"triggerColumnId\": \"c-todo\", \"processId\": \"p\"}")
        .when().put(REVIEW).then().statusCode(400);
    verify(process, never()).version(anyString(), anyString(), anyString(),
        anyInt());
  }

  @Test
  void refusesAnOutdatedIfMatch() throws Exception {
    grantInLegal("boards:update");
    publishReviewing();
    bindings.put(LEGAL, BindingSamples.version(PURCHASES,
        BindingSamples.REVIEW, 2, BindingSamples.terms(TODO)));

    given().header("If-Match", "\"1\"").contentType(ContentType.JSON)
        .body(ACTIVATION).when().put(REVIEW).then().statusCode(412);
    given().header("If-Match", "\"2\"").contentType(ContentType.JSON)
        .body(ACTIVATION).when().put(REVIEW).then().statusCode(200)
        .header("ETag", is("\"3\""));
  }

  @Test
  void asksForThePermissionToUpdateTheBoard() {
    grantInLegal("boards:read");

    given().contentType(ContentType.JSON).body(ACTIVATION).when().put(REVIEW)
        .then().statusCode(403);
  }
}
