package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.adapters.out.persistence.InMemoryBindings;
import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCardTypes;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.adapters.out.rest.ProcessClient;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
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

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCardTypes cardTypes;

  @Inject
  InMemoryBindings bindings;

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
        .body("items[0].trigger.event", is("card.enteredColumn"))
        .body("items[0].trigger.origin", is("human"))
        .body("items[0].trigger.columnId", is("c-todo"))
        .body("items[0].trigger.cardTypeMatch", is("any"))
        .body("items[0].trigger.cardTypeId", nullValue())
        .body("items[0].processVersion", is(5))
        .body("items[0].manualColumnChangesDuringRun", is("allowed"));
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
