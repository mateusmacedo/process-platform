package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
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
import dev.processplatform.board.adapters.out.persistence.InMemoryCardTypes;
import dev.processplatform.board.adapters.out.persistence.InMemoryColumns;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.DomainFact;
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
class CardTypesResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");
  private static final String BOARD = "/v1/workspaces/w-legal/boards/b-compras";
  private static final String TYPES = BOARD + "/card-types";
  private static final String ORDER_TYPE = TYPES + "/t-pedido";
  private static final Revision SAVED = new Revision(1);
  private static final Map<String, Object> INVOICE = Map.of("type", "string",
      "title", "Nota fiscal");

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryColumns columns;

  @Inject
  InMemoryCardTypes cardTypes;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storePurchasesWithTheOrderType() {
    boards.clear();
    columns.clear();
    cardTypes.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 1, 0, SAVED));
    cardTypes.put(LEGAL, order(0));
  }

  private static CardType order(int usage) {
    return new CardType(ORDER, PURCHASES, "Pedido", Color.INFO,
        new CardFields(List.of(new CardField("invoice", "Nota fiscal",
            CardFieldKind.TEXT, List.of(), Optional.empty(), true))),
        usage, Instant.parse("2026-12-01T10:00:00Z"), SAVED);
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

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  @Test
  void addsTheTypeWithItsFieldsAndShowsItOnTheBoard() {
    grantInLegal("boards:update", "boards:read");
    Map<String, Object> fields = Map.of("type", "object", "properties",
        Map.of("amount", Map.of("type", "number", "title", "Valor")),
        "required", List.of("amount"));

    json(Map.of("name", " Patrimônio ", "color", "success", "fields", fields))
        .when().post(TYPES).then().statusCode(201).header("ETag", "\"1\"")
        .body("id", notNullValue()).body("name", is("Patrimônio"))
        .body("color", is("success")).body("cardCount", is(0))
        .body("fields.properties.amount.type", is("number"))
        .body("fields.required", contains("amount"));

    given().when().get(BOARD).then().statusCode(200)
        .body("cardTypes.name", contains("Pedido", "Patrimônio"))
        .body("cardTypes[0].fields.properties.invoice.title",
            is("Nota fiscal"));
    assertEquals(List.of("card-type.added.v1"), types());
  }

  @Test
  void addsATypeWithoutFields() {
    grantInLegal("boards:update");

    json(Map.of("name", "Despesa", "color", "warning")).when().post(TYPES)
        .then().statusCode(201).body("fields.properties", is(Map.of()));
  }

  @Test
  void refusesTheNameOfAnotherTypeAndAnUnknownColor() {
    grantInLegal("boards:update");

    json(Map.of("name", "pedido", "color", "info")).when().post(TYPES).then()
        .statusCode(409).body("error.code", is("conflict"));
    json(Map.of("name", "Despesa", "color", "pink")).when().post(TYPES).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesASchemaOutsideTheSliceWithTheRefusedPoints() {
    grantInLegal("boards:update");
    Map<String, Object> fields = Map.of("properties",
        Map.of("count", Map.of("type", "integer", "title", "Quantidade")));

    json(Map.of("name", "Despesa", "color", "info", "fields", fields)).when()
        .post(TYPES).then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.fields.name", contains("properties.count.type"));
    json(Map.of("name", "Despesa", "color", "info", "fields", "texto")).when()
        .post(TYPES).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void renamesAndRecolorsTheTypeByPatch() {
    grantInLegal("boards:update");

    json(Map.of("name", "Compra", "color", "danger")).header("If-Match", "1")
        .when().patch(ORDER_TYPE).then().statusCode(200)
        .header("ETag", "\"2\"").body("name", is("Compra"))
        .body("color", is("danger"));
    assertEquals(List.of("card-type.renamed.v1", "card-type.recolored.v1"),
        types());
  }

  @Test
  void refusesAPatchWithoutIfMatchOrOverAnOldRevision() {
    grantInLegal("boards:update");

    json(Map.of("name", "Compra")).when().patch(ORDER_TYPE).then()
        .statusCode(400);
    json(Map.of("name", "Compra")).header("If-Match", "\"7\"").when()
        .patch(ORDER_TYPE).then().statusCode(412);
  }

  @Test
  void definesTheFieldsByTheirCommandRoute() {
    grantInLegal("boards:update");
    Map<String, Object> schema = Map.of("properties", Map.of("invoice",
        INVOICE, "paid", Map.of("type", "boolean", "title", "Pago")),
        "required", List.of("invoice"));

    json(schema).when().put(ORDER_TYPE + "/fields").then().statusCode(200)
        .header("ETag", "\"2\"")
        .body("fields.properties.paid.type", is("boolean"))
        .body("fields.additionalProperties", is(false));
    assertEquals(List.of("card-type.fields-defined.v1"), types());
  }

  @Test
  void answersTheSameTypeForTheSameRequestWithTheSameKey() {
    grantInLegal("boards:update");
    Map<String, Object> schema = Map.of("properties",
        Map.of("paid", Map.of("type", "boolean", "title", "Pago")));

    json(schema).header("Idempotency-Key", "k-fields").when()
        .put(ORDER_TYPE + "/fields").then().statusCode(200)
        .header("ETag", "\"2\"");
    json(schema).header("Idempotency-Key", "k-fields").when()
        .put(ORDER_TYPE + "/fields").then().statusCode(200)
        .header("ETag", "\"2\"")
        .body("fields.properties.paid.title", is("Pago"));
    assertEquals(List.of("card-type.fields-defined.v1"), types());
  }

  @Test
  void refusesFieldsThatAreNotAnObject() {
    grantInLegal("boards:update");

    json(List.of("invoice")).when().put(ORDER_TYPE + "/fields").then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void removesTheTypeThatNoCardUses() {
    grantInLegal("boards:update");

    given().header("If-Match", "1").when().delete(ORDER_TYPE).then()
        .statusCode(204);
    assertNull(cardTypes.get(LEGAL, PURCHASES, ORDER));
    assertEquals(List.of("card-type.removed.v1"), types());
  }

  @Test
  void refusesToRemoveATypeInUse() {
    grantInLegal("boards:update");
    cardTypes.put(LEGAL, order(2));

    given().header("If-Match", "1").when().delete(ORDER_TYPE).then()
        .statusCode(409).body("error.code", is("card_type_in_use"));
  }

  @Test
  void answersNotFoundForAnUnknownTypeAndForbiddenWithoutPermission() {
    grantInLegal("boards:update");
    json(Map.of("name", "Compra")).header("If-Match", "1").when()
        .patch(TYPES + "/t-unknown").then().statusCode(404);

    grantInLegal("boards:read");
    json(Map.of("name", "Despesa", "color", "info")).when().post(TYPES).then()
        .statusCode(403);
  }
}
