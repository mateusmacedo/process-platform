package dev.playground.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import dev.playground.board.adapters.out.persistence.InMemoryBoards;
import dev.playground.board.adapters.out.persistence.InMemoryColumns;
import dev.playground.board.adapters.out.rest.AccessClient;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WipLimit;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
  private static final Revision SAVED = new Revision(1);

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storePurchasesWithTwoColumns() {
    boards.clear();
    columns.clear();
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
        BoardRules.none(), done, 1, 0, SAVED);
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
  void configuresNamePlaceLimitAndLock() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("name", "Em revisão", "index", 0, "wip",
        Map.of("limit", 3, "strict", true), "locked", true))
        .header("If-Match", "\"1\"").when().patch(DOING).then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("name", is("Em revisão")).body("wip.limit", is(3))
        .body("wip.strict", is(true)).body("locked", is(true));

    given().when().get(BOARD).then().body("columns.name",
        contains("Em revisão", "A fazer"));
  }

  @Test
  void keepsTheLimitWhenWipIsAbsentAndRemovesItWhenNull() {
    grantInLegal("boards:update");
    storeDoing(Optional.of(new WipLimit(4, false)), 0);

    json(Map.of("name", "Fazendo agora")).header("If-Match", "1").when()
        .patch(DOING).then().statusCode(200).body("wip.limit", is(4));

    Map<String, Object> withoutLimit = new HashMap<>();
    withoutLimit.put("wip", null);
    json(withoutLimit).header("If-Match", "2").when().patch(DOING).then()
        .statusCode(200).body("wip", nullValue());
  }

  @Test
  void refusesALimitBelowTheCardsInTheColumn() {
    grantInLegal("boards:update");
    storeDoing(Optional.empty(), 5);

    json(Map.of("wip", Map.of("limit", 3, "strict", true)))
        .header("If-Match", "1").when().patch(DOING).then().statusCode(409)
        .body("error.code", is("column_wip_below_occupancy"));
  }

  @Test
  void refusesALimitThatIsNotPositive() {
    grantInLegal("boards:update");

    json(Map.of("wip", Map.of("limit", 0, "strict", true)))
        .header("If-Match", "1").when().patch(DOING).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesHidingTheLastVisibleColumn() {
    grantInLegal("boards:update");
    columns.put(LEGAL, column("c-todo", "A fazer", Position.first(),
        Optional.empty(), 0, true));

    json(Map.of("hidden", true)).header("If-Match", "1").when().patch(DOING)
        .then().statusCode(409).body("error.code", is("conflict"));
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
