package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.persistence.InMemoryRoles;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-root", roles = "platform-admins")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-root")})
class WorkspaceRoleDeletionTest {

  @Inject
  AccessSeeds seeds;

  @BeforeEach
  void knowTheSignedInPersonAtTheProvider() {
    RestAssured.filters(new CurrentRevisions(seeds));
    seeds.atTheProvider("sub-root", "Root", "");
  }

  @Inject
  InMemoryRoles roles;

  @Test
  void deletesARoleNobodyHolds() {
    WorkspaceId workspace = newWorkspace();
    String role = createRole(workspace, "Leitura");

    delete(workspace, role).then().statusCode(204).body(emptyOrNullString());

    assertFalse(hasRole(workspace, role));
  }

  @Test
  void refusesARoleAMemberHolds() {
    WorkspaceId workspace = newWorkspace();
    String role = createRole(workspace, "Leitura");
    String person = seeds.person("Bia").value();
    given().contentType(ContentType.JSON)
        .body(Map.of("roles", List.of(role))).when()
        .put("/workspaces/" + workspace.value() + "/members/" + person).then()
        .statusCode(200);

    delete(workspace, role).then().statusCode(409)
        .body("error.code", is("role_in_use"));

    assertTrue(hasRole(workspace, role));
  }

  @Test
  void refusesTheLastRoleThatManagesRoles() {
    WorkspaceId workspace = newWorkspace();
    String administrator = administratorOf(workspace);

    delete(workspace, administrator).then().statusCode(409)
        .body("error.code", is("last_admin_role"));

    assertTrue(hasRole(workspace, administrator));
  }

  @Test
  void reportsAnUnknownRole() {
    delete(newWorkspace(), UUID.randomUUID().toString()).then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdmin() {
    given().when().delete("/workspaces/" + UUID.randomUUID() + "/roles/"
        + UUID.randomUUID()).then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void refusesABlankRoleIdNamingTheParameter() {
    given().urlEncodingEnabled(false).when()
        .delete("/workspaces/" + newWorkspace().value() + "/roles/%20").then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  @TestSecurity(user = "sub-role-delete-reader")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-role-delete-reader")})
  void refusesAMemberWithoutRolesManage() {
    seeds.atTheProvider("sub-role-delete-reader", "Leitora", "");
    WorkspaceId workspace = newWorkspace();
    String role = createRoleAsPlatformAdmin(workspace, "Leitura");
    seeds.member(workspace, me(), Permission.BOARDS_READ);

    delete(workspace, role).then().statusCode(403)
        .body("error.code", is("forbidden"));

    assertTrue(hasRole(workspace, role));
  }

  // WHY: excluir papel só retira permissão de quem o tem, e o papel em uso é
  // recusado; quem tem roles:manage exclui um papel com permissões que não tem
  // (ADR 0021, escalada de privilégio).
  @Test
  @TestSecurity(user = "sub-role-delete-manager")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-role-delete-manager")})
  void letsAMemberWithRolesManageDeleteARoleWithPermissionsItLacks() {
    seeds.atTheProvider("sub-role-delete-manager", "Gestora", "");
    WorkspaceId workspace = newWorkspace();
    seeds.member(workspace, me(), Permission.ROLES_MANAGE);
    RoleId spare = new RoleId(UUID.randomUUID().toString());
    roles.save(workspace, Role.create(spare, "Reserva",
        Set.of(Permission.WORKSPACE_MANAGE, Permission.BOARDS_DELETE)))
        .await().indefinitely();

    delete(workspace, spare.value()).then().statusCode(204);

    assertFalse(hasRole(workspace, spare.value()));
  }

  private WorkspaceId newWorkspace() {
    return seeds.workspace(AccessSeeds.uniqueName("Equipe"));
  }

  private static PersonId me() {
    return new PersonId(given().when().get("/me").then().statusCode(200)
        .extract().path("id"));
  }

  private String createRole(WorkspaceId workspace, String name) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("name", name, "permissions", List.of("boards:read")))
        .when().post("/workspaces/" + workspace.value() + "/roles").then()
        .statusCode(201).extract().path("id");
  }

  private String createRoleAsPlatformAdmin(WorkspaceId workspace,
      String name) {
    RoleId id = new RoleId(UUID.randomUUID().toString());
    roles.save(workspace,
        Role.create(id, name, Set.of(Permission.BOARDS_READ))).await()
        .indefinitely();
    return id.value();
  }

  private String administratorOf(WorkspaceId workspace) {
    return roles.in(workspace).await().indefinitely().stream()
        .filter(role -> role.name().equals(Role.ADMINISTRATOR_NAME))
        .findFirst().orElseThrow().id().value();
  }

  private boolean hasRole(WorkspaceId workspace, String role) {
    return roles.in(workspace).await().indefinitely().stream()
        .anyMatch(found -> found.id().value().equals(role));
  }

  private static Response delete(WorkspaceId workspace, String role) {
    return given().when()
        .delete("/workspaces/" + workspace.value() + "/roles/" + role);
  }
}
