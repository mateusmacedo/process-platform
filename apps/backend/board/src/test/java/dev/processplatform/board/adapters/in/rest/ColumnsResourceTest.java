package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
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
import dev.processplatform.board.core.domain.model.WipLimit;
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
class ColumnsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final String BOARD = "/v1/workspaces/w-legal/boards/b-compras";
  private static final String COLUMNS = BOARD + "/columns";
  private static final String DOING = COLUMNS + "/c-doing";
  private static final String TODO = COLUMNS + "/c-todo";
  private static final Revision SAVED = new Revision(1);

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storePurchasesWithTwoColumns() {
    boards.clear();
    columns.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(board(Optional.empty()));
    Position first = Position.first();
    columns.put(LEGAL, column("c-todo", "A fazer", first, Optional.empty(), 0,
        false));
    columns.put(LEGAL,
        column("c-doing", "Fazendo", Position.after(first).orElseThrow(),
            Optional.empty(), 0, false));
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private static Board board(Optional<ColumnId> done) {
    return new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), done, BoardLabels.none(), 1, 0, SAVED);
  }

  private static Column column(String id, String name, Position position,
      Optional<WipLimit> wip, int cards, boolean hidden) {
    return new Column(new ColumnId(id), PURCHASES, name, position, wip,
        hidden, false, cards, Optional.empty(), SAVED);
  }

  private void storeDoing(Optional<WipLimit> wip, int cards) {
    Position second = Position.after(Position.first()).orElseThrow();
    columns.put(LEGAL, column("c-doing", "Fazendo", second, wip, cards,
        false));
  }

  private List<String> types() {
    return receipts.facts().stream().map(DomainFact::type).toList();
  }

  /** O comando sem corpo, como um cliente de JSON o manda. */
  private static RequestSpecification command() {
    return given().contentType(ContentType.JSON);
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void addsTheColumnAtTheEndWithTheRevisionInTheETag() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("name", " Feito ")).when().post(COLUMNS).then()
        .statusCode(201).header("ETag", "\"1\"").body("name", is("Feito"))
        .body("wip", nullValue()).body("cardCount", is(0));

    given().when().get(BOARD).then().statusCode(200).body("columns.name",
        contains("A fazer", "Fazendo", "Feito"));
  }

  @Test
  void refusesABlankColumnName() {
    grantInLegal("boards:update");

    json(Map.of("name", " ")).when().post(COLUMNS).then().statusCode(400)
        .body("error.fields.name", contains("name"));
  }

  @Test
  void answersNotFoundForAColumnOfAnUnknownBoard() {
    grantInLegal("boards:update");

    json(Map.of("name", "Feito")).when()
        .post("/v1/workspaces/w-legal/boards/b-unknown/columns").then()
        .statusCode(404);
  }

  @Test
  void renamesTheColumnByPatch() {
    grantInLegal("boards:update");

    json(Map.of("name", "Em revisão")).header("If-Match", "\"1\"").when()
        .patch(DOING).then().statusCode(200).header("ETag", "\"2\"")
        .body("name", is("Em revisão"));
    assertEquals(List.of("column.renamed.v1"), types());
  }

  @Test
  void movesTheColumnToAnotherPlace() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("index", 0)).when().post(DOING + "/moves").then()
        .statusCode(200).header("ETag", "\"2\"");

    given().when().get(BOARD).then().body("columns.name",
        contains("Fazendo", "A fazer"));
  }

  @Test
  void refusesAMoveWithoutThePlace() {
    grantInLegal("boards:update");

    json(Map.of()).when().post(DOING + "/moves").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void setsAndRemovesTheLimitByCommand() {
    grantInLegal("boards:update");

    json(Map.of("limit", 3, "strict", true)).when().put(DOING + "/wip-limit")
        .then().statusCode(200).body("wip.limit", is(3))
        .body("wip.strict", is(true));
    given().header("If-Match", "2").when().delete(DOING + "/wip-limit").then()
        .statusCode(200).header("ETag", "\"3\"").body("wip", nullValue());
    assertEquals(List.of("column.wip-limit-set.v1",
        "column.wip-limit-removed.v1"), types());
  }

  @Test
  void locksAndUnlocksTheColumnByCommand() {
    grantInLegal("boards:update");

    command().when().post(DOING + "/lock").then().statusCode(200)
        .body("locked", is(true));
    command().when().post(DOING + "/unlock").then().statusCode(200)
        .body("locked", is(false));
    assertEquals(List.of("column.locked.v1", "column.unlocked.v1"), types());
  }

  @Test
  void hidesAndShowsTheColumnByCommand() {
    grantInLegal("boards:update");

    command().when().post(DOING + "/hide").then().statusCode(200)
        .body("hidden", is(true));
    command().when().post(DOING + "/show").then().statusCode(200)
        .body("hidden", is(false));
    assertEquals(List.of("column.hidden.v1", "column.shown.v1"), types());
  }

  @Test
  void refusesALimitBelowTheCardsInTheColumn() {
    grantInLegal("boards:update");
    storeDoing(Optional.empty(), 5);

    json(Map.of("limit", 3, "strict", true)).when().put(DOING + "/wip-limit")
        .then().statusCode(409)
        .body("error.code", is("column_wip_below_occupancy"));
  }

  @Test
  void refusesALimitThatIsNotPositive() {
    grantInLegal("boards:update");

    json(Map.of("limit", 0, "strict", true)).when().put(DOING + "/wip-limit")
        .then().statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesHidingTheLastVisibleColumn() {
    grantInLegal("boards:update");
    columns.put(LEGAL, column("c-todo", "A fazer", Position.first(),
        Optional.empty(), 0, true));

    command().when().post(DOING + "/hide").then().statusCode(409)
        .body("error.code", is("conflict"));
  }

  @Test
  void refusesAPolicyCommandOverAStaleIfMatch() {
    grantInLegal("boards:update");

    command().header("If-Match", "9").when().post(DOING + "/lock").then()
        .statusCode(412).body("error.code", is("precondition_failed"));
  }

  @Test
  void repeatsTheAdditionForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");
    String id = json(Map.of("name", "Feito")).header(FreshKeys.HEADER, "key-1")
        .when().post(COLUMNS).then().statusCode(201).extract().path("id");

    json(Map.of("name", "Feito")).header(FreshKeys.HEADER, "key-1").when()
        .post(COLUMNS).then().statusCode(201).body("id", is(id));
    assertEquals(List.of("column.added.v1"), types());
  }

  @Test
  void repeatsAPolicyCommandAndARemovalForTheSameKey() {
    grantInLegal("boards:update");

    command().header(FreshKeys.HEADER, "key-1").when().post(DOING + "/lock")
        .then().statusCode(200).header("ETag", "\"2\"");
    command().header(FreshKeys.HEADER, "key-1").when().post(DOING + "/lock")
        .then().statusCode(200).header("ETag", "\"2\"");
    given().header("If-Match", "1").header(FreshKeys.HEADER, "key-2").when()
        .delete(TODO).then().statusCode(204);
    given().header("If-Match", "1").header(FreshKeys.HEADER, "key-2").when()
        .delete(TODO).then().statusCode(204);
    assertEquals(List.of("column.locked.v1", "column.removed.v1"), types());
  }

  @Test
  void refusesAColumnCommandWithoutIdempotencyKey() {
    grantInLegal("boards:update");

    command().noFilters().when().post(DOING + "/lock").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAChangeOverAStaleRevision() {
    grantInLegal("boards:update");

    json(Map.of("name", "Outra")).header("If-Match", "9").when()
        .patch(DOING).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesAChangeWithoutIfMatch() {
    grantInLegal("boards:update");

    json(Map.of("name", "Outra")).when().patch(DOING).then().statusCode(400);
  }

  @Test
  void removesAnEmptyColumn() {
    grantInLegal("boards:update", "boards:read");

    given().header("If-Match", "1").when().delete(DOING).then()
        .statusCode(204);

    given().when().get(BOARD).then().body("columns.name",
        contains("A fazer"));
  }

  @Test
  void refusesRemovingAColumnWithCards() {
    grantInLegal("boards:update");
    storeDoing(Optional.empty(), 2);

    given().header("If-Match", "1").when().delete(DOING).then()
        .statusCode(409).body("error.code", is("column_has_cards"));
  }

  @Test
  void refusesRemovingTheDoneColumn() {
    grantInLegal("boards:update");
    boards.put(board(Optional.of(new ColumnId("c-doing"))));

    given().header("If-Match", "1").when().delete(DOING).then()
        .statusCode(409).body("error.code", is("conflict"));
  }

  @Test
  void refusesColumnCommandsWithoutBoardsUpdate() {
    grantInLegal("boards:read", "boards:create", "boards:delete");

    json(Map.of("name", "Feito")).when().post(COLUMNS).then()
        .statusCode(403);
    json(Map.of("name", "Outra")).header("If-Match", "1").when()
        .patch(DOING).then().statusCode(403);
    given().header("If-Match", "1").when().delete(DOING).then()
        .statusCode(403);
  }
}
