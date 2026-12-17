package dev.playground.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import dev.playground.access.core.domain.model.Permission;
import dev.playground.access.core.domain.model.PersonId;
import dev.playground.access.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.quarkus.test.security.oidc.UserInfo;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@QuarkusTest
class WorkspaceMembersTest {

  @Inject
  AccessSeeds seeds;

  @Test
  void rejectsRequestsWithoutAToken() {
    given().when().get("/workspaces").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-bia")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-bia")},
      userinfo = @UserInfo(key = "name", value = "Bia"))
  void forbidsCreatingAWorkspaceToWhoDoesNotAdministerThePlatform() {
    given().contentType(ContentType.JSON).body(Map.of("name", "Jurídico"))
        .when().post("/workspaces").then().statusCode(403)
        .body("error.code", is("forbidden")).body("error.message",
            is("Só quem administra a plataforma pode fazer isso"));
  }

  @Test
  @TestSecurity(user = "sub-caio")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-caio")},
      userinfo = @UserInfo(key = "name", value = "Caio"))
  void forbidsViewingAWorkspaceToANonMember() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Alheio"));

    given().when().get("/workspaces/" + workspace.value()).then()
        .statusCode(403).body("error.code", is("forbidden"))
        .body("error.message", is("Você não participa deste espaço"));
  }

  @Test
  @TestSecurity(user = "sub-caio")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-caio")},
      userinfo = @UserInfo(key = "name", value = "Caio"))
  void forbidsAnUnknownWorkspaceAsItForbidsOneThePersonDoesNotJoin() {
    given().when().get("/workspaces/" + UUID.randomUUID()).then()
        .statusCode(403).body("error.code", is("forbidden"))
        .body("error.message", is("Você não participa deste espaço"));
  }

  @Test
  @TestSecurity(user = "sub-duda")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-duda")},
      userinfo = @UserInfo(key = "name", value = "Duda"))
  void listsOnlyTheWorkspacesWhereThePersonIsAMember() {
    String mine = AccessSeeds.uniqueName("Meu");
    String other = AccessSeeds.uniqueName("Alheio");
    seeds.member(seeds.workspace(mine), me(), Permission.BOARDS_READ);
    seeds.workspace(other);

    given().when().get("/workspaces").then().statusCode(200)
        .body("items.name", hasItem(mine))
        .body("items.name", not(hasItem(other)))
        .body("items.find { it.name == '" + mine + "' }.permissions",
            contains("boards:read"))
        .body("nextCursor", nullValue());
  }

  @Test
  @TestSecurity(user = "sub-duda")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-duda")},
      userinfo = @UserInfo(key = "name", value = "Duda"))
  void refusesACursorFromWhoDoesNotAdministerThePlatform() {
    given().queryParam("cursor", "MjA").when().get("/workspaces").then()
        .statusCode(400).body("error.code", is("invalid_input"))
        .body("error.message", is("Cursor da lista de espaços inválido"));
  }

  @Test
  @TestSecurity(user = "sub-edu")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-edu")},
      userinfo = @UserInfo(key = "name", value = "Edu"))
  void showsTheWorkspaceToAMemberWithTheirPermissions() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.BOARDS_READ);

    given().when().get("/workspaces/" + workspace.value()).then()
        .statusCode(200).body("permissions", contains("boards:read"));
  }

  @Test
  @TestSecurity(user = "sub-fabi")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-fabi")},
      userinfo = @UserInfo(key = "name", value = "Fabi"))
  void forbidsManagingRolesWithoutThePermission() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.BOARDS_READ);

    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Leitura", "permissions", List.of("boards:read")))
        .when().post("/workspaces/" + workspace.value() + "/roles").then()
        .statusCode(403).body("error.message",
            is("Você não tem a permissão roles:manage neste espaço"));
  }

  @Test
  @TestSecurity(user = "sub-gabi")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-gabi")},
      userinfo = @UserInfo(key = "name", value = "Gabi"))
  void forbidsRenamingAWorkspaceWithoutThePermission() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.ROLES_MANAGE);

    given().contentType(ContentType.JSON).body(Map.of("name", "Outro nome"))
        .when().patch("/workspaces/" + workspace.value()).then()
        .statusCode(403).body("error.code", is("forbidden")).body(
            "error.message",
            is("Você não tem a permissão workspace:manage neste espaço"));
  }

  @Test
  @TestSecurity(user = "sub-hugo")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-hugo")},
      userinfo = @UserInfo(key = "name", value = "Hugo"))
  void letsTheMemberWithWorkspaceManageRenameTheWorkspace() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.WORKSPACE_MANAGE);
    String name = AccessSeeds.uniqueName("Novo nome");

    given().contentType(ContentType.JSON).body(Map.of("name", name)).when()
        .patch("/workspaces/" + workspace.value()).then().statusCode(200)
        .body("name", is(name))
        .body("permissions", contains("workspace:manage"));
  }

  @Test
  @TestSecurity(user = "sub-iara")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-iara")},
      userinfo = @UserInfo(key = "name", value = "Iara"))
  void forbidsRenamingAnUnknownWorkspaceAsItForbidsOneThePersonDoesNotJoin() {
    given().contentType(ContentType.JSON).body(Map.of("name", "Outro nome"))
        .when().patch("/workspaces/" + UUID.randomUUID()).then()
        .statusCode(403).body("error.message",
            is("Você não participa deste espaço"));
  }

  private static PersonId me() {
    return new PersonId(
        given().when().get("/me").then().statusCode(200).extract().path("id"));
  }
}
