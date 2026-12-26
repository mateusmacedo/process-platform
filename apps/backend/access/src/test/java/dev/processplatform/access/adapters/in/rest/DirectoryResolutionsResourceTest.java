package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "machine-test")
@OidcSecurity(claims = {@Claim(key = "client_id", value = "machine-test"),
    @Claim(key = "scope", value = "process-platform-services/processes.read"
        + " process-platform-services/directory.read")})
class DirectoryResolutionsResourceTest {

  @Inject
  AccessSeeds seeds;

  private WorkspaceId workspace;
  private PersonId ana;
  private PersonId bia;
  private String biaEmail;

  @BeforeEach
  void openAWorkspace() {
    workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    biaEmail = AccessSeeds.uniqueName("bia").replace(' ', '-')
        + "@example.com";
    ana = seeds.person("Ana");
    bia = seeds.person("Bia", biaEmail);
    seeds.member(workspace, ana, Permission.BOARDS_READ);
    seeds.member(workspace, bia, Permission.BOARDS_READ);
  }

  @Test
  void findsTheManagerOfTheUnitOfWhoAsked() {
    seeds.group(workspace, GroupKind.UNIT, "Filial Sul", ana, bia);
    seeds.group(workspace, GroupKind.POSITION, "Gestor", bia);

    resolve(workspace, Map.of("kind", "position", "values",
        List.of("gestor"), "sameUnitAs", ana.value())).statusCode(200)
        .body("resolutions[0].kind", is("person"))
        .body("resolutions[0].ids", contains(bia.value()))
        .body("resolutions[0].gap", nullValue());
  }

  @Test
  void answersEachReferenceAndWhatIsMissingInOrder() {
    String sales = seeds.group(workspace, GroupKind.GROUP, "Vendas", ana);

    resolve(workspace, reference("group", "Vendas"),
        reference("person", biaEmail, "p-de-fora"),
        reference("unit", "Filial Norte")).statusCode(200)
        .body("resolutions.kind", contains("group", "person", "unit"))
        .body("resolutions[0].ids", contains(sales))
        .body("resolutions[1].ids", contains(bia.value()))
        .body("resolutions[1].gap", is("unknown_reference"))
        .body("resolutions[2].ids", empty())
        .body("resolutions[2].gap", is("unknown_reference"));
  }

  @Test
  void looksOnlyInTheWorkspaceOfTheRoute() {
    seeds.group(workspace, GroupKind.GROUP, "Vendas", ana);
    WorkspaceId other = seeds.workspace(AccessSeeds.uniqueName("Outra"));

    resolve(other, reference("group", "Vendas"),
        reference("person", ana.value())).statusCode(200)
        .body("resolutions.gap",
            contains("unknown_reference", "unknown_reference"));
    resolve(new WorkspaceId("w-unknown"), reference("group", "Vendas"))
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void refusesWhatIsNotAReference() {
    resolve(workspace, reference("card-assignee", "x")).statusCode(400)
        .body("error.code", is("invalid_input"));
    resolve(workspace, reference("person")).statusCode(400);
    resolve(workspace, reference("person", " ")).statusCode(400);
    resolve(workspace, Map.of("kind", "position", "values",
        List.of("Gestor"), "sameUnitAs", " ")).statusCode(400)
        .body("error.code", is("invalid_input"));
    resolve(workspace).statusCode(400);
  }

  @Test
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "machine-test"),
      @Claim(key = "scope",
          value = "process-platform-services/processes.read")})
  void refusesTheMachineWithoutTheScopeOfTheDirectory() {
    resolve(workspace, reference("person", ana.value())).statusCode(403)
        .body("error.code", is("forbidden"));
  }

  private static Map<String, Object> reference(String kind,
      String... values) {
    return Map.of("kind", kind, "values", List.of(values));
  }

  @SafeVarargs
  private static ValidatableResponse resolve(WorkspaceId workspace,
      Map<String, Object>... references) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("references", List.of(references))).when()
        .post("/workspaces/" + workspace.value() + "/directory-resolutions")
        .then();
  }
}
