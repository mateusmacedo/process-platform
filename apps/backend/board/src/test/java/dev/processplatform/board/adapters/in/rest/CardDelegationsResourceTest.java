package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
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
import dev.processplatform.board.adapters.out.rest.TaskClient;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.TaskCompletionRequested;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;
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
import jakarta.ws.rs.WebApplicationException;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardDelegationsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final String CONTRACT = "/v1/workspaces/w-legal/cards/card-7";
  private static final String DELEGATIONS = CONTRACT + "/delegations";
  private static final String MOVES = CONTRACT + "/moves";
  private static final String TASK = "{\"taskId\": \"run-1.token-3\"}";
  private static final BoardBindingVersion REVIEW = BindingSamples.version(
      PURCHASES, BindingSamples.REVIEW, 2, BindingSamples.terms(TODO));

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

  @InjectMock
  @RestClient
  TaskClient task;

  @BeforeEach
  void storeTheRunningContract() {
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
        Optional.empty(), false, false, 0, Optional.empty(), SAVED));
    columns.put(LEGAL, new Column(DOING, PURCHASES, "Fazendo",
        Position.after(first).orElseThrow(), Optional.empty(), false, false, 1,
        Optional.of(first), SAVED));
    cards.put(LEGAL, CardRunning.reserve(contract(DOING),
        new CardRunning.Start(new RunId("run-1"), REVIEW, RunTrigger.MANUAL),
        new CommandContext(Actor.of(new PersonId("p-ana")),
            new IdempotencyKey("key-0"), "hash-0", "correlation-0"),
        new Authorship(LEGAL, Actor.of(new PersonId("p-ana")),
            Instant.parse("2026-12-10T12:00:00Z")))
        .state());
  }

  /**
   * WHY: o fake dos vínculos é o mesmo bean em todas as classes de teste, e o
   * vínculo deixado aqui guardaria colunas nos movimentos das outras.
   */
  @AfterEach
  void forgetTheBindings() {
    bindings.clear();
  }

  private static Card contract(ColumnId column) {
    return new Card(new CardId("card-7"), PURCHASES, column, 7,
        Position.first(), "Revisar contrato", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, SAVED);
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void taskAnswers(Uni<TaskClient.Task> answer) {
    when(task.task(anyString(), anyString(), anyString())).thenReturn(answer);
  }

  private void openTask() {
    taskAnswers(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Revisar cláusulas", "open", "complete", List.of())));
  }

  private ExtractableResponse<Response> delegate(String key, String body) {
    return given().header(FreshKeys.HEADER, key).contentType(ContentType.JSON)
        .body(body).when().post(DELEGATIONS).then().extract();
  }

  @Test
  void createsTheChildThatExecutesTheStep() {
    grantInLegal("boards:update", "tasks:complete");
    openTask();

    ExtractableResponse<Response> created = delegate("delegar-1", TASK);

    assertEquals(201, created.statusCode());
    assertEquals("Revisar cláusulas", created.path("title"));
    assertEquals("c-doing", created.path("columnId"));
    assertEquals("card-7", created.path("parentId"));
    assertEquals("run-1.token-3", created.path("delegatedTaskId"));
    assertEquals("\"1\"", created.header("ETag"));
  }

  @Test
  void answersTheSameChildWhenTheSameRequestArrivesAgain() {
    grantInLegal("boards:update", "tasks:complete");
    openTask();

    String first = delegate("delegar-2", TASK).path("id");
    ExtractableResponse<Response> again = delegate("delegar-2", TASK);

    assertEquals(201, again.statusCode());
    assertEquals(first, again.path("id"));
  }

  @Test
  void refusesATaskThatAnotherChildExecutes() {
    grantInLegal("boards:update", "tasks:complete");
    openTask();
    delegate("delegar-3", TASK);

    ExtractableResponse<Response> refused = delegate("delegar-4", TASK);

    assertEquals(409, refused.statusCode());
    assertEquals("task_delegated", refused.path("error.code"));
  }

  @Test
  void asksForThePermissionToCompleteTasks() {
    grantInLegal("boards:update");
    openTask();

    assertEquals(403, delegate("delegar-5", TASK).statusCode());
  }

  @Test
  void answersAControlledErrorWhenTheTaskServiceFails() {
    grantInLegal("boards:update", "tasks:complete");
    taskAnswers(Uni.createFrom().failure(new WebApplicationException(502)));

    ExtractableResponse<Response> refused = delegate("delegar-6", TASK);

    assertEquals(503, refused.statusCode());
    assertEquals("task_unavailable", refused.path("error.code"));
  }

  @Test
  void refusesARequestWithoutTheTask() {
    grantInLegal("boards:update", "tasks:complete");

    assertEquals(400, delegate("delegar-7", "{\"taskId\": \" \"}")
        .statusCode());
  }

  @Test
  void answersTheActionsOfTheProcessWhenAPersonMovesIntoAGuardedColumn() {
    grantInLegal("boards:update");
    BoardBindingVersion guarding = BindingSamples.version(PURCHASES,
        BindingSamples.REVIEW, 2,
        new BindingTerms(
            new BindingTrigger.ByColumn(DOING, CardTypeMatch.any()),
            BindingSamples.PROCESS, List.of(), List.of(TODO),
            ManualColumnChanges.ALLOWED));
    bindings.put(LEGAL, guarding);
    cards.put(LEGAL, CardRunning.reserve(contract(DOING),
        new CardRunning.Start(new RunId("run-1"), guarding, RunTrigger.MANUAL),
        new CommandContext(Actor.of(new PersonId("p-ana")),
            new IdempotencyKey("key-0"), "hash-0", "correlation-0"),
        new Authorship(LEGAL, Actor.of(new PersonId("p-ana")),
            Instant.parse("2026-12-10T12:00:00Z")))
        .state());

    ExtractableResponse<Response> refused = given()
        .header(FreshKeys.HEADER, "mover-1").contentType(ContentType.JSON)
        .body("{\"columnId\": \"c-todo\"}").when().post(MOVES).then()
        .extract();

    assertEquals(409, refused.statusCode());
    assertEquals("card_guarded_column", refused.path("error.code"));
    assertEquals(List.of("decide_task", "cancel_run"),
        refused.path("error.allowedActions"));
  }

  private void makeTodoTheDoneColumn() {
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.of(TODO), BoardLabels.none(), 8, 1,
        SAVED));
  }

  private ExtractableResponse<Response> moveToTodo(String child, String key) {
    return given().header(FreshKeys.HEADER, key)
        .contentType(ContentType.JSON).body("{\"columnId\": \"c-todo\"}")
        .when().post("/v1/workspaces/w-legal/cards/" + child + "/moves")
        .then().extract();
  }

  @Test
  void refusesTheChildWhoseStepStillAsksForData() {
    grantInLegal("boards:update", "tasks:complete");
    openTask();
    String child = delegate("delegar-5", TASK).path("id");
    makeTodoTheDoneColumn();
    taskAnswers(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Aprovar", "open", "choose", List.of())));

    ExtractableResponse<Response> refused = moveToTodo(child, "mover-5");

    assertEquals(409, refused.statusCode());
    assertEquals("card_blocked", refused.path("error.code"));
  }

  @Test
  void asksTheTaskServiceToCompleteTheStepOfTheChildThatReachesDone() {
    grantInLegal("boards:update", "tasks:complete");
    openTask();
    String child = delegate("delegar-6", TASK).path("id");
    makeTodoTheDoneColumn();

    ExtractableResponse<Response> moved = moveToTodo(child, "mover-6");

    assertEquals(200, moved.statusCode());
    assertEquals("c-todo", moved.path("columnId"));
    assertTrue(receipts.facts().stream()
        .anyMatch(TaskCompletionRequested.class::isInstance));
  }
}
