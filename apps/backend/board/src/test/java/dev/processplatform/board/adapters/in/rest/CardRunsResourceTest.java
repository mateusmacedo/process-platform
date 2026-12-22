package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBindings;
import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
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
import io.restassured.response.ExtractableResponse;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardRunsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final String CONTRACT = "/v1/workspaces/w-legal/cards/card-7";
  private static final String RUNS = CONTRACT + "/runs";
  private static final String MOVES = CONTRACT + "/moves";
  private static final String START = "{\"bindingKey\": \"contract-review\"}";
  private static final String TO_DOING = "{\"columnId\": \"c-doing\"}";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryBindings bindings;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheContractAndTheBinding() {
    boards.clear();
    columns.clear();
    cards.clear();
    bindings.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 1, SAVED));
    Position first = Position.first();
    columns.put(LEGAL, new Column(TODO, PURCHASES, "A fazer", first,
        Optional.empty(), false, false, 1, Optional.of(first), SAVED));
    columns.put(LEGAL, new Column(DOING, PURCHASES, "Fazendo",
        Position.after(first).orElseThrow(), Optional.empty(), false, false, 0,
        Optional.empty(), SAVED));
    cards.put(LEGAL, new Card(new CardId("card-7"), PURCHASES, TODO, 7, first,
        "Revisar contrato", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), 0, SAVED));
    bindings.put(LEGAL, BindingSamples.version(PURCHASES,
        BindingSamples.REVIEW, 2, BindingSamples.terms(DOING)));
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

  private ExtractableResponse<Response> start(String key) {
    return given().header(FreshKeys.HEADER, key).contentType(ContentType.JSON)
        .body(START).when().post(RUNS).then().extract();
  }

  private List<DomainFact> startRequests() {
    return receipts.facts().stream()
        .filter(RunStartRequested.class::isInstance).toList();
  }

  @Test
  void startsTheRunByHandWithTheLocationOfTheRun() {
    grantInLegal("executions:start");

    ExtractableResponse<Response> started = start("iniciar-1");

    assertEquals(202, started.statusCode());
    String runId = started.path("runId");
    assertEquals("/v1/workspaces/w-legal/runs/" + runId,
        started.header("Location"));
    assertEquals("\"2\"", started.header("ETag"));
    assertEquals(Boolean.TRUE, started.path("startPending"));
    assertEquals(1, startRequests().size());
  }

  @Test
  void answersTheSameRunToTheRepeatedStart() {
    grantInLegal("executions:start");
    String first = start("iniciar-1").path("runId");

    ExtractableResponse<Response> again = start("iniciar-1");

    assertEquals(202, again.statusCode());
    assertEquals(first, again.path("runId"));
    assertEquals("/v1/workspaces/w-legal/runs/" + first,
        again.header("Location"));
    assertEquals(Boolean.TRUE, again.path("startPending"));
    assertEquals(1, startRequests().size());
  }

  @Test
  void refusesASecondRunWhileTheCardHasOne() {
    grantInLegal("executions:start");
    start("iniciar-1");

    given().contentType(ContentType.JSON).body(START).when().post(RUNS).then()
        .statusCode(409).body("error.code", is("card_has_active_run"));
  }

  @Test
  void refusesABindingThatTheBoardDoesNotHave() {
    grantInLegal("executions:start");

    given().contentType(ContentType.JSON)
        .body("{\"bindingKey\": \"outro\"}").when().post(RUNS).then()
        .statusCode(422).body("error.code", is("binding_invalid"))
        .body("error.fields[0].name", is("bindingKey"));
  }

  @Test
  void asksForThePermissionToStartExecutions() {
    grantInLegal("boards:update");

    given().contentType(ContentType.JSON).body(START).when().post(RUNS).then()
        .statusCode(403);
  }

  @Test
  void reservesTheRunWhenThePersonMovesTheCardToTheTriggerColumn() {
    grantInLegal("boards:update", "boards:read");

    String runId = given().header(FreshKeys.HEADER, "mover-1")
        .contentType(ContentType.JSON).body(TO_DOING).when().post(MOVES)
        .then().statusCode(200).body("columnId", is("c-doing"))
        .body("runId", notNullValue()).body("startPending", is(true))
        .extract().path("runId");

    given().header(FreshKeys.HEADER, "mover-1").contentType(ContentType.JSON)
        .body(TO_DOING).when().post(MOVES).then().statusCode(200)
        .body("runId", is(runId)).body("startPending", is(true));
    given().when().get(CONTRACT).then().statusCode(200)
        .body("runId", is(runId)).body("startPending", is(false));
    assertEquals(1, startRequests().size());
  }

  @Test
  void movesWithoutStartToAColumnWithoutBinding() {
    grantInLegal("boards:update");
    bindings.clear();

    given().contentType(ContentType.JSON).body(TO_DOING).when().post(MOVES)
        .then().statusCode(200).body("runId", nullValue())
        .body("startPending", is(false));
    assertEquals(List.of(), startRequests());
  }

  @Test
  void showsTheRunReservedByAnotherRequestWithoutPendingStart() {
    grantInLegal("executions:start", "boards:update");
    String runId = start("iniciar-1").path("runId");

    given().contentType(ContentType.JSON).body(TO_DOING).when().post(MOVES)
        .then().statusCode(200).body("runId", is(runId))
        .body("startPending", is(false))
        .body("revision", is(3)).header("ETag", startsWith("\"3"));
  }

  @Test
  void reservesTheRunWhenThePersonCreatesTheCardInTheTriggerColumn() {
    grantInLegal("boards:update");
    String create = "{\"columnId\": \"c-doing\", \"title\": \"Contrato\"}";

    String runId = given().header(FreshKeys.HEADER, "criar-1")
        .contentType(ContentType.JSON).body(create).when()
        .post("/v1/workspaces/w-legal/boards/b-compras/cards").then()
        .statusCode(201).body("columnId", is("c-doing"))
        .body("runId", notNullValue()).body("startPending", is(true))
        .extract().path("runId");

    given().header(FreshKeys.HEADER, "criar-1").contentType(ContentType.JSON)
        .body(create).when()
        .post("/v1/workspaces/w-legal/boards/b-compras/cards").then()
        .statusCode(201).body("runId", is(runId))
        .body("startPending", is(true));
    assertEquals(1, startRequests().size());
  }
}
