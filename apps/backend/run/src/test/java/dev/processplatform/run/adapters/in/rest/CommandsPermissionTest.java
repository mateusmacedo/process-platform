package dev.processplatform.run.adapters.in.rest;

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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.run.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.run.adapters.out.rest.AccessClient;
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
class CommandsPermissionTest extends ResourceTestBase {

  private static final String PAUSES = RUNS + "/r-1/pauses";

  @InjectSpy
  InMemoryReceipts spiedReceipts;

  static Stream<String> commands() {
    return PermissionMatrixTest.MATRIX.stream()
        .filter(route -> !"GET".equals(route.method()))
        .map(PermissionMatrixTest.Route::operation);
  }

  @Test
  void refusesTheSameKeyToWhoLostThePermission() {
    store("r-1", "c-1", 0);
    pause().then().statusCode(202);

    grant(List.of("executions:read"));
    pause().then().statusCode(403).body("error.code", is("forbidden"));

    grant(ALL);
    pause().then().statusCode(202).body("runId", is("r-1"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("commands")
  void refusesBeforeReadingTheReceipt(String operation) {
    PermissionMatrixTest.Route route = routeOf(operation);
    for (Set<String> granted : route
        .refusedGrants(PermissionMatrixTest.CATALOG)) {
      grantInTheMatrix(granted);
      clearInvocations(spiedReceipts);

      Response response = route.call();

      assertEquals(route.refusedWith(), response.statusCode(),
          () -> operation + " granted " + granted + " answered "
              + response.asString());
      verify(spiedReceipts, never()).find(any(), any(), any(), any());
    }
  }

  private void grantInTheMatrix(Set<String> permissions) {
    AccessClient.Me person = new AccessClient.Me("p-commands",
        List.of(new AccessClient.JoinedWorkspace(
            PermissionMatrixTest.WORKSPACE, List.copyOf(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(person));
  }

  private static Response pause() {
    return given().header("Idempotency-Key", "k-pause")
        .contentType(ContentType.JSON).body("{}").when().post(PAUSES);
  }

  private static PermissionMatrixTest.Route routeOf(String operation) {
    return PermissionMatrixTest.MATRIX.stream()
        .filter(route -> route.operation().equals(operation)).findFirst()
        .orElseThrow();
  }
}
