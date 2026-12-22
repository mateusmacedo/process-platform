package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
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
class BoardLabelsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final String BOARD = "/v1/workspaces/w-legal/boards/b-compras";
  private static final String LABELS = BOARD + "/labels";
  private static final String URGENT_LABEL = LABELS + "/l-urgente";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storePurchasesWithOneLabel() {
    boards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(),
        new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER))),
        1, 0, new Revision(1)));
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
  void addsTheLabelAtTheEndOfTheCatalogWithTheRevisionOfTheBoard() {
    grantInLegal("boards:update", "boards:read");

    json(Map.of("name", " Cliente ", "color", "info")).when().post(LABELS)
        .then().statusCode(201).header("ETag", "\"2\"")
        .body("name", is("Cliente")).body("color", is("info"))
        .body("revision", is(2));

    given().when().get(BOARD).then().statusCode(200)
        .body("labels.name", contains("Urgente", "Cliente"))
        .body("labels.color", contains("danger", "info"));
    assertEquals(List.of("board.label-added.v1"), types());
  }

  @Test
  void repeatsTheAdditionForTheSameKeyWithTheSameLabel() {
    grantInLegal("boards:update");
    Map<String, Object> body = Map.of("name", "Cliente", "color", "info");
    String id = json(body).header(FreshKeys.HEADER, "key-1").when()
        .post(LABELS).then().statusCode(201).extract().path("id");

    json(body).header(FreshKeys.HEADER, "key-1").when().post(LABELS).then()
        .statusCode(201).header("ETag", "\"2\"").body("id", is(id));
    assertEquals(List.of("board.label-added.v1"), types());
  }

  @Test
  void refusesANameTakenOrAnUnknownColor() {
    grantInLegal("boards:update");

    json(Map.of("name", "urgente", "color", "info")).when().post(LABELS)
        .then().statusCode(409).body("error.code", is("conflict"));
    json(Map.of("name", "Cliente", "color", "roxa")).when().post(LABELS)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    json(Map.of("color", "info")).when().post(LABELS).then().statusCode(400)
        .body("error.fields.name", contains("name"));
  }

  @Test
  void refusesToAddWithoutTheUpdatePermission() {
    grantInLegal("boards:read");

    json(Map.of("name", "Cliente", "color", "info")).when().post(LABELS)
        .then().statusCode(403).body("error.code", is("forbidden"));
  }

  @Test
  void renamesAndRecolorsTheLabelOverTheRevisionOfTheBoard() {
    grantInLegal("boards:update");

    json(Map.of("name", "Prioridade", "color", "warning"))
        .header("If-Match", "\"1\"").when().patch(URGENT_LABEL).then()
        .statusCode(200).header("ETag", "\"2\"").body("id", is("l-urgente"))
        .body("name", is("Prioridade")).body("color", is("warning"));
    assertEquals(List.of("board.label-renamed.v1", "board.label-recolored.v1"),
        types());
  }

  @Test
  void repeatsTheEditForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");
    for (int attempt = 0; attempt < 2; attempt++) {
      json(Map.of("name", "Prioridade")).header("If-Match", "1")
          .header(FreshKeys.HEADER, "key-1").when().patch(URGENT_LABEL).then()
          .statusCode(200).header("ETag", "\"2\"")
          .body("name", is("Prioridade"));
    }
    assertEquals(List.of("board.label-renamed.v1"), types());
  }

  @Test
  void refusesAnEditWithoutTheRevisionOrOverAnOldOne() {
    grantInLegal("boards:update");

    json(Map.of("name", "Prioridade")).when().patch(URGENT_LABEL).then()
        .statusCode(400);
    json(Map.of("name", "Prioridade")).header("If-Match", "9").when()
        .patch(URGENT_LABEL).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void answersNotFoundForALabelOutsideTheCatalog() {
    grantInLegal("boards:update");

    json(Map.of("name", "X")).header("If-Match", "1").when()
        .patch(LABELS + "/l-x").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void removesTheLabelWithTheNewRevisionOfTheBoardInTheETag() {
    grantInLegal("boards:update");
    for (int attempt = 0; attempt < 2; attempt++) {
      given().header("If-Match", "1").header(FreshKeys.HEADER, "key-1")
          .when().delete(URGENT_LABEL).then().statusCode(204)
          .header("ETag", "\"2\"");
    }

    assertFalse(boards.get(LEGAL, PURCHASES).labels().has(URGENT));
    assertEquals(List.of("board.label-removed.v1"), types());
  }

  @Test
  void refusesARemovalWithoutTheRevision() {
    grantInLegal("boards:update");

    given().when().delete(URGENT_LABEL).then().statusCode(400);
  }
}
