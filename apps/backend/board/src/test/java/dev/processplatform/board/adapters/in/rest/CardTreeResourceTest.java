package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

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
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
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

/**
 * Arquivar, restaurar e copiar o cartão com os descendentes, e o arquivo do
 * quadro. A árvore: "Mudança" (card-1) com o filho "Fita" (card-2), os dois
 * em A fazer.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardTreeResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final String CARDS = "/v1/workspaces/w-legal/cards/";
  private static final String MOVE = CARDS + "card-1";
  private static final String TAPE = CARDS + "card-2";
  private static final String ARCHIVE = "/v1/workspaces/w-legal/boards/b-compras/archive";
  private static final String TODO_CARDS = "/v1/workspaces/w-legal/boards/b-compras/cards?columnId=c-todo";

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
  void storeTheTree() {
    boards.clear();
    columns.clear();
    cards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 3, 2,
        SAVED));
    Position first = Position.first();
    Position second = Position.after(first).orElseThrow();
    storeColumn(TODO, "A fazer", first, 2, Optional.of(second));
    storeColumn(DOING, "Fazendo", second, 0, Optional.empty());
    cards.put(LEGAL, card("card-1", 1, first, "Mudança", Optional.empty(),
        ChildCounts.none().entered(TODO)));
    cards.put(LEGAL, card("card-2", 2, second, "Fita",
        Optional.of(new CardId("card-1")), ChildCounts.none()));
  }

  private void storeColumn(ColumnId id, String name, Position position,
      int occupancy, Optional<Position> end) {
    columns.put(LEGAL, new Column(id, PURCHASES, name, position,
        Optional.empty(), false, false, occupancy, end, SAVED));
  }

  private static Card card(String id, long number, Position position,
      String title, Optional<CardId> parent, ChildCounts children) {
    return new Card(new CardId(id), PURCHASES, TODO, number, position, title,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), parent,
        List.of(), children, 0, SAVED);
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

  @Test
  void archivesTheCardWithItsDescendantsIntoTheArchiveOfTheBoard() {
    grantInLegal("boards:update", "boards:read");

    command().when().post(MOVE + "/archive").then().statusCode(200)
        .header("ETag", "\"2\"").body("archived.rootId", is("card-1"))
        .body("archived.at", notNullValue());

    given().when().get(TAPE).then().statusCode(200)
        .body("archived.rootId", is("card-1"));
    given().when().get(TODO_CARDS).then().statusCode(200)
        .body("items", empty());
    given().when().get(ARCHIVE).then().statusCode(200)
        .body("items.id", contains("card-1"))
        .body("nextCursor", nullValue());
    assertEquals(List.of("card.archived.v1", "card.archived.v1"), types());
  }

  @Test
  void restoresTheCardWithItsDescendants() {
    grantInLegal("boards:update", "boards:read");
    command().when().post(MOVE + "/archive").then().statusCode(200);

    command().when().post(MOVE + "/restore").then().statusCode(200)
        .header("ETag", "\"3\"").body("archived", nullValue())
        .body("columnId", is("c-todo"));

    given().when().get(TAPE).then().body("archived", nullValue());
    given().when().get(ARCHIVE).then().body("items", empty());
    assertEquals(List.of("card.archived.v1", "card.archived.v1",
        "card.restored.v1", "card.restored.v1"), types());
  }

  @Test
  void refusesToRestoreADescendantOrToChangeAnArchivedCard() {
    grantInLegal("boards:update", "boards:read");
    command().when().post(MOVE + "/archive").then().statusCode(200);

    command().when().post(TAPE + "/restore").then().statusCode(409)
        .body("error.code", is("conflict"));
    command().when().post(TAPE + "/copies").then().statusCode(409)
        .body("error.code", is("conflict"));
    command().when().post(MOVE + "/archive").then().statusCode(409)
        .body("error.code", is("conflict"));
  }

  @Test
  void copiesTheCardWithItsDescendants() {
    grantInLegal("boards:update", "boards:read");

    command().when().post(MOVE + "/copies").then().statusCode(201)
        .header("ETag", "\"1\"").body("title", is("Mudança (cópia)"))
        .body("number", is(3)).body("code", is("QD-3"))
        .body("parentId", nullValue()).body("children.total", is(1));

    given().when().get(TODO_CARDS).then().body("items.title",
        contains("Mudança", "Mudança (cópia)", "Fita", "Fita"));
    assertEquals(List.of("card.created.v1", "card.copied.v1",
        "card.created.v1", "card.copied.v1"), types());
  }

  @Test
  void answersTheSameCopyToARepeatedKey() {
    grantInLegal("boards:update", "boards:read");

    String first = command().header("Idempotency-Key", "k-copy").when()
        .post(MOVE + "/copies").then().statusCode(201).extract()
        .path("id");
    String again = command().header("Idempotency-Key", "k-copy").when()
        .post(MOVE + "/copies").then().statusCode(201).extract()
        .path("id");

    assertEquals(first, again);
  }

  @Test
  void refusesAStaleIfMatchOrMissingPermissions() {
    grantInLegal("boards:update");

    command().header("If-Match", "\"9\"").when().post(MOVE + "/archive")
        .then().statusCode(412);
    given().when().get(ARCHIVE).then().statusCode(403);
    grantInLegal("boards:read");
    command().when().post(MOVE + "/copies").then().statusCode(403);
  }
}
