package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCardActivities;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * O histórico de "Comprar café" (card-7), do quadro "Compras": os fatos que os
 * comandos gravaram, do mais recente ao mais antigo, de 20 em 20.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardActivityResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final CardId COFFEE_ID = new CardId("card-7");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Revision SAVED = new Revision(1);
  private static final String ACTIVITY = "/v1/workspaces/w-legal/cards/card-7"
      + "/activity";
  private static final Instant START = Instant.parse("2026-12-06T12:00:00Z");

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryCardActivities activities;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheCard() {
    boards.clear();
    cards.clear();
    activities.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 7, SAVED));
    cards.put(LEGAL, card(Optional.empty()));
    grantInLegal("boards:read");
  }

  private static Card card(Optional<Archival> archival) {
    return new Card(COFFEE_ID, PURCHASES, TODO, 7, Position.first(),
        "Comprar café", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), List.of(), List.of(), ChildCounts.none(), 0,
        archival, SAVED);
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void recordRetitles(int count) {
    for (int index = 0; index < count; index++) {
      activities.add(LEGAL, COFFEE_ID, new CardActivity("e-" + (100 + index),
          "card.retitled.v1", "p-ana", START.plusSeconds(index), "req-" + index,
          Optional.of("key-" + index), "{\"title\":\"Título " + index + "\"}"));
    }
  }

  @Test
  void answersEachRecordWithTheAuthorTheInstantTheCorrelationAndTheFact() {
    activities.add(LEGAL, COFFEE_ID, new CardActivity("e-1",
        "card.moved.v1", "system", START, "req-1", Optional.of("e-0"),
        "{\"fromColumnId\":\"c-todo\",\"toColumnId\":\"c-done\","
            + "\"position\":\"a0\"}"));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items", hasSize(1)).body("items[0].eventId", is("e-1"))
        .body("items[0].type", is("card.moved.v1"))
        .body("items[0].occurredAt", is("2026-12-06T12:00:00Z"))
        .body("items[0].actor", is("system"))
        .body("items[0].correlationId", is("req-1"))
        .body("items[0].causationId", is("e-0"))
        .body("items[0].body.toColumnId", is("c-done"))
        .body("nextCursor", nullValue());
  }

  @Test
  void answersTheAutomationThatMadeTheFact() {
    activities.add(LEGAL, COFFEE_ID, new CardActivity("e-2",
        "card.moved.v1", "system", START, "req-2", Optional.of("e-1"), "{}",
        Optional.of(new ChainLink(1, "auto-1", "Mover ao fazer", "e-1"))));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items[0].automation.id", is("auto-1"))
        .body("items[0].automation.name", is("Mover ao fazer"));
  }

  @Test
  void leavesTheAutomationOutOfAPersonFact() {
    activities.add(LEGAL, COFFEE_ID, new CardActivity("e-3",
        "card.moved.v1", "p-1", START, "req-3", Optional.empty(), "{}"));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items[0]", not(hasKey("automation")));
  }

  @Test
  void pagesFromTheMostRecentWithTheCursorOfTheNext() {
    recordRetitles(21);

    String cursor = given().when().get(ACTIVITY).then().statusCode(200)
        .body("items", hasSize(20)).body("items[0].eventId", is("e-120"))
        .body("items[19].eventId", is("e-101"))
        .body("nextCursor", is("e-101")).extract().path("nextCursor");

    given().queryParam("cursor", cursor).when().get(ACTIVITY).then()
        .statusCode(200).body("items.eventId", contains("e-100"))
        .body("items[0].body.title", is("Título 0"))
        .body("nextCursor", nullValue());
  }

  @Test
  void ordersTheRecordsOfTheSameInstantByTheEventId() {
    activities.add(LEGAL, COFFEE_ID, new CardActivity("e-a", "card.moved.v1",
        "p-ana", START, "req-1", Optional.of("key-1"), "{}"));
    activities.add(LEGAL, COFFEE_ID, new CardActivity("e-b",
        "card.wip-limit-exceeded.v1", "p-ana", START, "req-1",
        Optional.of("key-1"), "{\"occupancy\":4,\"limit\":3}"));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items.eventId", contains("e-b", "e-a"));
  }

  @Test
  void answersTheHistoryWrittenBeforeTheCauseWithoutIt() {
    activities.add(LEGAL, COFFEE_ID, new CardActivity("e-1",
        "card.created.v1", "p-ana", START, "req-1", Optional.empty(),
        "{\"title\":\"Comprar café\"}"));

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items[0].causationId", nullValue());
  }

  @Test
  void answersTheHistoryOfTheArchivedCard() {
    cards.put(LEGAL, card(Optional.of(new Archival(START, COFFEE_ID))));
    recordRetitles(1);

    given().when().get(ACTIVITY).then().statusCode(200)
        .body("items.eventId", contains("e-100"));
  }

  @Test
  void refusesACursorItDidNotGive() {
    given().queryParam("cursor", "nao-existe").when().get(ACTIVITY).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void answersNotFoundForACardThatIsNotThere() {
    given().when().get("/v1/workspaces/w-legal/cards/card-9/activity").then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void refusesWithoutTheReadPermission() {
    grantInLegal("boards:update");

    given().when().get(ACTIVITY).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }
}
