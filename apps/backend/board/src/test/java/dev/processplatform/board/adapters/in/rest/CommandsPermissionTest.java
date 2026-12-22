package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;

/**
 * WHY: a permissão do caso de uso vem antes do recibo da chave (ADR 0033), para
 * quem a perdeu não receber de novo a resposta guardada. A varredura usa a
 * tabela da {@link PermissionMatrixTest} e exige a recusa sem leitura do
 * recibo: a rota que repassasse ao {@link Commands} a constante de outro caso
 * de uso passaria pela barreira com a permissão que a matriz deixa e leria o
 * recibo.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CommandsPermissionTest {

  private static final String OWN_WORKSPACE = "w-commands";
  private static final String BOARDS = "/v1/workspaces/" + OWN_WORKSPACE
      + "/boards";
  private static final String PURCHASES = "{\"name\":\"Compras\"}";

  @InjectMock
  @RestClient
  AccessClient access;

  @InjectSpy
  InMemoryReceipts receipts;

  @BeforeEach
  void forgetReceipts() {
    receipts.clear();
  }

  static Stream<String> commands() {
    return PermissionMatrixTest.MATRIX.stream()
        .filter(route -> !"GET".equals(route.method()))
        .map(PermissionMatrixTest.Route::operation);
  }

  @Test
  void refusesTheSameKeyToWhoLostThePermission() {
    grant(OWN_WORKSPACE, Set.of("boards:create"));
    createPurchases().then().statusCode(201);

    grant(OWN_WORKSPACE, Set.of("boards:read"));
    createPurchases().then().statusCode(403)
        .body("error.code", is("forbidden"));

    grant(OWN_WORKSPACE, Set.of("boards:create"));
    createPurchases().then().statusCode(201).body("name", is("Compras"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("commands")
  void refusesBeforeReadingTheReceipt(String operation) {
    PermissionMatrixTest.Route route = routeOf(operation);
    for (Set<String> granted : route
        .refusedGrants(PermissionMatrixTest.CATALOG)) {
      grant(PermissionMatrixTest.WORKSPACE, granted);
      clearInvocations(receipts);

      Response response = route.call();

      assertEquals(route.refusedWith(), response.statusCode(),
          () -> operation + " granted " + granted + " answered "
              + response.asString());
      verify(receipts, never()).find(any(), any(), any());
    }
  }

  private void grant(String workspace, Set<String> permissions) {
    AccessClient.Me person = new AccessClient.Me("p-commands",
        List.of(new AccessClient.JoinedWorkspace(workspace,
            List.copyOf(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(person));
  }

  private static Response createPurchases() {
    return given().header(FreshKeys.HEADER, "k-purchases")
        .contentType(ContentType.JSON).body(PURCHASES).when().post(BOARDS);
  }

  private static PermissionMatrixTest.Route routeOf(String operation) {
    return PermissionMatrixTest.MATRIX.stream()
        .filter(route -> route.operation().equals(operation)).findFirst()
        .orElseThrow();
  }
}
