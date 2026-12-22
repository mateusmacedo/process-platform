package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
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
import dev.processplatform.board.adapters.out.persistence.InMemoryCapacityWaits;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardCapacityRetriesResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final CardId CONTRACT = new CardId("card-7");
  private static final String RETRIES = "/v1/workspaces/w-legal/cards/card-7"
      + "/capacity-retries";
  private static final Instant ARRIVED = Instant
      .parse("2026-12-10T09:00:00Z");

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryCapacityWaits waits;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheContract() {
    boards.clear();
    columns.clear();
    cards.clear();
    waits.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 1, SAVED));
    Position first = Position.first();
    columns.put(LEGAL, new Column(TODO, PURCHASES, "A fazer", first,
        Optional.empty(), false, false, 1, Optional.of(first), SAVED));
    columns.put(LEGAL, new Column(DOING, PURCHASES, "Fazendo",
        Position.after(first).orElseThrow(), Optional.empty(), false, false, 0,
        Optional.empty(), SAVED));
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void storeContract(CapacityWait.State state) {
    CapacityWait wait = new CapacityWait(DOING, "Em análise",
        new RunId("run-7"), CONTRACT, new IdempotencyKey("evt-7"),
        "correlation-7", ARRIVED, ARRIVED.plusSeconds(3600), state);
    cards.put(LEGAL, new Card(CONTRACT, PURCHASES, TODO, 7, Position.first(),
        "Revisar contrato", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), List.of(), List.of(), ChildCounts.none(), 0,
        Optional.empty(), SAVED, Optional.empty(), Optional.empty(),
        Optional.of(wait)));
  }

  @Test
  void putsTheExpiredWaitBackInTheQueueAndAnswersTheCard() {
    grantInLegal("boards:update");
    storeContract(CapacityWait.State.EXPIRED);

    given().contentType(ContentType.JSON).when().post(RETRIES).then()
        .statusCode(200).header("ETag", is("\"2\""))
        .body("id", is("card-7")).body("capacityWait.columnId", is("c-doing"))
        .body("capacityWait.milestone", is("Em análise"))
        .body("capacityWait.runId", is("run-7"))
        .body("capacityWait.state", is("waiting"))
        .body("capacityWait.since", notNullValue())
        .body("capacityWait.deadline", notNullValue());
    assertEquals(1, waits.queued().size());
  }

  @Test
  void refusesTheWaitThatHasNotExpired() {
    grantInLegal("boards:update");
    storeContract(CapacityWait.State.WAITING);

    given().contentType(ContentType.JSON).when().post(RETRIES).then()
        .statusCode(409).body("error.code", is("capacity_wait_not_expired"));
  }

  @Test
  void answersNotFoundForACardThatDoesNotExist() {
    grantInLegal("boards:update");

    given().contentType(ContentType.JSON).when().post(RETRIES).then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void asksForThePermissionToUpdateTheBoard() {
    grantInLegal("boards:read");
    storeContract(CapacityWait.State.EXPIRED);

    given().contentType(ContentType.JSON).when().post(RETRIES).then()
        .statusCode(403);
  }

  @Test
  void showsTheWaitInTheCardAndNothingWithoutIt() {
    grantInLegal("boards:read");
    storeContract(CapacityWait.State.EXPIRED);

    given().when().get("/v1/workspaces/w-legal/cards/card-7").then()
        .statusCode(200).body("capacityWait.state", is("expired"))
        .body("capacityWait.since", is("2026-12-10T09:00:00Z"));
    cards.clear();
    cards.put(LEGAL, new Card(CONTRACT, PURCHASES, TODO, 7, Position.first(),
        "Revisar contrato", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), 0, SAVED));
    given().when().get("/v1/workspaces/w-legal/cards/card-7").then()
        .statusCode(200).body("capacityWait", nullValue());
  }
}
