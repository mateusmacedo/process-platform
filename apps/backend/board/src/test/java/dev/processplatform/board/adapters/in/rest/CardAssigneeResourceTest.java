package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardAssigned;
import dev.processplatform.board.core.domain.model.CardFact.CardUnassigned;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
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
import jakarta.ws.rs.WebApplicationException;

/**
 * O responsável de "Comprar café" (card-7), do quadro "Compras": Bruno
 * participa do workspace, e quem não participa é recusado.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardAssigneeResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Revision SAVED = new Revision(1);
  private static final String COFFEE = "/v1/workspaces/w-legal/cards/card-7";
  private static final String ASSIGNEE = COFFEE + "/assignee";
  private static final Map<String, String> BRUNO = Map.of("personId",
      "p-bruno");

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
  void storeTheCard() {
    boards.clear();
    cards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 7, SAVED));
    cards.put(LEGAL, card(Optional.empty(), Optional.empty()));
  }

  private static Card card(Optional<PersonId> assignee,
      Optional<Archival> archival) {
    return new Card(new CardId("card-7"), PURCHASES, TODO, 7, Position.first(),
        "Comprar café", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), assignee,
        Optional.empty(), List.of(), List.of(), ChildCounts.none(), 0,
        archival, SAVED);
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void brunoParticipates() {
    when(access.member(anyString(), anyString(), anyString())).thenReturn(
        Uni.createFrom().item(new AccessClient.Member("p-bruno", "Bruno")));
  }

  private void accessAnswers(int status) {
    when(access.member(anyString(), anyString(), anyString())).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(status)));
  }

  private List<DomainFact> facts() {
    return receipts.facts();
  }

  private static RequestSpecification command() {
    return given().contentType(ContentType.JSON);
  }

  @Test
  void assignsAndUnassignsAMemberOfTheWorkspace() {
    grantInLegal("boards:update", "boards:read");
    brunoParticipates();

    command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(200)
        .header("ETag", "\"2\"").body("assigneeId", is("p-bruno"))
        .body("revision", is(2));
    given().when().get(COFFEE).then().statusCode(200)
        .body("assigneeId", is("p-bruno"));
    command().when().delete(ASSIGNEE).then().statusCode(200)
        .header("ETag", "\"3\"").body("assigneeId", nullValue());

    assertEquals(List.of(new CardAssigned(facts().get(0).occurrence(),
        "p-bruno", "Bruno"),
        new CardUnassigned(facts().get(1).occurrence(), "p-bruno")), facts());
    verify(access).member(anyString(), eq("w-legal"), eq("p-bruno"));
  }

  @Test
  void refusesWhoDoesNotParticipateInTheWorkspace() {
    grantInLegal("boards:update");
    accessAnswers(404);

    command().body(Map.of("personId", "p-carla")).when().put(ASSIGNEE).then()
        .statusCode(400).body("error.code", is("invalid_input"))
        .body("error.message",
            is("A pessoa escolhida não participa deste espaço de trabalho"));

    assertEquals(List.of(), facts());
  }

  @Test
  void keepsWhoLeftTheWorkspaceUntilSomeoneUnassignsThem() {
    grantInLegal("boards:update", "boards:read");
    cards.put(LEGAL,
        card(Optional.of(new PersonId("p-bruno")), Optional.empty()));
    accessAnswers(404);

    command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(400);
    given().when().get(COFFEE).then().body("assigneeId", is("p-bruno"))
        .body("revision", is(1));
    command().when().delete(ASSIGNEE).then().statusCode(200)
        .body("assigneeId", nullValue());

    assertEquals(List.of("card.unassigned.v1"),
        facts().stream().map(DomainFact::type).toList());
  }

  @Test
  void refusesWithoutPermissionBeforeAskingTheAccess() {
    grantInLegal("boards:read");
    brunoParticipates();

    command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(403);
    command().when().delete(ASSIGNEE).then().statusCode(403);

    verify(access, never()).member(anyString(), anyString(), anyString());
  }

  @Test
  void answersUnavailableWhenTheAccessFails() {
    grantInLegal("boards:update");
    accessAnswers(503);

    command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(503)
        .body("error.code", is("access_unavailable"));

    assertEquals(List.of(), facts());
  }

  @Test
  void refusesABlankPerson() {
    grantInLegal("boards:update");

    command().body(Map.of("personId", " ")).when().put(ASSIGNEE).then()
        .statusCode(400).body("error.code", is("invalid_input"))
        .body("error.fields.name", contains("personId"));
    command().when().put(ASSIGNEE).then().statusCode(400);
  }

  @Test
  void refusesAMissingCardAnArchivedCardAndAStaleIfMatch() {
    grantInLegal("boards:update");
    brunoParticipates();

    command().body(BRUNO).when().put("/v1/workspaces/w-legal/cards/x/assignee")
        .then().statusCode(404);
    command().body(BRUNO).header("If-Match", "\"7\"").when().put(ASSIGNEE)
        .then().statusCode(412);
    cards.put(LEGAL, card(Optional.empty(), Optional.of(new Archival(
        Instant.parse("2026-12-06T12:00:00Z"), new CardId("card-7")))));
    command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(409)
        .body("error.code", is("conflict"));
  }

  @Test
  void answersTheSameRequestAgainWithoutAskingOrWriting() {
    grantInLegal("boards:update");
    brunoParticipates();

    command().header(FreshKeys.HEADER, "key-assignee").body(BRUNO).when()
        .put(ASSIGNEE).then().statusCode(200).header("ETag", "\"2\"");
    command().header(FreshKeys.HEADER, "key-assignee").body(BRUNO).when()
        .put(ASSIGNEE).then().statusCode(200).header("ETag", "\"2\"")
        .body("assigneeId", is("p-bruno"));

    assertEquals(1, facts().size());
    verify(access, times(1)).member(anyString(), anyString(), anyString());
  }
}
