package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import jakarta.inject.Inject;

import org.jose4j.jwt.JwtClaims;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.persistence.InMemoryWorkspaces;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.ValidatableResponse;

@QuarkusTest
@TestProfile(OtherClaimPathProfile.class)
class WorkspaceStatusResourceTest {

  private static final String STATUS_SCOPE = "process-platform-services/workspaces.status";

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryWorkspaces workspaces;

  @Test
  void answersNoContentForAnActiveWorkspace() {
    statusOf(activeWorkspace(), machineClaims(STATUS_SCOPE)).statusCode(204)
        .body(emptyOrNullString());
  }

  @Test
  void answersNotFoundForADeletedWorkspace() {
    String workspace = activeWorkspace();
    Workspace current = workspaces.find(new WorkspaceId(workspace)).await()
        .indefinitely();
    workspaces.save(new Workspace(current.id(), current.name(),
        current.version(), true)).await().indefinitely();

    statusOf(workspace, machineClaims(STATUS_SCOPE)).statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void answersNotFoundForAWorkspaceThatNeverExisted() {
    statusOf("w-unknown", machineClaims(STATUS_SCOPE)).statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void refusesTheMachineWithoutTheStatusScopeAndCountsTheRefusal() {
    String workspace = activeWorkspace();

    try (MeasureLines measures = MeasureLines.capture()) {
      statusOf(workspace,
          machineClaims("process-platform-services/directory.read"))
          .statusCode(403).body("error.code", is("forbidden"));

      assertEquals(1, measures.of("RequestRefusals").size());
      String measure = measures.of("RequestRefusals").getFirst();
      assertTrue(measure.contains("\"route\":\"/workspaces/{id}/status\""),
          measure);
    }
  }

  @Test
  void refusesThePersonToken() {
    statusOf(activeWorkspace(),
        FakeIdentityProvider.validClaims(List.of("platform-admins")))
        .statusCode(401);
  }

  private String activeWorkspace() {
    return seeds.workspace(AccessSeeds.uniqueName("Equipe")).value();
  }

  private static JwtClaims machineClaims(String scope) {
    JwtClaims claims = FakeIdentityProvider.validClaims(List.of());
    claims.setSubject(FakeIdentityProvider.MACHINE_CLIENT_ID);
    claims.setClaim("azp", FakeIdentityProvider.MACHINE_CLIENT_ID);
    claims.setClaim("scope", scope);
    return claims;
  }

  private static ValidatableResponse statusOf(String workspace,
      JwtClaims claims) {
    return given().auth().oauth2(FakeIdentityProvider.sign(claims)).when()
        .get("/workspaces/" + workspace + "/status").then();
  }
}
