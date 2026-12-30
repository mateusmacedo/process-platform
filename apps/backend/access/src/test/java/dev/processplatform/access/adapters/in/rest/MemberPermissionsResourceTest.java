package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import jakarta.inject.Inject;

import org.jose4j.jwt.JwtClaims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.adapters.out.persistence.InMemoryWorkspaces;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.ValidatableResponse;

/**
 * As permissões de uma pessoa num espaço, lidas por quem responde um pedido em
 * nome dela, sem token da pessoa.
 */
@QuarkusTest
@TestProfile(OtherClaimPathProfile.class)
class MemberPermissionsResourceTest {

  private static final String SCOPE = "process-platform-services/permissions.read";

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryWorkspaces workspaces;

  @Inject
  InMemoryIdentityAdministration identities;

  @BeforeEach
  @AfterEach
  void resetTheProvider() {
    seeds.reset();
  }

  @Test
  void answersEveryPermissionToAnAdministratorWhoIsNotAMember() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    seeds.platformAdmin(person);

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(200).body("permissions", contains(everyCode()));
  }

  @Test
  void answersAMemberWithoutAskingTheProvider() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    seeds.member(workspace, person, Permission.SUGGESTIONS_READ);
    identities.failing(true);

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(200).body("permissions", contains("suggestions:read"));
  }

  @Test
  void answersNothingToSomeoneRemovedFromTheGroup() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    seeds.platformAdmin(person);
    identities.removeFromPlatformGroup(identities.group().iterator().next())
        .await().indefinitely();

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(200).body("permissions", empty());
  }

  @Test
  void answersUnavailableWhenTheProviderIsDownForSomeoneWhoIsNotAMember() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    identities.failing(true);

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(503).body("error.code", is("identity_unavailable"));
  }

  private static String[] everyCode() {
    return Permission.all().stream().map(Permission::code).sorted()
        .toArray(String[]::new);
  }

  @Test
  void answersOnlyThePermissionsOfAMember() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    seeds.member(workspace, person, Permission.SUGGESTIONS_READ);

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(200).body("$", aMapWithSize(1))
        .body("$", hasKey("permissions"))
        .body("permissions", contains("suggestions:read"));
  }

  @Test
  void answersNothingForSomeoneWhoIsNotAMember() {
    permissionsOf(workspace().value(), person().value(), machine(SCOPE))
        .statusCode(200).body("permissions", empty());
    permissionsOf(workspace().value(), "p-unknown", machine(SCOPE))
        .statusCode(200).body("permissions", empty());
  }

  @Test
  void answersNothingForADeactivatedPerson() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    seeds.member(workspace, person, Permission.SUGGESTIONS_READ);
    seeds.markInactive(person);

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(200).body("permissions", empty());
  }

  @Test
  void answersNotFoundForADeletedWorkspace() {
    WorkspaceId workspace = workspace();
    PersonId person = person();
    seeds.member(workspace, person, Permission.SUGGESTIONS_READ);
    Workspace current = workspaces.find(workspace).await().indefinitely();
    workspaces.save(new Workspace(current.id(), current.name(),
        current.version(), true)).await().indefinitely();

    permissionsOf(workspace.value(), person.value(), machine(SCOPE))
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void refusesAMachineWithAnotherScopeAndCountsTheRefusal() {
    String workspace = workspace().value();
    String person = person().value();

    try (MeasureLines measures = MeasureLines.capture()) {
      permissionsOf(workspace, person,
          machine("process-platform-services/directory.read")).statusCode(403)
          .body("error.code", is("forbidden"));
      permissionsOf(workspace, person,
          machine("process-platform-services/workspaces.status"))
          .statusCode(403);

      assertEquals(2, measures.of("RequestRefusals").size());
    }
  }

  @Test
  void refusesThePersonToken() {
    permissionsOf(workspace().value(), person().value(),
        FakeIdentityProvider.validClaims(List.of("platform-admins")))
        .statusCode(401);
  }

  private WorkspaceId workspace() {
    return seeds.workspace(AccessSeeds.uniqueName("Equipe"));
  }

  private PersonId person() {
    return seeds.person(AccessSeeds.uniqueName("Pessoa"));
  }

  private static JwtClaims machine(String scope) {
    JwtClaims claims = FakeIdentityProvider.validClaims(List.of());
    claims.setSubject(FakeIdentityProvider.MACHINE_CLIENT_ID);
    claims.setClaim("azp", FakeIdentityProvider.MACHINE_CLIENT_ID);
    claims.setClaim("scope", scope);
    return claims;
  }

  private static ValidatableResponse permissionsOf(String workspace,
      String person, JwtClaims claims) {
    return given().auth().oauth2(FakeIdentityProvider.sign(claims)).when()
        .get("/workspaces/" + workspace + "/members/" + person
            + "/permissions")
        .then();
  }
}
