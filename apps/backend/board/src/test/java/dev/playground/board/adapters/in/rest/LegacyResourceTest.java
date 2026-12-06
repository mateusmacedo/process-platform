package dev.playground.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import dev.playground.board.adapters.out.persistence.InMemoryBoards;
import dev.playground.board.adapters.out.persistence.InMemoryCards;
import dev.playground.board.adapters.out.persistence.InMemoryReceipts;
import dev.playground.board.adapters.out.rest.AccessClient;
import dev.playground.board.core.domain.model.Archival;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardLabels;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Checklist;
import dev.playground.board.core.domain.model.ChildCounts;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyStored;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyStored;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Os campos de transição de "Comprar café" (card-7) e do quadro "Compras": o
 * serviço guarda o objeto JSON que o motor do painel manda e o devolve como
 * foi gravado, até o teto de cada campo.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class LegacyResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Revision SAVED = new Revision(1);
  private static final String COFFEE = "/v1/workspaces/w-legal/cards/card-7";
  private static final String PROCESS = COFFEE + "/legacy-process";
  private static final String STEP_OF = COFFEE + "/legacy-step-of";
  private static final String BOARD = "/v1/workspaces/w-legal/boards/b-compras";
  private static final String BINDINGS = BOARD + "/legacy-bindings";
  private static final Map<String, Object> RUN = Map.of("definitionId", "d-1",
      "version", 2, "status", "running", "log",
      List.of(Map.of("kind", "started", "at", "2026-12-06T12:00:00Z")),
      "data", Map.of("valor", 1500.25, "aprovado", true));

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
  void storeTheBoardAndTheCard() {
    boards.clear();
    cards.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 7, SAVED));
    cards.put(LEGAL, card(Optional.empty()));
    grantInLegal("boards:update", "boards:read");
  }

  private static Card card(Optional<Archival> archival) {
    return new Card(new CardId("card-7"), PURCHASES, TODO, 7, Position.first(),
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

  private List<DomainFact> facts() {
    return receipts.facts();
  }

  private static RequestSpecification command() {
    return given().contentType(ContentType.JSON);
  }

  private static String jsonOfBytes(int bytes) {
    String prefix = "{\"run\":\"";
    String suffix = "\"}";
    return prefix + "x".repeat(bytes - prefix.length() - suffix.length())
        + suffix;
  }

  @Test
  void storesTheProcessAndGivesItBackAsItWasWritten() {
    command().body(RUN).when().put(PROCESS).then().statusCode(200)
        .header("ETag", "\"2\"").body("legacyProcess.definitionId", is("d-1"))
        .body("legacyProcess.data.valor", is(1500.25f))
        .body("legacyStepOf", nullValue());

    given().when().get(COFFEE).then().statusCode(200)
        .body("legacyProcess.version", is(2))
        .body("legacyProcess.status", is("running"))
        .body("legacyProcess.log[0].kind", is("started"))
        .body("legacyProcess.data.aprovado", is(true));
    given().queryParam("columnId", "c-todo").when()
        .get(BOARD + "/cards").then().statusCode(200)
        .body("items[0].legacyProcess.definitionId", is("d-1"));
    assertEquals(List.of(new CardLegacyStored(facts().get(0).occurrence(),
        "legacyProcess")), facts());
  }

  @Test
  void storesAndClearsTheStepOfTheCardApartFromTheProcess() {
    command().body(RUN).when().put(PROCESS).then().statusCode(200);
    command().body(Map.of("cardId", "card-1", "tokenId", "t-3")).when()
        .put(STEP_OF).then().statusCode(200).header("ETag", "\"3\"")
        .body("legacyStepOf.tokenId", is("t-3"))
        .body("legacyProcess.definitionId", is("d-1"));

    command().when().delete(STEP_OF).then().statusCode(200)
        .header("ETag", "\"4\"").body("legacyStepOf", nullValue())
        .body("legacyProcess.definitionId", is("d-1"));
    command().when().delete(PROCESS).then().statusCode(200)
        .body("legacyProcess", nullValue());

    assertEquals(new CardLegacyCleared(facts().get(2).occurrence(),
        "legacyStepOf"), facts().get(2));
    assertEquals(4, facts().size());
  }

  @Test
  void keepsTheSameValueWithoutWriting() {
    command().body(RUN).when().put(PROCESS).then().statusCode(200);

    command().body(RUN).when().put(PROCESS).then().statusCode(200)
        .header("ETag", "\"2\"");
    command().when().delete(STEP_OF).then().statusCode(200)
        .header("ETag", "\"2\"");

    assertEquals(1, facts().size());
  }

  /**
   * NOTE: o valor no teto do {@code legacyProcess} volta numa resposta acima
   * de 8 KB, que o servidor de eventos simulado do runtime Lambda não entrega;
   * ele é conferido contra o Floci, que roda no runtime container.
   */
  @Test
  void acceptsTheStepOfAtTheCapAndRefusesTheFieldsAbove() {
    String atCap = jsonOfBytes(4 * 1024);

    command().body(atCap).when().put(STEP_OF).then().statusCode(200)
        .body("legacyStepOf.run.size()", is(4 * 1024 - 10));
    command().body(jsonOfBytes(4 * 1024 + 1)).when().put(STEP_OF).then()
        .statusCode(413).body("error.code", is("legacy_field_too_large"));
    command().body(jsonOfBytes(128 * 1024 + 1)).when().put(PROCESS).then()
        .statusCode(413).body("error.code", is("legacy_field_too_large"))
        .body("error.message",
            is("O campo legacyProcess tem no máximo 128 KB."));

    given().when().get(COFFEE).then().body("revision", is(2))
        .body("legacyProcess", nullValue());
  }

  @Test
  void refusesAValueThatIsNotAnObject() {
    command().body("[1, 2]").when().put(PROCESS).then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.message",
            is("O campo legacyProcess precisa ser um objeto JSON"));
    command().body("null").when().put(BINDINGS).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    command().when().put(STEP_OF).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesTheArchivedCard() {
    cards.put(LEGAL, card(Optional.of(new Archival(
        Instant.parse("2026-12-06T12:00:00Z"), new CardId("card-7")))));

    command().body(RUN).when().put(PROCESS).then().statusCode(409)
        .body("error.code", is("conflict"));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    grantInLegal("boards:read");

    command().body(RUN).when().put(PROCESS).then().statusCode(403);
    command().body(RUN).when().put(BINDINGS).then().statusCode(403);
  }

  @Test
  void answersTheSameRequestWithTheFirstResponse() {
    command().header(FreshKeys.HEADER, "key-run").body(RUN).when()
        .put(PROCESS).then().statusCode(200).header("ETag", "\"2\"");

    command().header(FreshKeys.HEADER, "key-run").body(RUN).when()
        .put(PROCESS).then().statusCode(200).header("ETag", "\"2\"")
        .body("legacyProcess.status", is("running"));

    assertEquals(1, facts().size());
  }

  @Test
  void storesAndClearsTheBindingsOfTheBoard() {
    Map<String, Object> bindings = Map.of("startBindings",
        List.of(Map.of("id", "s-1", "laneId", "c-todo")), "processes",
        List.of());

    command().body(bindings).when().put(BINDINGS).then().statusCode(200)
        .header("ETag", "\"2\"")
        .body("legacyBindings.startBindings[0].laneId", is("c-todo"));
    given().when().get(BOARD).then().statusCode(200)
        .body("legacyBindings.startBindings.id", contains("s-1"));
    given().when().get("/v1/workspaces/w-legal/boards").then()
        .statusCode(200)
        .body("items[0].legacyBindings.startBindings.id", contains("s-1"));
    command().header("If-Match", "\"2\"").when().delete(BINDINGS).then()
        .statusCode(200).header("ETag", "\"3\"")
        .body("legacyBindings", nullValue());

    assertEquals(List.of(
        new BoardLegacyStored(facts().get(0).occurrence(), "legacyBindings"),
        new BoardLegacyCleared(facts().get(1).occurrence(), "legacyBindings")),
        facts());
  }

  @Test
  void refusesTheBindingsAboveTheCapAndOverAnOldRevision() {
    command().body(jsonOfBytes(256 * 1024 + 1)).when().put(BINDINGS).then()
        .statusCode(413).body("error.code", is("legacy_field_too_large"));
    command().header("If-Match", "\"9\"").body(Map.of("processes", List.of()))
        .when().put(BINDINGS).then().statusCode(412);
  }

  @Test
  void answersTheSameBindingsRequestWithTheFirstResponse() {
    Map<String, Object> bindings = Map.of("processes", List.of());
    command().header(FreshKeys.HEADER, "key-b").body(bindings).when()
        .put(BINDINGS).then().statusCode(200);

    command().header(FreshKeys.HEADER, "key-b").body(bindings).when()
        .put(BINDINGS).then().statusCode(200).header("ETag", "\"2\"")
        .body("legacyBindings.processes.size()", is(0));

    assertEquals(1, facts().size());
  }
}
