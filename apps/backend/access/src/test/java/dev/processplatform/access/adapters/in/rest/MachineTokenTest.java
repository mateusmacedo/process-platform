package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.List;
import java.util.Map;

import org.jose4j.jwt.JwtClaims;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;

/** O token de máquina e o da pessoa, cada um só nas rotas dele. */
@QuarkusTest
@TestProfile(OtherClaimPathProfile.class)
class MachineTokenTest {

  private static final String DIRECTORY_SCOPE = "process-platform-services/directory.read";

  @Inject
  AccessSeeds seeds;

  @Test
  void letsTheMachineReadTheDirectoryWithoutAProfile() {
    resolveWith(machineClaims(DIRECTORY_SCOPE)).statusCode(200)
        .body("resolutions[0].gap", is("unknown_reference"));
  }

  @Test
  void refusesTheMachineWithoutTheScope() {
    resolveWith(machineClaims("process-platform-services/processes.read"))
        .statusCode(403).body("error.code", is("forbidden"));
    JwtClaims withoutScope = machineClaims(DIRECTORY_SCOPE);
    withoutScope.unsetClaim("scope");
    resolveWith(withoutScope).statusCode(403);
  }

  @Test
  void refusesThePersonInTheRouteOfTheMachine() {
    resolveWith(FakeIdentityProvider.validClaims(List.of("platform-admins")))
        .statusCode(401);
  }

  @Test
  void refusesTheMachineInTheRoutesOfThePerson() {
    String token = FakeIdentityProvider.sign(machineClaims(DIRECTORY_SCOPE));

    given().auth().oauth2(token).when().get("/me").then().statusCode(401);
    given().auth().oauth2(token).when().get("/workspaces/w-1").then()
        .statusCode(401);
  }

  @Test
  void refusesAnotherTokenUseAndAnotherIssuer() {
    JwtClaims id = machineClaims(DIRECTORY_SCOPE);
    id.setClaim("typ", "ID");
    resolveWith(id).statusCode(401);
    JwtClaims other = machineClaims(DIRECTORY_SCOPE);
    other.setIssuer("https://other.test/realm");
    resolveWith(other).statusCode(401);
  }

  private static JwtClaims machineClaims(String scope) {
    JwtClaims claims = FakeIdentityProvider.validClaims(List.of());
    claims.setSubject(FakeIdentityProvider.MACHINE_CLIENT_ID);
    claims.setClaim("azp", FakeIdentityProvider.MACHINE_CLIENT_ID);
    claims.setClaim("scope", scope);
    return claims;
  }

  private ValidatableResponse resolveWith(JwtClaims claims) {
    String workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"))
        .value();
    return given().auth().oauth2(FakeIdentityProvider.sign(claims))
        .contentType(ContentType.JSON)
        .body(Map.of("references",
            List.of(Map.of("kind", "group", "values", List.of("Vendas")))))
        .when().post("/workspaces/" + workspace + "/directory-resolutions")
        .then();
  }
}
