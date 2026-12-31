package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryComments;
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
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.PersonId;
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
class CardCommentsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final CardId COFFEE_ID = new CardId("card-7");
  private static final String COMMENTS = "/v1/workspaces/w-legal/cards/card-7/comments";
  private static final Instant NOON = Instant.parse("2026-12-05T12:00:00Z");

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryComments comments;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheCard() {
    boards.clear();
    cards.clear();
    comments.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 1,
        new Revision(1)));
    cards.put(LEGAL, new Card(COFFEE_ID, PURCHASES, new ColumnId("c-todo"), 7,
        Position.first(), "Comprar café", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, new Revision(1)));
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void storeComment(String id, String author, int secondsLater) {
    comments.put(LEGAL, new Comment(new CommentId(id), COFFEE_ID,
        new PersonId(author), "Comentário " + id,
        NOON.plusSeconds(secondsLater), new Revision(1)));
  }

  private List<String> types() {
    return receipts.facts().stream().map(DomainFact::type).toList();
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void addsTheCommentOfThePerson() {
    grantInLegal("boards:update");

    json(Map.of("text", " Pedi orçamento ")).when().post(COMMENTS).then()
        .statusCode(201).body("id", notNullValue())
        .body("cardId", is("card-7")).body("authorId", is("p-ana"))
        .body("text", is("Pedi orçamento")).body("createdAt", notNullValue());
    assertEquals(List.of("comment.added.v1"), types());
  }

  @Test
  void repeatsTheCommentForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");
    String id = json(Map.of("text", "Pedi orçamento"))
        .header(FreshKeys.HEADER, "key-1").when().post(COMMENTS).then()
        .statusCode(201).extract().path("id");

    json(Map.of("text", "Pedi orçamento")).header(FreshKeys.HEADER, "key-1")
        .when().post(COMMENTS).then().statusCode(201).body("id", is(id));
    assertEquals(List.of("comment.added.v1"), types());
  }

  @Test
  void refusesABlankOrTooLongComment() {
    grantInLegal("boards:update");

    json(Map.of("text", " ")).when().post(COMMENTS).then().statusCode(400)
        .body("error.fields.name", contains("text"));
    json(Map.of("text", "x".repeat(Comment.TEXT_MAX_LENGTH + 1))).when()
        .post(COMMENTS).then().statusCode(400);
  }

  @Test
  void answersNotFoundForAnUnknownCard() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("text", "Oi")).when()
        .post("/v1/workspaces/w-legal/cards/card-x/comments").then()
        .statusCode(404);
    given().when().get("/v1/workspaces/w-legal/cards/card-x/comments").then()
        .statusCode(404);
  }

  @Test
  void listsTheCommentsFromTheOldestPageByPage() {
    grantInLegal("boards:read");
    for (int index = 1; index <= 21; index++) {
      storeComment("m-" + index, "p-ana", index);
    }

    String cursor = given().when().get(COMMENTS).then().statusCode(200)
        .body("items.size()", is(20)).body("items[0].id", is("m-1"))
        .extract().path("nextCursor");
    given().queryParam("cursor", cursor).when().get(COMMENTS).then()
        .statusCode(200).body("items.id", contains("m-21"))
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesToListWithoutTheReadPermission() {
    grantInLegal("boards:update");

    given().when().get(COMMENTS).then().statusCode(403);
  }

  @Test
  void letsTheAuthorRemoveTheCommentOnce() {
    grantInLegal("boards:update");
    storeComment("m-1", "p-ana", 0);
    for (int attempt = 0; attempt < 2; attempt++) {
      given().header(FreshKeys.HEADER, "key-1").header("If-Match", "1").when()
          .delete(COMMENTS + "/m-1").then().statusCode(204);
    }

    assertNull(comments.get(LEGAL, new CommentId("m-1")));
    assertEquals(List.of("comment.removed.v1"), types());
  }

  @Test
  void refusesTheRemovalByAnotherPersonOrOfAnUnknownComment() {
    grantInLegal("boards:update");
    storeComment("m-bia", "p-bia", 0);

    given().header("If-Match", "1").when().delete(COMMENTS + "/m-bia")
        .then().statusCode(403)
        .body("error.code", is("forbidden"));
    given().header("If-Match", "1").when().delete(COMMENTS + "/m-x")
        .then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void refusesTheRemovalOfACommentReadInAnotherRevision() {
    grantInLegal("boards:update");
    storeComment("m-1", "p-ana", 0);

    given().header(FreshKeys.HEADER, "key-1").header("If-Match", "7").when()
        .delete(COMMENTS + "/m-1").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesTheRemovalWithoutTheRevisionThatWasRead() {
    grantInLegal("boards:update");
    storeComment("m-1", "p-ana", 0);

    given().header(FreshKeys.HEADER, "key-1").when().delete(COMMENTS + "/m-1")
        .then().statusCode(400);
  }
}
