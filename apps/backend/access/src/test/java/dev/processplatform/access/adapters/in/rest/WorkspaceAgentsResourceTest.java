package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import dev.processplatform.tracing.fixtures.MeasureLines;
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
class WorkspaceAgentsResourceTest {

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
    workspace = seeds.workspace(AccessSeeds.uniqueName("Agentes"));
    ana = member("Ana");
    log = CapturedLog.of(DirectoryLog.class);
    operation = "req-" + UUID.randomUUID();
  }

  @AfterEach
  void stopCapturing() {
    log.close();
  }

  @Test
  void publishesTheProfilesWithoutTheInstructionsToTheModel() {
    given().when().get("/agent-profiles").then().statusCode(200)
        .body("items[0].name", is("purpose-triage"))
        .body("items[0].version", is(1))
        .body("items[0].capability", is("extraction"))
        .body("items[0].reads.id", contains("justification"))
        .body("items[0].writes.id", contains("purpose", "evidence"))
        .body("items[0].writes[1].quotedFrom", is("justification"))
        .body("items[0].writes[0]", not(hasKey("quotedFrom")))
        .body("items[0].actions",
            contains("contribute", "request_review", "complete"))
        .body("items[0]", not(hasKey("instructions")))
        .body("items[0]", not(hasKey("returnReasons")));
  }

  @Test
  void registersShowsAndListsAnAgent() {
    String id = create("Triador", ana).then().statusCode(201)
        .header("ETag", "\"1\"").body("name", is("Triador"))
        .body("status", is("active")).body("revision", is(1))
        .body("supervisorId", is(ana.value()))
        .body("provider", is("anthropic"))
        .body("profile.name", is("purpose-triage"))
        .body("profile.version", is(1)).extract().path("id");

    given().when().get(path("/agents/" + id)).then().statusCode(200)
        .header("ETag", "\"1\"").body("name", is("Triador"));
    given().when().get(path("/agents")).then().statusCode(200)
        .body("items.id", contains(id))
        .body("items[0].reads", contains("justification"))
        .body("items[0].writes", contains("purpose"))
        .body("items[0].actions", contains("contribute"))
        .body("items[0].profile.version", is(1))
        .body("items[0]", not(hasKey("supervisorId")))
        .body("items[0]", not(hasKey("provider")));
  }

  @Test
  void doesNotCountTheAgentAsAMember() {
    create("Triador", ana).then().statusCode(201);

    given().when().get(path("")).then().statusCode(200)
        .body("members.personId", contains(ana.value()));
  }

  @Test
  void showsTheStatusOfTheSupervisorInTheListAndInTheRecord() {
    String agent = create("Triador", ana).then().statusCode(201)
        .body("supervisorStatus", is("active")).extract().path("id");

    given().when().get(path("/agents")).then().statusCode(200)
        .body("items.supervisorStatus", contains("active"));
    given().when().get(path("/agents/" + agent)).then().statusCode(200)
        .body("supervisorStatus", is("active"));
  }

  @Test
  void replacesTheRegistration() {
    String id = create("Triador", ana).path("id");
    PersonId bia = member("Bia");

    change(id, "Revisor", bia).then().statusCode(200)
        .header("ETag", "\"2\"").body("name", is("Revisor"))
        .body("supervisorId", is(bia.value()))
        .body("status", is("active"));
  }

  @Test
  void namesTheRefusedField() {
    create("Triador", new PersonId("p-de-fora")).then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.fields.name", contains("supervisorId"));

    Map<String, Object> unknownVersion = registration("Triador", ana);
    unknownVersion.put("profile",
        Map.of("name", "purpose-triage", "version", 9));
    post(unknownVersion).then().statusCode(400)
        .body("error.fields.name", contains("profile"));

    Map<String, Object> outsideTheProfile = registration("Triador", ana);
    outsideTheProfile.put("writes", List.of("salary"));
    post(outsideTheProfile).then().statusCode(400)
        .body("error.fields.name", contains("writes"));
    given().when().get(path("/agents")).then().body("items", empty());
  }

  @Test
  void refusesAnIncompleteRequest() {
    Map<String, Object> withoutProfile = registration("Triador", ana);
    withoutProfile.remove("profile");

    post(withoutProfile).then().statusCode(400)
        .body("error.fields.name", contains("profile"));
  }

  @Test
  void refusesTheNameOfAnotherAgent() {
    create("Triador", ana).then().statusCode(201);

    create("triador", ana).then().statusCode(409).body("error.code",
        is("agent_name_taken"));
  }

  @Test
  void hidesTheAgentOfAnotherWorkspace() {
    String id = create("Triador", ana).path("id");
    WorkspaceId other = seeds.workspace(AccessSeeds.uniqueName("Outro"));

    given().when().get("/workspaces/" + other.value() + "/agents/" + id)
        .then().statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void refusesRemovingTheSupervisorAndCountsTheRefusal() {
    PersonId bia = member("Bia");
    create("Triador", bia).then().statusCode(201);

    try (MeasureLines measures = MeasureLines.capture()) {
      given().when().delete(path("/members/" + bia.value())).then()
          .statusCode(409).body("error.code", is("supervisor_in_use"))
          .body("error.message", is("A pessoa supervisiona os agentes: "
              + "Triador. Defina outra supervisora antes de removê-la do "
              + "espaço"));

      String measure = measures.of("RequestRefusals").getFirst();
      assertTrue(measure.contains("\"code\":\"supervisor_in_use\""), measure);
      assertTrue(measure.contains("\"status\":\"409\""), measure);
    }
  }

  @Test
  void switchesTheAgentsOfTheWorkspace() {
    given().when().get(path("/agent-operators")).then().statusCode(200)
        .header("ETag", "\"0\"").body("enabled", is(false))
        .body("revision", is(0));

    switchTo(true).then().statusCode(200).header("ETag", "\"1\"")
        .body("enabled", is(true)).body("revision", is(1));

    given().when().get(path("/agent-operators")).then()
        .body("enabled", is(true));
    assertEquals(
        List.of("directory_agent_operators_switched enabled=true"),
        log.linesOf(workspace.value(), operation));
  }

  @Test
  void logsTheChangesOfAnAgentWithoutNameNorPerson() {
    String id = create("Triador Sigiloso", ana).path("id");
    change(id, "Outro Sigiloso", ana).then().statusCode(200);

    assertEquals(List.of(line(id, "created"), line(id, "updated")),
        log.linesOf(workspace.value(), operation));
  }

  private static String line(String id, String change) {
    return "directory_agent_changed agentId=" + id + " change=" + change
        + " profile=purpose-triage.v1 provider=anthropic";
  }

  private PersonId member(String name) {
    PersonId person = seeds.person(name);
    seeds.member(workspace, person, Permission.BOARDS_READ);
    return person;
  }

  private String path(String rest) {
    return "/workspaces/" + workspace.value() + rest;
  }

  private static Map<String, Object> registration(String name,
      PersonId supervisor) {
    return new HashMap<>(Map.of("name", name, "supervisorId",
        supervisor.value(), "profile",
        Map.of("name", "purpose-triage", "version", 1), "provider",
        "anthropic", "reads", List.of("justification"), "writes",
        List.of("purpose"), "actions", List.of("contribute")));
  }

  private Response create(String name, PersonId supervisor) {
    return post(registration(name, supervisor));
  }

  private Response post(Map<String, Object> body) {
    return given().header("X-Request-Id", operation)
        .contentType(ContentType.JSON).body(body).when().post(path("/agents"));
  }

  private Response change(String id, String name, PersonId supervisor) {
    return given().header("X-Request-Id", operation)
        .contentType(ContentType.JSON).body(registration(name, supervisor))
        .when().put(path("/agents/" + id));
  }

  private Response switchTo(boolean enabled) {
    return given().header("X-Request-Id", operation)
        .contentType(ContentType.JSON).body(Map.of("enabled", enabled)).when()
        .put(path("/agent-operators"));
  }
}
