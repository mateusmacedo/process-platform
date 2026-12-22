package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChecklistItem;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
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

/** O pai, os bloqueadores, a conversão do checklist e as barreiras. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardHierarchyResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Revision SAVED = new Revision(1);
  private static final String CARDS = "/v1/workspaces/w-legal/cards/";
  private static final String MOVE = CARDS + "card-1";
  private static final String TAPE = CARDS + "card-2";
  private static final String BOARD_CARDS = "/v1/workspaces/w-legal/boards/b-compras/cards";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheBoardWithTheRules() {
    boards.clear();
    columns.clear();
    cards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        new BoardRules(Set.of(BoardRule.PARENT_WAITS_CHILDREN,
            BoardRule.DONE_WAITS_BLOCKERS)),
        Optional.of(DONE), BoardLabels.none(), 3, 2, SAVED));
    Position first = Position.first();
    Position second = Position.after(first).orElseThrow();
    storeColumn(TODO, "A fazer", first, 2, Optional.of(second));
    storeColumn(DOING, "Fazendo", second, 0, Optional.empty());
    storeColumn(DONE, "Feito", Position.after(second).orElseThrow(), 0,
        Optional.empty());
    cards.put(LEGAL, card("card-1", 1, first, "Mudança",
        new Checklist(List.of(new ChecklistItem(new ChecklistItemId("i-1"),
            "Caixas", false)))));
    cards.put(LEGAL, card("card-2", 2, second, "Fita", Checklist.none()));
  }

  private void storeColumn(ColumnId id, String name, Position position,
      int occupancy, Optional<Position> end) {
    columns.put(LEGAL, new Column(id, PURCHASES, name, position,
        Optional.empty(), false, false, occupancy, end, SAVED));
  }

  private static Card card(String id, long number, Position position,
      String title, Checklist checklist) {
    return new Card(new CardId(id), PURCHASES, TODO, number, position, title,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), checklist, Optional.empty(), Optional.empty(), 0,
        SAVED);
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

  private static RequestSpecification command() {
    return given().contentType(ContentType.JSON);
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void createsAChildCardAndCountsItInTheParent() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("columnId", "c-doing", "title", "Caixas", "parentId",
        "card-1")).when().post(BOARD_CARDS).then().statusCode(201)
        .body("parentId", is("card-1")).body("children.total", is(0));

    given().when().get(MOVE).then().statusCode(200)
        .body("children.total", is(1)).body("children.done", is(0))
        .body("parentId", nullValue()).body("blockedBy", empty());
    assertEquals(List.of("card.created.v1", "card.parent-changed.v1"),
        types());
  }

  @Test
  void nestsAndUnnestsTheCard() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("parentId", "card-1")).when().put(TAPE + "/parent").then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("parentId", is("card-1"));
    given().when().get(MOVE).then().body("children.total", is(1));
    command().when().delete(TAPE + "/parent").then().statusCode(200)
        .body("parentId", nullValue());

    given().when().get(MOVE).then().body("children.total", is(0));
    assertEquals(List.of("card.parent-changed.v1", "card.parent-changed.v1"),
        types());
  }

  @Test
  void refusesAParentThatClosesACycleIsMissingOrIsNotSent() {
    grantInLegal("boards:update");
    json(Map.of("parentId", "card-1")).when().put(TAPE + "/parent").then()
        .statusCode(200);

    json(Map.of("parentId", "card-2")).when().put(MOVE + "/parent").then()
        .statusCode(409).body("error.code", is("conflict"));
    json(Map.of("parentId", "card-x")).when().put(MOVE + "/parent").then()
        .statusCode(400).body("error.code", is("invalid_input"));
    json(Map.of()).when().put(MOVE + "/parent").then().statusCode(400)
        .body("error.fields.name", contains("parentId"));
  }

  @Test
  void addsAndRemovesTheBlockersAndRefusesACycle() {
    grantInLegal("boards:update");

    command().when().put(MOVE + "/blockers/card-2").then().statusCode(200)
        .body("blockedBy", contains("card-2"));
    command().when().put(TAPE + "/blockers/card-1").then().statusCode(409)
        .body("error.code", is("conflict"));
    command().when().delete(MOVE + "/blockers/card-2").then().statusCode(200)
        .body("blockedBy", empty());

    assertEquals(List.of("card.blocker-added.v1", "card.blocker-removed.v1"),
        types());
  }

  @Test
  void convertsAChecklistItemIntoAChildCardOnce() {
    grantInLegal("boards:update", "boards:read");

    for (int attempt = 0; attempt < 2; attempt++) {
      command().header(FreshKeys.HEADER, "key-1").when()
          .post(MOVE + "/checklist/i-1/convert").then().statusCode(201)
          .body("title", is("Caixas")).body("parentId", is("card-1"))
          .body("columnId", is("c-todo")).body("code", is("QD-3"));
    }

    given().when().get(MOVE).then().body("checklist", empty())
        .body("children.total", is(1));
    assertEquals(List.of("card.created.v1", "card.parent-changed.v1",
        "card.checklist-item-converted.v1"), types());
  }

  @Test
  void holdsTheParentUntilEveryChildIsDone() {
    grantInLegal("boards:update");
    json(Map.of("parentId", "card-1")).when().put(TAPE + "/parent").then()
        .statusCode(200);

    json(Map.of("columnId", "c-done")).when().post(MOVE + "/moves").then()
        .statusCode(409).body("error.code", is("card_blocked"));
    json(Map.of("columnId", "c-done")).when().post(TAPE + "/moves").then()
        .statusCode(200);

    json(Map.of("columnId", "c-done")).when().post(MOVE + "/moves").then()
        .statusCode(200).body("columnId", is("c-done"))
        .body("children.done", is(1));
  }

  @Test
  void holdsTheCardWhileABlockerIsOutsideTheDoneColumn() {
    grantInLegal("boards:update");
    command().when().put(MOVE + "/blockers/card-2").then().statusCode(200);

    json(Map.of("columnId", "c-done")).when().post(MOVE + "/moves").then()
        .statusCode(409).body("error.code", is("card_blocked"));
  }

  @Test
  void refusesTheCommandsWithoutTheUpdatePermission() {
    grantInLegal("boards:read");

    json(Map.of("parentId", "card-1")).when().put(TAPE + "/parent").then()
        .statusCode(403);
    command().when().delete(TAPE + "/parent").then().statusCode(403);
    command().when().put(MOVE + "/blockers/card-2").then().statusCode(403);
    command().when().delete(MOVE + "/blockers/card-2").then().statusCode(403);
    command().when().post(MOVE + "/checklist/i-1/convert").then()
        .statusCode(403);
  }
}
