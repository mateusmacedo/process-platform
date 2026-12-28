package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.persistence.InMemoryRoles;
import dev.processplatform.access.adapters.out.persistence.InMemoryWorkspaces;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Permission;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-root", roles = "platform-admins")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-root")})
class WorkspacesResourceTest {

  @Inject
  AccessSeeds seeds;

  @BeforeEach
  void knowTheSignedInPersonAtTheProvider() {
    seeds.atTheProvider("sub-root", "Root", "");
  }

  @Inject
  InMemoryRoles roles;

  @Inject
  InMemoryWorkspaces workspaces;

  @AfterEach
  void forgetInjectedFailures() {
    roles.failNextSave(null);
    workspaces.failNextSave(null);
  }

  @Test
  void createsAWorkspaceWithEveryPermissionForThePlatformAdmin() {
    given().contentType(ContentType.JSON).body(Map.of("name", "Jurídico"))
        .when().post("/workspaces").then().statusCode(201)
        .body("id", not(emptyString())).body("name", is("Jurídico"))
        .body("permissions", hasSize(Permission.all().size()));
  }

  @Test
  void refusesABlankWorkspaceNameNamingTheField() {
    given().contentType(ContentType.JSON).body(Map.of("name", " ")).when()
        .post("/workspaces").then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.message", is("Entrada inválida"))
        .body("error.fields.name", contains("name"))
        .body("error.requestId", not(emptyString()));
  }

  @Test
  void refusesAWorkspaceNameLongerThanTheLimit() {
    given().contentType(ContentType.JSON)
        .body(Map.of("name", "x".repeat(81))).when().post("/workspaces")
        .then().statusCode(400).body("error.fields.name", contains("name"));
  }

