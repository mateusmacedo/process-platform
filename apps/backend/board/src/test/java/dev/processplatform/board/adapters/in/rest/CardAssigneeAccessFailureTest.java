package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.tracing.fixtures.MeasureLines;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
 * Atribuir o cartão quando o {@code access} não diz se a pessoa participa do
 * workspace (entrada 59).
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardAssigneeAccessFailureTest {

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
  void answersUnavailableWhenTheMembershipCannotBeAsked() {
    grantInLegal("boards:update");
    accessAnswers(503);

    try (MeasureLines measures = MeasureLines.capture()) {
      command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(503)
          .body("error.code", is("access_unavailable"));

      assertEquals(1, measures.of("AccessUnavailable").size());
    }
    verify(access, times(2)).member(anyString(), eq("w-legal"),
        eq("p-bruno"));
    assertEquals(List.of(), facts());
  }

  @Test
  void answersUnauthenticatedWhenTheAccessRefusesTheSession() {
    grantInLegal("boards:update");
    accessAnswers(401);

    command().body(BRUNO).when().put(ASSIGNEE).then().statusCode(401)
        .body("error.code", is("unauthenticated"));

    verify(access, times(1)).member(anyString(), eq("w-legal"),
        eq("p-bruno"));
    assertEquals(List.of(), facts());
  }
}
