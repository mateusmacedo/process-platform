package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryBindings;
import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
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

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class BoardBindingRemovalResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final String BINDINGS = "/v1/workspaces/w-legal/boards/b-compras/bindings";
  private static final String REVIEW = BINDINGS + "/contract-review";

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryBindings bindings;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheBindingInUse() {
    boards.clear();
    bindings.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 1, 0,
        new Revision(1)));
    bindings.put(LEGAL, BindingSamples.version(PURCHASES,
        BindingSamples.REVIEW, 2, BindingSamples.terms(TODO)));
  }

  /**
   * WHY: o fake dos vínculos é o mesmo bean em todas as classes de teste, e o
   * vínculo deixado aqui iniciaria execuções nos movimentos das outras.
   */
  @AfterEach
  void forgetTheBindings() {
    bindings.clear();
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  @Test
  void removesTheBindingWithTheInactiveVersionInTheBodyAndTheEtag() {
    grantInLegal("boards:update", "boards:read");

    given().header("If-Match", "\"2\"").when().delete(REVIEW).then()
        .statusCode(200).header("ETag", is("\"3\""))
        .body("bindingKey", is("contract-review")).body("version", is(3))
        .body("active", is(false)).body("activatedBy", is("p-ana"))
        .body("trigger.columnId", is("c-todo"));
    given().when().get(BINDINGS).then().statusCode(200)
        .body("items", hasSize(0));
  }

  @Test
  void answersTheRepeatedRemovalFromTheReceipt() {
    grantInLegal("boards:update");

    given().header(FreshKeys.HEADER, "remover-1").when().delete(REVIEW)
        .then().statusCode(200);
    given().header(FreshKeys.HEADER, "remover-1").when().delete(REVIEW)
        .then().statusCode(200).header("ETag", is("\"3\""))
        .body("version", is(3)).body("active", is(false));
    assertEquals(2, bindings.versions().size());
  }

  @Test
  void answersTheRemovedBindingWithoutWritingAgain() {
    grantInLegal("boards:update");
    given().when().delete(REVIEW).then().statusCode(200);

    given().header("If-Match", "\"0\"").when().delete(REVIEW).then()
        .statusCode(200).body("version", is(3)).body("active", is(false));
    assertEquals(2, bindings.versions().size());
  }

  @Test
  void refusesAnOutdatedIfMatch() {
    grantInLegal("boards:update");

    given().header("If-Match", "\"1\"").when().delete(REVIEW).then()
        .statusCode(412);
  }

  @Test
  void answersNotFoundForAKeyTheBoardNeverHad() {
    grantInLegal("boards:update");

    given().when().delete(BINDINGS + "/aprovacao").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void refusesAMalformedKey() {
    grantInLegal("boards:update");

    given().when().delete(BINDINGS + "/Revisao").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void asksForThePermissionToUpdateTheBoard() {
    grantInLegal("boards:read");

    given().when().delete(REVIEW).then().statusCode(403);
  }
}
