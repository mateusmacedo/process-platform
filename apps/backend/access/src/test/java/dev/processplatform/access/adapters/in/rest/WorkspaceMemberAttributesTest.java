package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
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
class WorkspaceMemberAttributesTest {

  @Inject
  AccessSeeds seeds;

  private WorkspaceId workspace;
  private PersonId ana;
  private CapturedLog log;
  private String operation;

  @BeforeEach
  void openAWorkspace() {
    RestAssured.filters(new CurrentRevisions(seeds));
    seeds.atTheProvider("sub-root", "Root", "");
    workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    ana = seeds.person("Ana");
    seeds.member(workspace, ana, Permission.BOARDS_READ);
    log = CapturedLog.of(DirectoryLog.class);
    operation = "req-" + UUID.randomUUID();
  }

  @AfterEach
  void stopCapturing() {
    log.close();
  }

  @Test
  void startsWithoutAttributes() {
    given().when().get(member(ana)).then().statusCode(200)
        .body("attributes", is(Map.of()));
  }

  @Test
  void replacesTheAttributesOfAMemberAndShowsThem() {
    change(ana, Map.of("regiao", "Sul", "filial", "Curitiba")).then()
        .statusCode(200).body("personId", is(ana.value()));

    change(ana, Map.of("regiao", "Norte")).then().statusCode(200)
        .body("attributes", is(Map.of("regiao", "Norte")));

    given().when().get(member(ana)).then().statusCode(200)
        .body("attributes", is(Map.of("regiao", "Norte")));
    given().when().get("/workspaces/" + workspace.value()).then()
        .statusCode(200).body("members.attributes",
            contains(Map.of("regiao", "Norte")));
  }

  @Test
  void keepsTheAttributesWhenTheRolesChange() {
    change(ana, Map.of("regiao", "Sul")).then().statusCode(200);
    String role = seeds.role(workspace, Permission.TASKS_READ).value();

    given().contentType(ContentType.JSON)
        .body(Map.of("roles", List.of(role))).when().put(member(ana)).then()
        .statusCode(200).body("roles", contains(role))
        .body("attributes", is(Map.of("regiao", "Sul")));
  }

  @Test
  void refusesAnAttributeOutOfTheFormatWithoutRepeatingItsValue() {
    change(ana, Map.of("Região", "Sul")).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    change(ana, Map.of("regiao", "segredo".repeat(40))).then()
        .statusCode(400).body("error.message", containsString("regiao"))
        .body("error.message", not(containsString("segredo")));
    given().contentType(ContentType.JSON).body("{}").when()
        .put(member(ana) + "/attributes").then().statusCode(400)
        .body("error.fields.name", contains("attributes"));
  }

  @Test
  void reportsWhoIsNotAMember() {
    change(seeds.person("Caio"), Map.of()).then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void logsTheKeysThatChangedWithoutThePersonNorTheValues() {
    change(ana, Map.of("regiao", "Sul", "filial", "Curitiba"));

    given().header("X-Request-Id", operation).contentType(ContentType.JSON)
        .body(Map.of("attributes", Map.of("regiao", "Norte", "turno", "1")))
        .when().put(member(ana) + "/attributes").then().statusCode(200);

    assertEquals(
        List.of("directory_member_attributes_changed"
            + " attributes=[filial, regiao, turno]"),
        log.linesOf(workspace.value(), operation));
  }

  @Test
  @TestSecurity(user = "sub-attributes-manager")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-attributes-manager")})
  void refusesWhoManagesOnlyTheMembers() {
    seeds.atTheProvider("sub-attributes-manager", "Gestora", "");
    PersonId me = new PersonId(given().when().get("/me").then()
        .statusCode(200).extract().path("id"));
    seeds.member(workspace, me, Permission.MEMBERS_MANAGE);

    change(ana, Map.of("regiao", "Sul")).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  private String member(PersonId person) {
    return "/workspaces/" + workspace.value() + "/members/" + person.value();
  }

  private Response change(PersonId person, Map<String, String> attributes) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("attributes", attributes)).when()
        .put(member(person) + "/attributes");
  }
}
