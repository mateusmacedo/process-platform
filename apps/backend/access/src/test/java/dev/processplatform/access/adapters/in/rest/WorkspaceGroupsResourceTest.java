package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashMap;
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
class WorkspaceGroupsResourceTest {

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
    ana = member("Ana");
    log = CapturedLog.of(DirectoryLog.class);
    operation = "req-" + UUID.randomUUID();
  }

  @AfterEach
  void stopCapturing() {
    log.close();
  }

  @Test
  void createsAGroupAndShowsItInTheWorkspaceAndInTheMember() {
    PersonId bia = member("Bia");
    String id = create("position", "Comprador", ana).then().statusCode(201)
        .body("kind", is("position")).body("name", is("Comprador"))
        .body("members", contains(ana.value())).extract().path("id");

    given().when().get(path("")).then().statusCode(200)
        .body("groups.id", contains(id))
        .body("groups[0].kind", is("position"))
        .body("groups[0].name", is("Comprador"))
        .body("groups[0].members", contains(ana.value()))
        .body(groupsOf(ana), contains(id))
        .body(groupsOf(bia), empty());
    given().when().get(path("/members/" + ana.value())).then()
        .statusCode(200).body("groups", hasItem(
            Map.of("kind", "position", "id", id)));
  }

  @Test
  void changesTheNameAndThePeopleOfAGroup() {
    PersonId bia = member("Bia");
    String id = create("group", "Vendas", ana).path("id");

    change(id, "Comercial", ana, bia).then().statusCode(200)
        .body("id", is(id)).body("kind", is("group"))
        .body("name", is("Comercial"))
        .body("members", containsInAnyOrder(ana.value(), bia.value()));
    change(id, "Comercial").then().statusCode(200).body("members", empty());
  }

  @Test
  void refusesTheNameOfAnotherGroupOfTheSameKind() {
    create("unit", "Filial Sul").then().statusCode(201);
    String north = create("unit", "Filial Norte").path("id");

    create("unit", "filial sul").then().statusCode(409).body("error.code",
        is("group_name_taken"));
    change(north, "FILIAL SUL").then().statusCode(409).body("error.code",
        is("group_name_taken"));
    create("group", "Filial Sul").then().statusCode(201);
  }

  @Test
  void deletesAGroupWithPeople() {
    String id = create("group", "Vendas", ana).path("id");

    delete(id).then().statusCode(204).body(emptyOrNullString());

    given().when().get(path("/members/" + ana.value())).then()
        .statusCode(200).body("groups", empty());
    delete(id).then().statusCode(404).body("error.code", is("not_found"));
    change(id, "Vendas").then().statusCode(404);
    create("group", "Vendas").then().statusCode(201);
  }

  @Test
  void refusesWhatTheDirectoryDoesNotAccept() {
    create("organization", "Empresa").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    create("group", " ").then().statusCode(400).body("error.fields.name",
        contains("name"));
    create("group", "Vendas", new PersonId("p-de-fora")).then()
        .statusCode(400).body("error.code", is("invalid_input"));
    given().contentType(ContentType.JSON)
        .body(Map.of("kind", "group", "name", "Vendas")).when()
        .post(path("/groups")).then().statusCode(400)
        .body("error.fields.name", contains("members"));
  }

  @Test
  void takesWhoLeavesTheWorkspaceOutOfTheGroups() {
    PersonId bia = member("Bia");
    String id = create("group", "Vendas", ana, bia).path("id");

    given().header("X-Request-Id", operation).when()
        .delete(path("/members/" + bia.value())).then().statusCode(204);

    given().when().get(path("")).then().statusCode(200)
        .body("groups[0].members", contains(ana.value()));
    assertEquals(List.of("directory_group_changed groupId=" + id
        + " kind=group change=member_removed members=1"),
        log.linesOf(workspace.value(), operation));
  }

  @Test
  void logsEachChangeOfAGroupWithoutThePeople() {
    String id = given().header("X-Request-Id", operation)
        .contentType(ContentType.JSON).body(group("group", "Vendas", ana))
        .when().post(path("/groups")).path("id");
    given().header("X-Request-Id", operation).contentType(ContentType.JSON)
        .body(changes("Comercial")).when().put(path("/groups/" + id)).then()
        .statusCode(200);
    given().header("X-Request-Id", operation).when()
        .delete(path("/groups/" + id)).then().statusCode(204);

    List<String> lines = log.linesOf(workspace.value(), operation);

    String start = "directory_group_changed groupId=" + id + " kind=group";
    assertEquals(List.of(start + " change=created members=1",
        start + " change=updated members=0",
        start + " change=deleted members=0"), lines);
    assertFalse(String.join("\n", lines).contains(ana.value()));
  }

  @Test
  void logsNothingWhenTheChangeIsRefused() {
    given().header("X-Request-Id", operation).contentType(ContentType.JSON)
        .body(group("organization", "Empresa")).when().post(path("/groups"))
        .then().statusCode(400);

    assertEquals(List.of(), log.linesOf(workspace.value(), operation));
  }

  @Test
  @TestSecurity(user = "sub-directory-reader")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-directory-reader")})
  void givesNoPermissionToWhoIsInAGroup() {
    seeds.atTheProvider("sub-directory-reader", "Leitora", "");
    seeds.member(workspace, me(), Permission.BOARDS_READ);
    seeds.group(workspace, "Diretoria", me());

    given().when().get(path("")).then().statusCode(200)
        .body("groups.name", contains("Diretoria"))
        .body("permissions", contains("boards:read"));
    create("group", "Vendas").then().statusCode(403)
        .body("error.message", is(
            "Você não tem a permissão workspace:manage neste espaço"));
  }

  @Test
  @TestSecurity(user = "sub-directory-manager")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-directory-manager")})
  void letsAMemberWithWorkspaceManageKeepTheDirectory() {
    seeds.atTheProvider("sub-directory-manager", "Gestora", "");
    seeds.member(workspace, me(), Permission.WORKSPACE_MANAGE);

    String id = create("group", "Vendas", ana).then().statusCode(201)
        .extract().path("id");
    change(id, "Comercial", ana).then().statusCode(200);
    delete(id).then().statusCode(204);
  }

  private PersonId member(String name) {
    PersonId person = seeds.person(name);
    seeds.member(workspace, person, Permission.BOARDS_READ);
    return person;
  }

  private static PersonId me() {
    return new PersonId(
        given().when().get("/me").then().statusCode(200).extract().path("id"));
  }

  private String path(String rest) {
    return "/workspaces/" + workspace.value() + rest;
  }

  private static String groupsOf(PersonId person) {
    return "members.find { it.personId == '" + person.value()
        + "' }.groups.id";
  }

  private static Map<String, Object> changes(String name,
      PersonId... members) {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("members", List.of(members).stream().map(PersonId::value)
        .toList());
    return body;
  }

  private static Map<String, Object> group(String kind, String name,
      PersonId... members) {
    Map<String, Object> body = changes(name, members);
    body.put("kind", kind);
    return body;
  }

  private Response create(String kind, String name, PersonId... members) {
    return given().contentType(ContentType.JSON)
        .body(group(kind, name, members)).when().post(path("/groups"));
  }

  private Response change(String id, String name, PersonId... members) {
    return given().contentType(ContentType.JSON)
        .body(changes(name, members)).when().put(path("/groups/" + id));
  }

  private Response delete(String id) {
    return given().when().delete(path("/groups/" + id));
  }
}
