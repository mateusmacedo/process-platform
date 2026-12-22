package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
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
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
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
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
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

/** Etiquetas, prazo e checklist do cartão, os comandos de política dele. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardExtrasResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final CardId COFFEE_ID = new CardId("card-7");
  private static final String COFFEE = "/v1/workspaces/w-legal/cards/card-7";
  private static final String URGENT = COFFEE + "/labels/l-urgente";
  private static final String DUE = COFFEE + "/due";
  private static final String CHECKLIST = COFFEE + "/checklist";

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
  void storeTheCardAndTheCatalog() {
    boards.clear();
    cards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    storeBoard(new BoardLabels(List.of(
        new Label(new LabelId("l-urgente"), "Urgente", Color.DANGER),
        new Label(new LabelId("l-depois"), "Depois", Color.SECONDARY))));
    cards.put(LEGAL, new Card(COFFEE_ID, PURCHASES, new ColumnId("c-todo"), 7,
        Position.first(), "Comprar café", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, new Revision(1)));
  }

  private void storeBoard(BoardLabels labels) {
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), labels, 8, 1, new Revision(1)));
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

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void putsAndTakesOffTheLabelsOfTheCard() {
    grantInLegal("boards:update");

    command().when().put(URGENT).then().statusCode(200)
        .header("ETag", "\"2\"").body("labelIds", contains("l-urgente"));
    command().when().put(COFFEE + "/labels/l-depois").then().statusCode(200)
        .body("labelIds", contains("l-urgente", "l-depois"));
    command().when().delete(URGENT).then().statusCode(200)
        .body("labelIds", contains("l-depois"));
    assertEquals(List.of("card.labels-changed.v1", "card.labels-changed.v1",
        "card.labels-changed.v1"), types());
  }

  @Test
  void refusesALabelOutsideTheCatalogOfTheBoard() {
    grantInLegal("boards:update");

    command().when().put(COFFEE + "/labels/l-x").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void hidesTheLabelTheCatalogLost() {
    grantInLegal("boards:update", "boards:read");
    command().when().put(URGENT).then().statusCode(200);

    storeBoard(BoardLabels.none());

    given().when().get(COFFEE).then().statusCode(200)
        .body("labelIds", empty());
  }

  @Test
  void repeatsTheLabelForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");
    for (int attempt = 0; attempt < 2; attempt++) {
      command().header(FreshKeys.HEADER, "key-1").when().put(URGENT).then()
          .statusCode(200).header("ETag", "\"2\"")
          .body("labelIds", contains("l-urgente")).body("code", is("QD-7"));
    }
    assertEquals(List.of("card.labels-changed.v1"), types());
  }

  @Test
  void refusesTheCommandsWithoutTheUpdatePermissionOrTheKey() {
    grantInLegal("boards:read");

    command().when().put(URGENT).then().statusCode(403);
    command().noFilters().when().post(DUE + "/complete").then()
        .statusCode(400);
  }

  @Test
  void schedulesCompletesReopensAndClearsTheDue() {
    grantInLegal("boards:update");

    json(Map.of("date", "2026-12-10")).when().put(DUE).then().statusCode(200)
        .body("dueDate", is("2026-12-10")).body("dueDone", is(false));
    command().when().post(DUE + "/complete").then().statusCode(200)
        .body("dueDone", is(true));
    command().when().post(DUE + "/reopen").then().statusCode(200)
        .body("dueDone", is(false));
    command().when().delete(DUE).then().statusCode(200)
        .body("dueDate", nullValue()).body("dueDone", is(false));
    assertEquals(List.of("card.due-changed.v1", "card.due-completed.v1",
        "card.due-reopened.v1", "card.due-cleared.v1"), types());
  }

  @Test
  void refusesADateOutsideTheCalendarOrMissing() {
    grantInLegal("boards:update");

    json(Map.of("date", "2026-02-30")).when().put(DUE).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    json(Map.of()).when().put(DUE).then().statusCode(400)
        .body("error.fields.name", contains("date"));
  }

  @Test
  void refusesToCompleteACardWithoutDue() {
    grantInLegal("boards:update");

    command().when().post(DUE + "/complete").then().statusCode(409)
        .body("error.code", is("conflict"));
  }

  @Test
  void refusesAnOldRevisionWhenTheCommandSendsOne() {
    grantInLegal("boards:update");

    json(Map.of("date", "2026-12-10")).header("If-Match", "9").when()
        .put(DUE).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void addsChecksUnchecksAndRemovesTheItemsOfTheChecklist() {
    grantInLegal("boards:update");

    String item = json(Map.of("text", "Cotar")).when().post(CHECKLIST).then()
        .statusCode(200).body("checklist.text", contains("Cotar"))
        .body("checklist.done", contains(false)).extract()
        .path("checklist[0].id");
    command().when().post(CHECKLIST + "/" + item + "/check").then()
        .statusCode(200).body("checklist.done", contains(true));
    command().when().post(CHECKLIST + "/" + item + "/uncheck").then()
        .statusCode(200).body("checklist.done", contains(false));
    command().when().delete(CHECKLIST + "/" + item).then().statusCode(200)
        .body("checklist", empty());
    assertEquals(List.of("card.checklist-changed.v1",
        "card.checklist-changed.v1", "card.checklist-changed.v1",
        "card.checklist-changed.v1"), types());
  }

  @Test
  void refusesABlankItemOrAnUnknownOne() {
    grantInLegal("boards:update");

    json(Map.of("text", " ")).when().post(CHECKLIST).then().statusCode(400)
        .body("error.fields.name", contains("text"));
    command().when().post(CHECKLIST + "/i-x/check").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void repeatsTheItemForTheSameKeyWithTheSameId() {
    grantInLegal("boards:update");
    String first = json(Map.of("text", "Cotar"))
        .header(FreshKeys.HEADER, "key-1").when().post(CHECKLIST).then()
        .statusCode(200).extract().path("checklist[0].id");

    json(Map.of("text", "Cotar")).header(FreshKeys.HEADER, "key-1").when()
        .post(CHECKLIST).then().statusCode(200)
        .body("checklist.id", contains(first));
  }
}
