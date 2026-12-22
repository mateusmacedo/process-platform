package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCardTypes;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WipLimit;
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
class CardsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final String BOARD_CARDS = "/v1/workspaces/w-legal/boards/b-compras/cards";
  private static final String COFFEE = "/v1/workspaces/w-legal/cards/card-7";
  private static final String MOVES = COFFEE + "/moves";
  private static final Revision SAVED = new Revision(1);
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");
  private static final String TYPE = COFFEE + "/type";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryCardTypes cardTypes;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storePurchasesWithOneCard() {
    boards.clear();
    columns.clear();
    cards.clear();
    receipts.clear();
    cardTypes.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 1, SAVED));
    cardTypes.put(LEGAL, new CardType(ORDER, PURCHASES, "Pedido", Color.INFO,
        new CardFields(List.of(
            new CardField("invoice", "Nota fiscal", CardFieldKind.TEXT,
                List.of(), Optional.empty(), true),
            new CardField("amount", "Valor", CardFieldKind.NUMBER, List.of(),
                Optional.empty(), false))),
        0, Instant.parse("2026-12-01T10:00:00Z"), SAVED));
    Position first = Position.first();
    storeColumn(TODO, first, Optional.empty(), false, 1);
    storeColumn(DOING, Position.after(first).orElseThrow(), Optional.empty(),
        false, 0);
    cards.put(LEGAL, card("card-7", TODO, 7, first, "Comprar café"));
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private void storeColumn(ColumnId id, Position position,
      Optional<WipLimit> wip, boolean locked, int cards) {
    Optional<Position> end = cards == 0
        ? Optional.empty()
        : Optional.of(Position.first());
    columns.put(LEGAL, new Column(id, PURCHASES, id.value(), position, wip,
        false, locked, cards, end, SAVED));
  }

  private static Card card(String id, ColumnId column, long number,
      Position position, String title) {
    return new Card(new CardId(id), PURCHASES, column, number, position,
        title, "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), 0,
        SAVED);
  }

  private List<String> types() {
    return receipts.facts().stream().map(DomainFact::type).toList();
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void createsTheCardAtTheEndOfTheColumnWithTheRevisionInTheETag() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-todo", "title", " Pagar boleto ",
        "description", "Do mês")).when().post(BOARD_CARDS).then()
        .statusCode(201).header("ETag", "\"1\"")
        .body("id", notNullValue()).body("boardId", is("b-compras"))
        .body("columnId", is("c-todo")).body("number", is(8))
        .body("code", is("QD-8")).body("title", is("Pagar boleto"))
        .body("description", is("Do mês")).body("revision", is(1));
  }

  @Test
  void refusesACardWithoutTitle() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-todo")).when().post(BOARD_CARDS).then()
        .statusCode(400).body("error.code", is("invalid_input"))
        .body("error.fields.name", contains("title"));
  }

  @Test
  void refusesAColumnOfAnotherBoard() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-unknown", "title", "Pagar boleto")).when()
        .post(BOARD_CARDS).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesALockedColumn() {
    grantInLegal("boards:update");
    storeColumn(DOING, Position.after(Position.first()).orElseThrow(),
        Optional.empty(), true, 0);

    json(Map.of("columnId", "c-doing", "title", "Pagar boleto")).when()
        .post(BOARD_CARDS).then().statusCode(409)
        .body("error.code", is("column_locked"));
  }

  @Test
  void refusesAColumnFullUnderAStrictLimit() {
    grantInLegal("boards:update");
    storeColumn(TODO, Position.first(), Optional.of(new WipLimit(1, true)),
        false, 1);

    json(Map.of("columnId", "c-todo", "title", "Pagar boleto")).when()
        .post(BOARD_CARDS).then().statusCode(409)
        .body("error.code", is("column_wip_limit"));
  }

  @Test
  void refusesToCreateWithoutTheUpdatePermission() {
    grantInLegal("boards:read");

    json(Map.of("columnId", "c-todo", "title", "Pagar boleto")).when()
        .post(BOARD_CARDS).then().statusCode(403);
  }

  @Test
  void listsTheCardsOfAColumnInOrder() {
    grantInLegal("boards:read");
    cards.put(LEGAL, card("card-9", TODO, 9,
        Position.after(Position.first()).orElseThrow(), "Pagar boleto"));
    cards.put(LEGAL,
        card("card-10", DOING, 10, Position.first(), "Lavar a louça"));

    given().queryParam("columnId", "c-todo").when().get(BOARD_CARDS).then()
        .statusCode(200)
        .body("items.title", contains("Comprar café", "Pagar boleto"))
        .body("items.code", contains("QD-7", "QD-9"))
        .body("nextCursor", nullValue());
  }

  @Test
  void searchesTheColumnByTitleAndCode() {
    grantInLegal("boards:read");
    cards.put(LEGAL, card("card-9", TODO, 9,
        Position.after(Position.first()).orElseThrow(), "Pagar boleto"));

    given().queryParam("columnId", "c-todo").queryParam("query", "CAFE")
        .when().get(BOARD_CARDS).then().statusCode(200)
        .body("items.title", contains("Comprar café"));
    given().queryParam("columnId", "c-todo").queryParam("query", "qd-9")
        .when().get(BOARD_CARDS).then().statusCode(200)
        .body("items.title", contains("Pagar boleto"));
  }

  @Test
  void requiresTheColumnToList() {
    grantInLegal("boards:read");

    given().when().get(BOARD_CARDS).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void viewsTheCardWithTheRevisionInTheETag() {
    grantInLegal("boards:read");

    given().when().get(COFFEE).then().statusCode(200).header("ETag", "\"1\"")
        .body("code", is("QD-7")).body("title", is("Comprar café"))
        .body("description", is(""));
  }

  @Test
  void answersNotFoundForAnUnknownCard() {
    grantInLegal("boards:read");

    given().when().get("/v1/workspaces/w-legal/cards/card-unknown").then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void editsTheTitleAndTheDescriptionOverTheRevisionRead() {
    grantInLegal("boards:update");

    json(Map.of("title", "Comprar chá", "description", "Da semana"))
        .header("If-Match", "\"1\"").when().patch(COFFEE).then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("title", is("Comprar chá")).body("description", is("Da semana"))
        .body("revision", is(2));
  }

  @Test
  void keepsWhatIsAbsentAndDropsTheDescriptionSentAsNull() {
    grantInLegal("boards:update");
    json(Map.of("description", "Do mês")).header("If-Match", "1").when()
        .patch(COFFEE).then().statusCode(200)
        .body("title", is("Comprar café"));
    Map<String, Object> withoutDescription = new HashMap<>();
    withoutDescription.put("description", null);

    json(withoutDescription).header("If-Match", "2").when().patch(COFFEE)
        .then().statusCode(200).body("description", is(""));
  }

  @Test
  void refusesAnEditOverAnOldRevision() {
    grantInLegal("boards:update");

    json(Map.of("title", "Comprar chá")).header("If-Match", "\"5\"").when()
        .patch(COFFEE).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void requiresTheRevisionToEdit() {
    grantInLegal("boards:update");

    json(Map.of("title", "Comprar chá")).when().patch(COFFEE).then()
        .statusCode(400);
  }

  @Test
  void refusesABlankTitleInTheEdit() {
    grantInLegal("boards:update");

    json(Map.of("title", " ")).header("If-Match", "1").when().patch(COFFEE)
        .then().statusCode(400).body("error.fields.name", contains("title"));
  }

  @Test
  void refusesATitleOfOnlyWhitespaceOrWithALineBreakInTheEdit() {
    grantInLegal("boards:update");

    json(Map.of("title", " \t\f ")).header("If-Match", "1").when()
        .patch(COFFEE).then().statusCode(400)
        .body("error.fields.name", contains("title"));
    json(Map.of("title", "Comprar\nchá")).header("If-Match", "1").when()
        .patch(COFFEE).then().statusCode(400)
        .body("error.fields.name", contains("title"));
  }

  @Test
  void acceptsATitleWithSpacesAroundAndStoresItStripped() {
    grantInLegal("boards:update");

    json(Map.of("title", "  Comprar chá  ")).header("If-Match", "1").when()
        .patch(COFFEE).then().statusCode(200).body("title", is("Comprar chá"));
  }

  @Test
  void keepsTheTitleSentAsNull() {
    grantInLegal("boards:update");
    Map<String, Object> withNullTitle = new HashMap<>();
    withNullTitle.put("title", null);
    withNullTitle.put("description", "Do mês");

    json(withNullTitle).header("If-Match", "1").when().patch(COFFEE).then()
        .statusCode(200).body("title", is("Comprar café"))
        .body("description", is("Do mês"));
  }

  @Test
  void repeatsTheCreationForTheSameKeyWithTheCodeOfTheBoard() {
    grantInLegal("boards:update");
    Map<String, Object> body = Map.of("columnId", "c-todo", "title",
        "Comprar papel");
    String id = json(body).header(FreshKeys.HEADER, "key-1").when()
        .post(BOARD_CARDS).then().statusCode(201).extract().path("id");

    json(body).header(FreshKeys.HEADER, "key-1").when().post(BOARD_CARDS)
        .then().statusCode(201).body("id", is(id)).body("code", is("QD-8"));
    assertEquals(List.of("card.created.v1"), types());
  }

  @Test
  void repeatsTheEditForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");

    json(Map.of("title", "Comprar chá")).header("If-Match", "1")
        .header(FreshKeys.HEADER, "key-1").when().patch(COFFEE).then()
        .statusCode(200).header("ETag", "\"2\"");
    json(Map.of("title", "Comprar chá")).header("If-Match", "1")
        .header(FreshKeys.HEADER, "key-1").when().patch(COFFEE).then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("title", is("Comprar chá"));
    assertEquals(List.of("card.retitled.v1"), types());
  }

  @Test
  void refusesTheSameKeyForAnotherEdit() {
    grantInLegal("boards:update");
    json(Map.of("title", "Comprar chá")).header("If-Match", "1")
        .header(FreshKeys.HEADER, "key-1").when().patch(COFFEE).then()
        .statusCode(200);

    json(Map.of("title", "Comprar mate")).header("If-Match", "2")
        .header(FreshKeys.HEADER, "key-1").when().patch(COFFEE).then()
        .statusCode(409).body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void movesTheCardToTheEndOfAnotherColumnWithTheRevisionInTheETag() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-doing")).header("If-Match", "1").when()
        .post(MOVES).then().statusCode(200).header("ETag", "\"2\"")
        .body("columnId", is("c-doing")).body("revision", is(2))
        .body("code", is("QD-7"));
    assertEquals(0, columns.get(LEGAL, column(TODO)).occupancy());
    assertEquals(1, columns.get(LEGAL, column(DOING)).occupancy());
    assertEquals(List.of("card.moved.v1"), types());
  }

  @Test
  void movesTheCardBeforeACardOfTheTargetColumn() {
    grantInLegal("boards:update");
    Position first = Position.first();
    storeColumn(DOING, Position.after(first).orElseThrow(), Optional.empty(),
        false, 1);
    cards.put(LEGAL, card("card-8", DOING, 8, first, "Pagar boleto"));

    json(Map.of("columnId", "c-doing", "beforeCardId", "card-8")).when()
        .post(MOVES).then().statusCode(200).body("columnId", is("c-doing"));
    assertEquals(2, columns.get(LEGAL, column(DOING)).occupancy());
  }

  @Test
  void refusesAMoveWithoutIdempotencyKey() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-doing")).noFilters().when().post(MOVES).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAMoveWithoutTheTargetColumn() {
    grantInLegal("boards:update");

    json(Map.of()).when().post(MOVES).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesABlankReferenceCard() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-doing", "beforeCardId", " ")).when()
        .post(MOVES).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAReferenceCardOutsideTheTargetColumn() {
    grantInLegal("boards:update");
    cards.put(LEGAL,
        card("card-8", TODO, 8, Position.after(Position.first()).orElseThrow(),
            "Pagar boleto"));

    json(Map.of("columnId", "c-doing", "beforeCardId", "card-8")).when()
        .post(MOVES).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAMoveIntoALockedColumn() {
    grantInLegal("boards:update");
    storeColumn(DOING, Position.after(Position.first()).orElseThrow(),
        Optional.empty(), true, 0);

    json(Map.of("columnId", "c-doing")).when().post(MOVES).then()
        .statusCode(409).body("error.code", is("column_locked"));
  }

  @Test
  void refusesAMoveIntoAColumnFullUnderAStrictLimit() {
    grantInLegal("boards:update");
    storeColumn(DOING, Position.after(Position.first()).orElseThrow(),
        Optional.of(new WipLimit(1, true)), false, 1);

    json(Map.of("columnId", "c-doing")).when().post(MOVES).then()
        .statusCode(409).body("error.code", is("column_wip_limit"));
  }

  @Test
  void refusesAMoveOverAnOldRevision() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-doing")).header("If-Match", "9").when()
        .post(MOVES).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesToMoveWithoutTheUpdatePermission() {
    grantInLegal("boards:read");

    json(Map.of("columnId", "c-doing")).when().post(MOVES).then()
        .statusCode(403);
  }

  @Test
  void repeatsTheMoveForTheSameKeyWithoutMovingAgain() {
    grantInLegal("boards:update");

    json(Map.of("columnId", "c-doing")).header(FreshKeys.HEADER, "key-1")
        .when().post(MOVES).then().statusCode(200).header("ETag", "\"2\"");
    json(Map.of("columnId", "c-doing")).header(FreshKeys.HEADER, "key-1")
        .when().post(MOVES).then().statusCode(200).header("ETag", "\"2\"")
        .body("columnId", is("c-doing"));
    assertEquals(List.of("card.moved.v1"), types());
  }

  @Test
  void refusesTheSameKeyForAnotherMove() {
    grantInLegal("boards:update");
    json(Map.of("columnId", "c-doing")).header(FreshKeys.HEADER, "key-1")
        .when().post(MOVES).then().statusCode(200);

    json(Map.of("columnId", "c-todo")).header(FreshKeys.HEADER, "key-1")
        .when().post(MOVES).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  private static Column column(ColumnId id) {
    return new Column(id, PURCHASES, id.value(), Position.first(),
        Optional.empty(), false, false, 0, Optional.empty(), SAVED);
  }

  @Test
  void putsTheCardInATypeWithTheValuesOfItsFields() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("typeId", "t-pedido", "fields",
        Map.of("invoice", "NF-1", "amount", 12.50))).when().put(TYPE).then()
        .statusCode(200).header("ETag", "\"2\"")
        .body("typeId", is("t-pedido")).body("fields.invoice", is("NF-1"))
        .body("fields.amount", is(12.5f));

    given().when().get(COFFEE).then().statusCode(200)
        .body("typeId", is("t-pedido")).body("fields.invoice", is("NF-1"));
    assertEquals(1, cardTypes.get(LEGAL, PURCHASES, ORDER).usage());
    assertEquals(List.of("card.type-changed.v1"), types());
  }

  @Test
  void refusesTheValuesThatDoNotFitTheTypeWithTheRefusedFields() {
    grantInLegal("boards:update");

    json(Map.of("typeId", "t-pedido", "fields", Map.of("amount", "dez")))
        .when().put(TYPE).then().statusCode(422)
        .body("error.code", is("invalid_card_fields"))
        .body("error.fields.name", contains("amount", "invoice"))
        .body("error.fields[0].message",
            is("O campo Valor recebe um número."));
    assertEquals(0, cardTypes.get(LEGAL, PURCHASES, ORDER).usage());
  }

  @Test
  void refusesATypeThatIsNotOfTheBoardOfTheCard() {
    grantInLegal("boards:update");

    json(Map.of("typeId", "t-unknown")).when().put(TYPE).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void answersTheSameCardForTheSameTypeRequestWithTheSameKey() {
    grantInLegal("boards:update");
    Map<String, Object> body = Map.of("typeId", "t-pedido", "fields",
        Map.of("invoice", "NF-1"));

    json(body).header("Idempotency-Key", "k-type").when().put(TYPE).then()
        .statusCode(200).header("ETag", "\"2\"");
    json(body).header("Idempotency-Key", "k-type").when().put(TYPE).then()
        .statusCode(200).header("ETag", "\"2\"").body("code", is("QD-7"))
        .body("fields.invoice", is("NF-1"));
    assertEquals(1, cardTypes.get(LEGAL, PURCHASES, ORDER).usage());
  }

  @Test
  void takesTheCardBackToTheStandardType() {
    grantInLegal("boards:update");
    json(Map.of("typeId", "t-pedido", "fields", Map.of("invoice", "NF-1")))
        .when().put(TYPE).then().statusCode(200);

    given().header("If-Match", "2").when().delete(TYPE).then()
        .statusCode(200).header("ETag", "\"3\"")
        .body("typeId", nullValue()).body("fields", is(Map.of()));
    assertEquals(0, cardTypes.get(LEGAL, PURCHASES, ORDER).usage());
  }

  @Test
  void fillsAndClearsTheFieldsByPatch() {
    grantInLegal("boards:update");
    json(Map.of("typeId", "t-pedido", "fields", Map.of("invoice", "NF-1")))
        .when().put(TYPE).then().statusCode(200);
    Map<String, Object> fields = new HashMap<>();
    fields.put("amount", 30);
    fields.put("invoice", "NF-2");

    json(Map.of("fields", fields)).header("If-Match", "2").when().patch(COFFEE)
        .then().statusCode(200).body("fields.amount", is(30))
        .body("fields.invoice", is("NF-2"));
    Map<String, Object> clearing = new HashMap<>();
    clearing.put("amount", null);
    json(Map.of("fields", clearing)).header("If-Match", "3").when()
        .patch(COFFEE).then().statusCode(200)
        .body("fields.amount", nullValue());
    assertEquals(List.of("card.type-changed.v1", "card.fields-changed.v1",
        "card.fields-changed.v1"), types());
  }

  @Test
  void refusesFieldsByPatchThatDoNotFitTheType() {
    grantInLegal("boards:update");

    json(Map.of("fields", Map.of("invoice", "NF-1"))).header("If-Match", "1")
        .when().patch(COFFEE).then().statusCode(422)
        .body("error.fields.name", contains("invoice"));
    json(Map.of("fields", "texto")).header("If-Match", "1").when()
        .patch(COFFEE).then().statusCode(400);
  }
}
