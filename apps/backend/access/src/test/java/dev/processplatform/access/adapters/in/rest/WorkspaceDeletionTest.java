package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.persistence.InMemoryWorkspaces;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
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
class WorkspaceDeletionTest {

  @Inject
  AccessSeeds seeds;

  @BeforeEach
  void knowTheSignedInPersonAtTheProvider() {
    RestAssured.filters(new CurrentRevisions(seeds));
    seeds.atTheProvider("sub-root", "Root", "");
  }

  @Inject
  InMemoryWorkspaces workspaces;

  @AfterEach
  void forgetInjectedFailures() {
    workspaces.failNextSave(null);
  }

  @Test
  void deletesAnEmptyWorkspaceAndItDisappearsFromEveryRead() {
    String workspace = createWorkspace();

    delete(workspace).then().statusCode(204).body(emptyOrNullString());

    given().when().get("/workspaces/" + workspace).then().statusCode(404)
        .body("error.code", is("not_found"));
    given().header("Connection", "close").when().get("/workspaces").then()
        .statusCode(200).body("items.id", not(hasItem(workspace)));
    given().when().get("/me").then().statusCode(200)
        .body("workspaces.id", not(hasItem(workspace)));
  }

  @Test
  void deletesAWorkspaceWithRolesAndMembersAndClosesTheirRoutes() {
    String workspace = createWorkspace();
    String person = seeds.person("Bia").value();
    String role = given().contentType(ContentType.JSON)
        .body(Map.of("name", "Leitura", "permissions",
            List.of("boards:read")))
        .when().post("/workspaces/" + workspace + "/roles").then()
        .statusCode(201).extract().path("id");
    given().contentType(ContentType.JSON)
        .body(Map.of("roles", List.of(role))).when()
        .put("/workspaces/" + workspace + "/members/" + person).then()
        .statusCode(200);

    delete(workspace).then().statusCode(204);

    given().when().get("/workspaces/" + workspace + "/members/" + person)
        .then().statusCode(404).body("error.code", is("not_found"));
    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Outro", "permissions", List.of("boards:read")))
        .when().post("/workspaces/" + workspace + "/roles").then()
        .statusCode(404);
    given().contentType(ContentType.JSON)
        .body(Map.of("roles", List.of(role))).when()
        .put("/workspaces/" + workspace + "/members/" + person).then()
        .statusCode(404);
    given().when().delete("/workspaces/" + workspace + "/members/" + person)
        .then().statusCode(404);
    given().contentType(ContentType.JSON).body(Map.of("name", "Novo")).when()
        .patch("/workspaces/" + workspace).then().statusCode(404);
  }

  @Test
  void recordsWhoDeletedAndTheRequestAsTheCorrelationOfTheFact() {
    String workspace = createWorkspace();
    String root = given().when().get("/me").then().statusCode(200).extract()
        .path("id");

    given().header("X-Request-Id", "req-delete-" + workspace).when()
        .delete("/workspaces/" + workspace).then().statusCode(204);

    WorkspaceDeleted fact = factOf(workspace);
    assertEquals(root, fact.deletedBy().value());
    assertEquals("req-delete-" + workspace, fact.correlationId());
  }

  @Test
  void recordsNoFactWhenTheDeletionIsRefused() {
    String workspace = createWorkspace();
    workspaces.failNextSave(
        AccessError.conflict("O espaço mudou desde a leitura"));

    delete(workspace).then().statusCode(409);

    assertTrue(workspaces.deletions().stream().noneMatch(
        fact -> fact.workspace().value().equals(workspace)));
  }

  @Test
  void reportsAWorkspaceThatWasAlreadyDeletedAsMissing() {
    String workspace = createWorkspace();
    delete(workspace).then().statusCode(204);

    delete(workspace).then().statusCode(404)
        .body("error.code", is("not_found"))
        .body("error.message", is("Workspace não encontrado"));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdmin() {
    delete(UUID.randomUUID().toString()).then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void reportsAStaleDeletionAsAConflict() {
    String workspace = createWorkspace();
    workspaces.failNextSave(
        AccessError.conflict("O espaço mudou desde a leitura"));

    delete(workspace).then().statusCode(409)
        .body("error.code", is("conflict"));
    given().when().get("/workspaces/" + workspace).then().statusCode(200);
  }

  @Test
  void refusesABlankWorkspaceIdNamingTheParameter() {
    given().urlEncodingEnabled(false).when().delete("/workspaces/%20").then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  @TestSecurity(user = "sub-delete-manager")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-delete-manager")})
  void letsAMemberWhoManagesTheWorkspaceDeleteItAndLoseItEverywhere() {
    seeds.atTheProvider("sub-delete-manager", "Gestor", "");
    String hugo = given().when().get("/me").then().statusCode(200).extract()
        .path("id");
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, new PersonId(hugo), Permission.WORKSPACE_MANAGE);
    given().when().get("/me").then().body("workspaces.id",
        hasItem(workspace.value()));

    delete(workspace.value()).then().statusCode(204);

    given().when().get("/me").then().statusCode(200).body("workspaces.id",
        not(hasItem(workspace.value())));
    given().when().get("/workspaces/" + workspace.value()).then()
        .statusCode(404);
    given().when().get("/workspaces").then().statusCode(200)
        .body("items.id", not(hasItem(workspace.value())));
  }

  private static String createWorkspace() {
    return given().contentType(ContentType.JSON)
        .body(Map.of("name", AccessSeeds.uniqueName("Workspace"))).when()
        .post("/workspaces").then().statusCode(201).extract().path("id");
  }

  private WorkspaceDeleted factOf(String workspace) {
    return workspaces.deletions().stream()
        .filter(fact -> fact.workspace().value().equals(workspace))
        .findFirst().orElseThrow();
  }

  private static Response delete(String workspace) {
    return given().when().delete("/workspaces/" + workspace);
  }
}
