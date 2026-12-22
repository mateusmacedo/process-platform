package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Archival;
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
 * As relações entre "Notebook" (card-1, QD-1) e "Mouse" (card-3), do quadro
 * "Compras", e "Admissão" (card-2, PES-3), do quadro "Pessoas".
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardRelationsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final BoardId PEOPLE = new BoardId("b-pessoas");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Revision SAVED = new Revision(1);
  private static final String CARDS = "/v1/workspaces/w-legal/cards/";
  private static final String NOTEBOOK = CARDS + "card-1";
  private static final String HIRING = CARDS + "card-2";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheCardsOfTwoBoards() {
    boards.clear();
    cards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(board(PURCHASES, "Compras", CodePrefix.standard()));
    boards.put(board(PEOPLE, "Pessoas", new CodePrefix("PES")));
    cards.put(LEGAL, card("card-1", PURCHASES, 1, "Notebook",
        Optional.empty()));
    cards.put(LEGAL, card("card-2", PEOPLE, 3, "Admissão", Optional.empty()));
    cards.put(LEGAL, card("card-3", PURCHASES, 2, "Mouse", Optional.empty()));
  }

  private static Board board(BoardId id, String name, CodePrefix prefix) {
    return new Board(id, LEGAL, name, prefix, BoardRules.none(),
        Optional.empty(), BoardLabels.none(), 4, 3, SAVED);
  }

  private static Card card(String id, BoardId board, long number,
      String title, Optional<Archival> archival) {
    return new Card(new CardId(id), board, TODO, number, Position.first(),
        title, "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        List.of(), List.of(), ChildCounts.none(), 0, archival, SAVED);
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
  void relatesAndUnrelatesBothEnds() {
    grantInLegal("boards:update", "boards:read");

    command().when().put(NOTEBOOK + "/relations/card-2").then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("relatedCardIds", contains("card-2"));
    given().when().get(HIRING).then().statusCode(200)
        .body("relatedCardIds", contains("card-1"));
    command().when().delete(HIRING + "/relations/card-1").then()
        .statusCode(200).body("relatedCardIds", empty());
    given().when().get(NOTEBOOK).then().body("relatedCardIds", empty());

    assertEquals(List.of("card.relation-added.v1", "card.relation-added.v1",
        "card.relation-removed.v1", "card.relation-removed.v1"), types());
  }

  @Test
  void listsTheOtherEndWithItsCodeTitleAndBoard() {
    grantInLegal("boards:update", "boards:read");
    command().when().put(NOTEBOOK + "/relations/card-2").then()
        .statusCode(200);

    given().when().get(NOTEBOOK + "/relations").then().statusCode(200)
        .body("items.size()", is(1)).body("items[0].cardId", is("card-2"))
        .body("items[0].code", is("PES-3"))
        .body("items[0].title", is("Admissão"))
        .body("items[0].boardId", is("b-pessoas"))
        .body("items[0].boardName", is("Pessoas"))
        .body("items[0].archived", is(false));
    given().when().get(HIRING + "/relations").then().statusCode(200)
        .body("items[0].code", is("QD-1"));
  }

  @Test
  void refusesTheCardItselfACardOfTheSameBoardAndAMissingCard() {
    grantInLegal("boards:update");

    command().when().put(NOTEBOOK + "/relations/card-1").then()
        .statusCode(400).body("error.code", is("invalid_input"));
    command().when().put(NOTEBOOK + "/relations/card-3").then()
        .statusCode(400);
    command().when().put(NOTEBOOK + "/relations/card-x").then()
        .statusCode(400);
    command().when().put(CARDS + "card-x/relations/card-2").then()
        .statusCode(404);
    assertEquals(List.of(), types());
  }

  @Test
  void refusesAnArchivedOtherEnd() {
    grantInLegal("boards:update");
    cards.put(LEGAL, card("card-2", PEOPLE, 3, "Admissão", Optional.of(
        new Archival(Instant.parse("2026-12-06T12:00:00Z"),
            new CardId("card-2")))));

    command().when().put(NOTEBOOK + "/relations/card-2").then()
        .statusCode(409).body("error.code", is("conflict"));
  }

  @Test
  void refusesWithoutPermission() {
    grantInLegal("boards:read");

    command().when().put(NOTEBOOK + "/relations/card-2").then()
        .statusCode(403);
    grantInLegal("boards:update");
    given().when().get(NOTEBOOK + "/relations").then().statusCode(403);
  }

  @Test
  void refusesAStaleIfMatch() {
    grantInLegal("boards:update");

    command().header("If-Match", "\"7\"").when()
        .put(NOTEBOOK + "/relations/card-2").then().statusCode(412);
  }

  @Test
  void answersTheSameRequestAgainWithoutWriting() {
    grantInLegal("boards:update");

    command().header(FreshKeys.HEADER, "key-relation").when()
        .put(NOTEBOOK + "/relations/card-2").then().statusCode(200)
        .header("ETag", "\"2\"");
    command().header(FreshKeys.HEADER, "key-relation").when()
        .put(NOTEBOOK + "/relations/card-2").then().statusCode(200)
        .header("ETag", "\"2\"").body("relatedCardIds", contains("card-2"));

    assertEquals(2, types().size());
  }
}