  @Test
  void refusesAMissingBody() {
    given().contentType(ContentType.JSON).when().post("/workspaces").then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void keepsTheStatusOfAnHttpError() {
    given().contentType(ContentType.TEXT).body("Jurídico").when()
        .post("/workspaces").then().statusCode(415);
  }

  /**
   * WHY: no servidor de eventos simulado da Lambda, que só existe no teste, a
   * resposta grande sai sem {@code Content-Length} e o cliente espera o fim da
   * conexão; com os workspaces da suíte inteira e as 17 permissões de cada um,
   * a lista passa desse tamanho. O {@code Connection: close} encerra a resposta.
   */
  @Test
  void listsEveryWorkspaceForThePlatformAdmin() {
    String name = AccessSeeds.uniqueName("Lista");
    seeds.workspace(name);

    given().header("Connection", "close").when().get("/workspaces").then()
        .statusCode(200)
        .body("items.name", hasItem(name)).body("nextCursor", nullValue());
  }

  @Test
  void showsTheRolesAndMembersOfAWorkspace() {
    String workspace = createWorkspace();
    String person = seeds.person("Bia").value();
    String role = createRole(workspace, "Leitura", "boards:read");
    assign(workspace, person, role).then().statusCode(200);

    given().when().get("/workspaces/" + workspace).then().statusCode(200)
        .body("permissions", hasSize(Permission.all().size()))
        .body("roles.name", containsInAnyOrder("Administrador", "Leitura"))
        .body("members.personId", contains(person))
        .body("members[0].name", is("Bia"))
        .body("members[0].email", is(""))
        .body("members[0].roles", contains(role));
  }

  @Test
  void reportsAMissingWorkspace() {
    given().when().get("/workspaces/" + UUID.randomUUID()).then()
        .statusCode(404).body("error.code", is("not_found"))
        .body("error.message", is("Workspace não encontrado"));
  }

  @Test
  void refusesABlankWorkspaceIdNamingTheParameter() {
    given().urlEncodingEnabled(false).when().get("/workspaces/%20").then()
        .statusCode(400)
        .body("error.fields.name", contains("id"));
  }

  @Test
  void createsARole() {
    String workspace = createWorkspace();

    given().contentType(ContentType.JSON)
        .body(role("Leitura", "boards:read", "tasks:read")).when()
        .post("/workspaces/" + workspace + "/roles").then().statusCode(201)
        .body("id", not(emptyString())).body("name", is("Leitura"))
        .body("permissions", containsInAnyOrder("boards:read", "tasks:read"));
  }

  @Test
  void updatesARole() {
    String workspace = createWorkspace();
    String role = createRole(workspace, "Leitura", "boards:read");

    given().contentType(ContentType.JSON)
        .body(role("Leitura ampla", "boards:read", "tasks:read")).when()
        .put("/workspaces/" + workspace + "/roles/" + role).then()
        .statusCode(200).body("id", is(role))
        .body("name", is("Leitura ampla"))
        .body("permissions", containsInAnyOrder("boards:read", "tasks:read"));
  }

  @Test
  void reportsAMissingRoleOnUpdate() {
    String workspace = createWorkspace();

    given().contentType(ContentType.JSON).body(role("Leitura", "boards:read"))
        .when()
        .put("/workspaces/" + workspace + "/roles/" + UUID.randomUUID())
        .then().statusCode(404)
        .body("error.message", is("Papel não encontrado"));
  }

  @Test
  void refusesAnUnknownPermission() {
    String workspace = createWorkspace();

    given().contentType(ContentType.JSON).body(role("Leitura", "boards:fly"))
        .when().post("/workspaces/" + workspace + "/roles").then()
        .statusCode(400).body("error.code", is("invalid_input"))
        .body("error.message", is("Permissão desconhecida: boards:fly"));
  }

  @Test
  void refusesARoleWithoutPermissions() {
    String workspace = createWorkspace();

    given().contentType(ContentType.JSON).body(role("Leitura")).when()
        .post("/workspaces/" + workspace + "/roles").then().statusCode(400)
        .body("error.fields.name", contains("permissions"));
  }

  @Test
  void refusesABlankPermission() {
    String workspace = createWorkspace();

    given().contentType(ContentType.JSON).body(role("Leitura", " ")).when()
        .post("/workspaces/" + workspace + "/roles").then().statusCode(400)
        .body("error.fields.name", contains("permissions"));
  }

  @Test
  void assignsAMember() {
    String workspace = createWorkspace();
    String person = seeds.person("Caio").value();
    String role = createRole(workspace, "Leitura", "boards:read");

    assign(workspace, person, role).then().statusCode(200)
        .body("personId", is(person)).body("name", is("Caio"))
        .body("roles", contains(role));
  }

  @Test
  void removesAMember() {
    String workspace = createWorkspace();
    String person = seeds.person("Duda").value();
    String role = createRole(workspace, "Leitura", "boards:read");
    assign(workspace, person, role).then().statusCode(200);

    given().when().delete("/workspaces/" + workspace + "/members/" + person)
        .then().statusCode(204);
    given().when().get("/workspaces/" + workspace).then().statusCode(200)
        .body("members", empty());
  }

  @Test
  void showsAMemberOfTheWorkspace() {
    String workspace = createWorkspace();
    String person = seeds.person("Edu", "edu@example.com").value();
    String role = createRole(workspace, "Leitura", "boards:read");
    assign(workspace, person, role).then().statusCode(200);

    given().when().get("/workspaces/" + workspace + "/members/" + person)
        .then().statusCode(200).body("personId", is(person))
        .body("name", is("Edu")).body("email", is("edu@example.com"))
        .body("roles", contains(role));
  }

  @Test
  void reportsWhoDoesNotParticipateAsAMissingMember() {
    String workspace = createWorkspace();
    String person = seeds.person("Fabi").value();

    given().when().get("/workspaces/" + workspace + "/members/" + person)
        .then().statusCode(404).body("error.code", is("not_found"))
        .body("error.message", is("Membro não encontrado"));
  }

  @Test
  void reportsAMissingMemberOnRemoval() {
    String workspace = createWorkspace();

    given().when()
        .delete("/workspaces/" + workspace + "/members/" + UUID.randomUUID())
        .then().statusCode(404)
        .body("error.message", is("Membro não encontrado"));
  }

  @Test
  void reportsAnUnknownPersonOnAssignment() {
    String workspace = createWorkspace();
    String role = createRole(workspace, "Leitura", "boards:read");

    assign(workspace, UUID.randomUUID().toString(), role).then()
        .statusCode(404).body("error.message", is("Pessoa não encontrada"));
  }

  @Test
  void refusesAnUnknownRoleOnAssignment() {
    String workspace = createWorkspace();
    String person = seeds.person("Edu").value();

    assign(workspace, person, "nope").then().statusCode(400)
        .body("error.message", is("Papel desconhecido: nope"));
  }

  @Test
  void reportsAStaleWriteAsAConflict() {
    String workspace = createWorkspace();
    roles.failNextSave(AccessError.conflict("O papel mudou desde a leitura"));

    given().contentType(ContentType.JSON).body(role("Leitura", "boards:read"))
        .when().post("/workspaces/" + workspace + "/roles").then()
        .statusCode(409).body("error.code", is("conflict"))
        .body("error.message", is("O papel mudou desde a leitura"));
  }

  @Test
  void hidesAnUnexpectedFailureBehindAnInternalError() {
    String workspace = createWorkspace();
    roles.failNextSave(new IllegalStateException("tabela access fora do ar"));

    given().header("X-Request-Id", "req-500").contentType(ContentType.JSON)
        .body(role("Leitura", "boards:read")).when()
        .post("/workspaces/" + workspace + "/roles").then().statusCode(500)
        .body("error.code", is("internal"))
        .body("error.message", is("Erro interno"))
        .body("error.requestId", is("req-500"))
        .body(not(containsString("tabela")));
  }

  @Test
  void renamesAWorkspaceAndShowsTheNewName() {
    String workspace = createWorkspace();
    String name = AccessSeeds.uniqueName("Renomeado");

    given().contentType(ContentType.JSON).body(Map.of("name", name)).when()
        .patch("/workspaces/" + workspace).then().statusCode(200)
        .body("id", is(workspace)).body("name", is(name))
        .body("permissions", hasSize(Permission.all().size()));
    given().when().get("/workspaces/" + workspace).then().statusCode(200)
        .body("name", is(name));
  }

  @Test
  void renamesAWorkspaceMoreThanOnce() {
    String workspace = createWorkspace();

    rename(workspace, "Primeiro").then().statusCode(200);
    rename(workspace, "Segundo").then().statusCode(200).body("name",
        is("Segundo"));
  }

  @Test
  void refusesABlankNameOnRenamingNamingTheField() {
    String workspace = createWorkspace();

    rename(workspace, " ").then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.fields.name", contains("name"));
  }

  @Test
  void refusesANameLongerThanTheLimitOnRenaming() {
    String workspace = createWorkspace();

    rename(workspace, "x".repeat(81)).then().statusCode(400)
        .body("error.fields.name", contains("name"));
  }

  @Test
  void refusesAMissingBodyOnRenaming() {
    String workspace = createWorkspace();

    given().contentType(ContentType.JSON).when()
        .patch("/workspaces/" + workspace).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void reportsAnUnknownWorkspaceOnRenamingToThePlatformAdmin() {
    rename(UUID.randomUUID().toString(), "Fantasma").then().statusCode(404)
        .body("error.code", is("not_found"))
        .body("error.message", is("Workspace não encontrado"));
  }

  @Test
  void reportsAStaleRenameAsAConflict() {
    String workspace = createWorkspace();
    workspaces.failNextSave(
        AccessError.conflict("O espaço mudou desde a leitura"));

    rename(workspace, "Atrasado").then().statusCode(409)
        .body("error.code", is("conflict"))
        .body("error.message", is("O espaço mudou desde a leitura"));
  }

  private static String createWorkspace() {
    return given().contentType(ContentType.JSON)
        .body(Map.of("name", AccessSeeds.uniqueName("Workspace"))).when()
        .post("/workspaces").then().statusCode(201).extract().path("id");
  }

  private static String createRole(String workspace, String name,
      String permission) {
    return given().contentType(ContentType.JSON).body(role(name, permission))
        .when().post("/workspaces/" + workspace + "/roles").then()
        .statusCode(201).extract().path("id");
  }

  private static Response rename(String workspace, String name) {
    return given().contentType(ContentType.JSON).body(Map.of("name", name))
        .when().patch("/workspaces/" + workspace);
  }

  private static Response assign(String workspace,
      String person, String role) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("roles", List.of(role))).when()
        .put("/workspaces/" + workspace + "/members/" + person);
  }

  private static Map<String, Object> role(String name, String... permissions) {
    return Map.of("name", name, "permissions", List.of(permissions));
  }
}
