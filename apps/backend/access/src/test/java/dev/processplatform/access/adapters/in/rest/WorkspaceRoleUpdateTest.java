package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.persistence.InMemoryRoles;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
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
class WorkspaceRoleUpdateTest {

  private static final List<String> ALL_PERMISSIONS = Permission.all().stream()
      .map(Permission::code).toList();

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
  void refusesToTakeRolesManageFromTheLastRoleThatHasIt() {
    WorkspaceId workspace = newWorkspace();
    Role administrator = administratorOf(workspace);

    update(workspace, administrator, "Administrador", "boards:read").then()
        .statusCode(409).body("error.code", is("last_admin_role"));

    assertEquals(administrator, administratorOf(workspace));
  }

  @Test
  void renamesTheLastRoleThatHasRolesManageKeepingThePermission() {
    WorkspaceId workspace = newWorkspace();
    Role administrator = administratorOf(workspace);

    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Dono", "permissions", ALL_PERMISSIONS)).when()
        .put(roleUrl(workspace, administrator)).then().statusCode(200)
        .body("name", is("Dono"))
        .body("permissions",
            containsInAnyOrder(ALL_PERMISSIONS.toArray(String[]::new)));
  }

  @Test
  void takesRolesManageFromARoleWhileAnotherOneKeepsIt() {
    WorkspaceId workspace = newWorkspace();
    Role administrator = administratorOf(workspace);
    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Gestão", "permissions",
            List.of("roles:manage", "boards:read")))
        .when().post("/workspaces/" + workspace.value() + "/roles").then()
        .statusCode(201);

    update(workspace, administrator, "Administrador", "boards:read").then()
        .statusCode(200).body("permissions", containsInAnyOrder("boards:read"));
  }

  private WorkspaceId newWorkspace() {
    return seeds.workspace(AccessSeeds.uniqueName("Equipe"));
  }

  private Role administratorOf(WorkspaceId workspace) {
    return roles.in(workspace).await().indefinitely().stream()
        .filter(role -> role.name().equals(Role.ADMINISTRATOR_NAME))
        .findFirst().orElseThrow();
  }

  private static Response update(WorkspaceId workspace, Role role, String name,
      String... permissions) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("name", name, "permissions", List.of(permissions)))
        .when().put(roleUrl(workspace, role));
  }

  private static String roleUrl(WorkspaceId workspace, Role role) {
    return "/workspaces/" + workspace.value() + "/roles/" + role.id().value();
  }
}
