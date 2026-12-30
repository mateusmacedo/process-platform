package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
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
class BoardsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final WorkspaceId SALES = new WorkspaceId("w-sales");
  private static final String BOARDS = "/v1/workspaces/w-legal/boards";
  private static final String PURCHASES = BOARDS + "/b-compras";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  InMemoryReceipts receipts;

  @BeforeEach
  void forgetBoards() {
    boards.clear();
    columns.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
  }

  private void storeDoneColumn() {
    columns.put(LEGAL, new Column(new ColumnId("c-done"),
        new BoardId("b-compras"), "Feito", Position.first(), Optional.empty(),
        false, false, 0, Optional.empty(), new Revision(1)));
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private static Board stored(WorkspaceId workspace, String id, String name,
      long cardCount) {
    return new Board(new BoardId(id), workspace, name, CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), cardCount + 1,
        cardCount,
        new Revision(1));
  }

  private void storePurchases(long cardCount) {
    boards.put(stored(LEGAL, "b-compras", "Compras", cardCount));
  }

  private List<String> types() {
    return receipts.facts().stream().map(DomainFact::type).toList();
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void createsABoardWithTheRevisionInTheETag() {
    grantInLegal("boards:create");

    json(Map.of("name", " Compras ", "codePrefix", "CP")).when().post(BOARDS)
        .then().statusCode(201).header("ETag", "\"1\"")
        .body("id", not(emptyString())).body("name", is("Compras"))
        .body("codePrefix", is("CP")).body("rules", is(List.of()))
        .body("doneColumnId", nullValue()).body("cardCount", is(0))
        .body("revision", is(1));
  }

  @Test
  void usesTheStandardPrefixWhenNoneIsSent() {
    grantInLegal("boards:create");

    json(Map.of("name", "Compras")).when().post(BOARDS).then().statusCode(201)
        .body("codePrefix", is("QD"));
  }

  @Test
  void refusesABlankNameNamingTheField() {
    grantInLegal("boards:create");

    json(Map.of("name", " ")).when().post(BOARDS).then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.fields.name", contains("name"));
  }

  @Test
  void refusesAnInvalidCodePrefix() {
    grantInLegal("boards:create");

    json(Map.of("name", "Compras", "codePrefix", "1x")).when().post(BOARDS)
        .then().statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesTheCreationWithoutBoardsCreate() {
    grantInLegal("boards:read", "boards:update", "boards:delete");

    json(Map.of("name", "Compras")).when().post(BOARDS).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void refusesANameAlreadyTakenInTheWorkspace() {
    grantInLegal("boards:create");
    storePurchases(0);

    json(Map.of("name", "COMPRAS")).when().post(BOARDS).then()
        .statusCode(409).body("error.code", is("conflict"));
  }

  @Test
  void listsTheBoardsOfTheWorkspaceByName() {
    grantInLegal("boards:read");
    boards.put(stored(LEGAL, "b-vendas", "Vendas", 0));
    storePurchases(0);
    boards.put(stored(SALES, "b-outro", "Outro", 0));

    given().when().get(BOARDS).then().statusCode(200)
        .body("items.name", contains("Compras", "Vendas"))
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesACursorTheListDidNotIssue() {
    grantInLegal("boards:read");

    given().queryParam("cursor", "b-unknown").when().get(BOARDS).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesTheListWithoutBoardsRead() {
    grantInLegal("boards:create", "boards:update", "boards:delete");

    given().when().get(BOARDS).then().statusCode(403);
  }

  @Test
  void refusesTheListOfAWorkspaceThePersonDoesNotJoin() {
    grantInLegal("boards:read");

    given().when().get("/v1/workspaces/w-sales/boards").then()
        .statusCode(403);
  }

  @Test
  void showsTheBoardWithItsColumnsAndTheRevisionInTheETag() {
    grantInLegal("boards:read");
    storePurchases(2);
    storeDoneColumn();

    given().when().get(PURCHASES).then().statusCode(200)
        .header("ETag", "\"1\"").body("name", is("Compras"))
        .body("cardCount", is(2)).body("columns.name", contains("Feito"))
        .body("columns[0].revision", is(1));
  }

  @Test
  void choosesAndClearsTheDoneColumnByCommand() {
    grantInLegal("boards:update");
    storePurchases(0);
    storeDoneColumn();

    json(Map.of("columnId", "c-done")).when().put(PURCHASES + "/done-column")
        .then().statusCode(200).header("ETag", "\"2\"")
        .body("doneColumnId", is("c-done"));
    json(Map.of("name", "Compras 2026")).header("If-Match", "2").when()
        .patch(PURCHASES).then().statusCode(200)
        .body("doneColumnId", is("c-done"));
    given().header("If-Match", "3").when().delete(PURCHASES + "/done-column")
        .then().statusCode(200).body("doneColumnId", nullValue());
  }

  @Test
  void refusesADoneColumnThatIsNotOfTheBoard() {
    grantInLegal("boards:update");
    storePurchases(0);

    json(Map.of("columnId", "c-elsewhere")).when()
        .put(PURCHASES + "/done-column").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesADoneColumnWithoutTheColumn() {
    grantInLegal("boards:update");
    storePurchases(0);

    json(Map.of()).when().put(PURCHASES + "/done-column").then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void answersNotFoundForTheBoardOfAnotherWorkspace() {
    grantInLegal("boards:read");
    boards.put(stored(SALES, "b-compras", "Compras", 0));

    given().when().get(PURCHASES).then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void refusesTheViewWithoutBoardsRead() {
    grantInLegal("boards:create");
    storePurchases(0);

    given().when().get(PURCHASES).then().statusCode(403);
  }

  @Test
  void editsTheTextOfTheBoardOverTheRevisionRead() {
    grantInLegal("boards:update");
    storePurchases(0);

    json(Map.of("name", "Compras e contratos", "codePrefix", "CC"))
        .header("If-Match", "\"1\"").when().patch(PURCHASES).then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("name", is("Compras e contratos")).body("codePrefix", is("CC"));
    assertEquals(List.of("board.renamed.v1", "board.code-prefix-changed.v1"),
        types());
  }

  @Test
  void ignoresThePoliciesInTheBodyOfThePatch() {
    grantInLegal("boards:update");
    storePurchases(0);

    json(Map.of("rules", List.of("doneWaitsBlockers"))).header("If-Match", "1")
        .when().patch(PURCHASES).then().statusCode(200)
        .header("ETag", "\"1\"").body("rules", is(List.of()));
  }

  @Test
  void enablesAndDisablesARuleByCommand() {
    grantInLegal("boards:update");
    storePurchases(0);

    given().when().put(PURCHASES + "/rules/doneWaitsBlockers").then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("rules", contains("doneWaitsBlockers"));
    given().when().delete(PURCHASES + "/rules/doneWaitsBlockers").then()
        .statusCode(200).header("ETag", "\"3\"")
        .body("rules", is(List.of()));
    assertEquals(List.of("board.rule-enabled.v1", "board.rule-disabled.v1"),
        types());
  }

  @Test
  void refusesAPolicyCommandOverAStaleIfMatch() {
    grantInLegal("boards:update");
    storePurchases(0);

    given().header("If-Match", "7").when()
        .put(PURCHASES + "/rules/doneWaitsBlockers").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void answersAPolicyCommandWithoutEffectWithoutWriting() {
    grantInLegal("boards:update");
    storePurchases(0);

    given().when().delete(PURCHASES + "/rules/doneWaitsBlockers").then()
        .statusCode(200).header("ETag", "\"1\"");
    assertEquals(List.of(), types());
  }

  @Test
  void repeatsTheCreationForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:create");
    String id = json(Map.of("name", "Compras"))
        .header(FreshKeys.HEADER, "key-1").when().post(BOARDS).then()
        .statusCode(201).extract().path("id");

    json(Map.of("name", "Compras")).header(FreshKeys.HEADER, "key-1").when()
        .post(BOARDS).then().statusCode(201).header("ETag", "\"1\"")
        .body("id", is(id));
    assertEquals(List.of("board.created.v1"), types());
  }

  @Test
  void repeatsTheDeletionForTheSameKey() {
    grantInLegal("boards:delete");
    storePurchases(0);

    given().header("If-Match", "1").header(FreshKeys.HEADER, "key-1").when()
        .delete(PURCHASES).then().statusCode(204);
    given().header("If-Match", "1").header(FreshKeys.HEADER, "key-1").when()
        .delete(PURCHASES).then().statusCode(204);
    assertEquals(List.of("board.deleted.v1"), types());
  }

  @Test
  void refusesTheSameKeyForAnotherRequest() {
    grantInLegal("boards:create");
    json(Map.of("name", "Compras")).header(FreshKeys.HEADER, "key-1").when()
        .post(BOARDS).then().statusCode(201);

    json(Map.of("name", "Vendas")).header(FreshKeys.HEADER, "key-1").when()
        .post(BOARDS).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void refusesAWriteWithoutIdempotencyKey() {
    grantInLegal("boards:create");

    json(Map.of("name", "Compras")).noFilters().when().post(BOARDS).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAnIdempotencyKeyOutOfFormat() {
    grantInLegal("boards:create");

    json(Map.of("name", "Compras")).header(FreshKeys.HEADER, "com espaço")
        .when().post(BOARDS).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAChangeWithoutIfMatch() {
    grantInLegal("boards:update");
    storePurchases(0);

    json(Map.of("name", "Vendas")).when().patch(PURCHASES).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAChangeOverAStaleRevision() {
    grantInLegal("boards:update");
    storePurchases(0);

    json(Map.of("name", "Vendas")).header("If-Match", "\"7\"").when()
        .patch(PURCHASES).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesAnUnknownRule() {
    grantInLegal("boards:update");
    storePurchases(0);

    given().when().put(PURCHASES + "/rules/doneWaitsCoffee").then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesRenamingToTheNameOfAnotherBoard() {
    grantInLegal("boards:update");
    storePurchases(0);
    boards.put(stored(LEGAL, "b-vendas", "Vendas", 0));

    json(Map.of("name", "vendas")).header("If-Match", "1").when()
        .patch(PURCHASES).then().statusCode(409)
        .body("error.code", is("conflict"));
  }

  @Test
  void refusesTheChangeWithoutBoardsUpdate() {
    grantInLegal("boards:read", "boards:create", "boards:delete");
    storePurchases(0);

    json(Map.of("name", "Vendas")).header("If-Match", "1").when()
        .patch(PURCHASES).then().statusCode(403);
  }

  @Test
  void answersNotFoundForTheChangeOfAnUnknownBoard() {
    grantInLegal("boards:update");

    json(Map.of("name", "Vendas")).header("If-Match", "1").when()
        .patch(PURCHASES).then().statusCode(404);
  }

  @Test
  void deletesABoardWithoutCards() {
    grantInLegal("boards:delete");
    storePurchases(0);

    given().header("If-Match", "\"1\"").when().delete(PURCHASES).then()
        .statusCode(204);

    assertEquals(null, boards.find(LEGAL, new BoardId("b-compras")).await()
        .indefinitely());
  }

  @Test
  void refusesDeletingABoardThatStillHasCards() {
    grantInLegal("boards:delete");
    storePurchases(4);

    given().header("If-Match", "1").when().delete(PURCHASES).then()
        .statusCode(409).body("error.code", is("board_has_cards"));
  }

  @Test
  void refusesADeletionOverAStaleRevision() {
    grantInLegal("boards:delete");
    storePurchases(0);

    given().header("If-Match", "2").when().delete(PURCHASES).then()
        .statusCode(412);
  }

  @Test
  void refusesADeletionWithoutIfMatch() {
    grantInLegal("boards:delete");
    storePurchases(0);

    given().when().delete(PURCHASES).then().statusCode(400);
  }

  @Test
  void refusesTheDeletionWithoutBoardsDelete() {
    grantInLegal("boards:read", "boards:create", "boards:update");
    storePurchases(0);

    given().header("If-Match", "1").when().delete(PURCHASES).then()
        .statusCode(403);
  }

  @Test
  void answersUnavailableWhenTheAccessDoesNotAnswer() {
    when(access.me(anyString())).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("access fora")));

    json(Map.of("name", "Compras")).when().post(BOARDS).then().statusCode(503)
        .body("error.code", is("access_unavailable"));
  }
}
