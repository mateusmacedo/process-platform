package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.persistence.InMemoryAgents;
import dev.processplatform.access.adapters.out.persistence.InMemoryMemberships;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-root", roles = "platform-admins")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-root")})
class ConcurrentEditTest {

  private static final String IF_MATCH = "If-Match";
  private static final String FIRST = "\"1\"";
  private static final String NEW_MEMBER = "\"0\"";

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryMemberships memberships;

  @Inject
  InMemoryAgents agents;

  private WorkspaceId workspace;

  @BeforeEach
  void openAWorkspace() {
    seeds.atTheProvider("sub-root", "Root", "");
    workspace = seeds.workspace(AccessSeeds.uniqueName("Simultâneo"));
  }

  @Test
  void refusesASecondRenameOfTheWorkspaceReadBeforeTheFirst() {
    revised(FIRST).body(Map.of("name", AccessSeeds.uniqueName("Primeiro")))
        .patch(path("")).then().statusCode(200).header("ETag", "\"2\"")
        .body("revision", is(2));

    revised(FIRST).body(Map.of("name", AccessSeeds.uniqueName("Segundo")))
        .patch(path("")).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesToDeleteAWorkspaceThatChanged() {
    revised(FIRST).body(Map.of("name", AccessSeeds.uniqueName("Outro")))
        .patch(path("")).then().statusCode(200);

    revised(FIRST).delete(path("")).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesASecondEditOfARoleReadBeforeTheFirst() {
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();

    editRole(role, "Primeiro").then().statusCode(200).header("ETag", "\"2\"")
        .body("revision", is(2));

    editRole(role, "Segundo").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
    revised(FIRST).delete(path("/roles/" + role)).then().statusCode(412);
  }

  @Test
  void refusesASecondEditOfAGroupReadBeforeTheFirst() {
    String group = seeds.group(workspace, GroupKind.GROUP,
        AccessSeeds.uniqueName("Grupo"));

    editGroup(group, "Primeiro").then().statusCode(200).header("ETag", "\"2\"")
        .body("revision", is(2));

    editGroup(group, "Segundo").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
    revised(FIRST).delete(path("/groups/" + group)).then().statusCode(412);
  }

  @Test
  void refusesASecondEditOfAMemberReadBeforeTheFirst() {
    String person = seeds.person("Bia").value();
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();

    assignRole(person, role, NEW_MEMBER).then().statusCode(200)
        .header("ETag", FIRST).body("revision", is(1));

    assignRole(person, role, NEW_MEMBER).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
    changeAttributes(person, FIRST).then().statusCode(200)
        .header("ETag", "\"2\"");
    changeAttributes(person, FIRST).then().statusCode(412);
    revised(FIRST).delete(path("/members/" + person)).then().statusCode(412);
  }

  @Test
  void refusesASecondEditOfAnAgentReadBeforeTheFirst() {
    PersonId supervisor = seededMember("Eva");
    String agent = seeds.agent(workspace, supervisor).value();

    editAgent(agent, supervisor, "Primeiro").then().statusCode(200)
        .header("ETag", "\"2\"").body("revision", is(2));

    editAgent(agent, supervisor, "Segundo").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void refusesASecondSwitchOfTheAgentsReadBeforeTheFirst() {
    revised(NEW_MEMBER).body(Map.of("enabled", true))
        .put(path("/agent-operators")).then().statusCode(200)
        .header("ETag", FIRST).body("revision", is(1));

    revised(NEW_MEMBER).body(Map.of("enabled", false))
        .put(path("/agent-operators")).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
    given().contentType(ContentType.JSON).body(Map.of("enabled", false))
        .when().put(path("/agent-operators")).then().statusCode(428);
  }

  @Test
  void keepsTheSupervisorWhoGotAnAgentWhileBeingRemoved() {
    PersonId person = seededMember("Gil");
    AtomicInteger registered = new AtomicInteger();
    agents.afterNextListing(() -> Uni.createFrom()
        .item(() -> given().contentType(ContentType.JSON)
            .body(registration(person, "Novo")).post(path("/agents"))
            .statusCode())
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .invoke(registered::set));

    revised(FIRST).delete(path("/members/" + person.value())).then()
        .statusCode(412).body("error.code", is("precondition_failed"));

    assertEquals(201, registered.get());
    given().when().get(path("/members/" + person.value())).then()
        .statusCode(200);
  }

  @Test
  void refusesARevisionOfAMemberThatDoesNotExist() {
    String person = seeds.person("Caio").value();
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();

    assignRole(person, role, FIRST).then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void countsTheRefusedRevisionInTheMeasure() {
    try (MeasureLines measures = MeasureLines.capture()) {
      revised("\"9\"").delete(path("")).then().statusCode(412);

      assertEquals(1, measures.of("RequestRefusals").size());
      String measure = measures.of("RequestRefusals").getFirst();
      assertTrue(measure.contains("\"code\":\"precondition_failed\""),
          measure);
      assertTrue(measure.contains("\"status\":\"412\""), measure);
    }
  }

  @Test
  void requiresTheRevisionThatWasRead() {
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();

    given().when().delete(path("/roles/" + role)).then().statusCode(428)
        .body("error.code", is("precondition_required"));
    revised("abc").delete(path("/roles/" + role)).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void keepsARoleAssignedWhileItWasBeingDeleted() {
    PersonId person = seeds.person("Duda");
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();
    AtomicInteger assigned = new AtomicInteger();
    memberships.afterNextListing(() -> Uni.createFrom()
        .item(() -> assignRole(person.value(), role, NEW_MEMBER).statusCode())
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .invoke(assigned::set));

    revised(FIRST).delete(path("/roles/" + role)).then().statusCode(409)
        .body("error.code", is("role_in_use"));

    assertEquals(200, assigned.get());
    given().when().get(path("")).then().statusCode(200)
        .body("roles.id", hasItem(role));
  }

  @Test
  void keepsARoleGivenByAnInvitationWhileItWasBeingDeleted() {
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();
    Map<String, String> invitation = Map.of("name", "Pessoa Convidada",
        "email", AccessSeeds.uniqueName("convite").replace(" ", "")
            + "@example.test",
        "roleId", role);
    AtomicInteger invited = new AtomicInteger();
    memberships.afterNextListing(() -> Uni.createFrom()
        .item(() -> given().contentType(ContentType.JSON).body(invitation)
            .post(path("/invitations")).statusCode())
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .invoke(invited::set));

    revised(FIRST).delete(path("/roles/" + role)).then().statusCode(409)
        .body("error.code", is("role_in_use"));

    assertEquals(201, invited.get());
  }

  @Test
  void answersARepeatedChangeWithTheSameRevision() {
    PersonId person = seeds.person("Lia");
    String role = seeds.role(workspace, Permission.BOARDS_READ).value();
    String key = UUID.randomUUID().toString();

    for (int attempt = 0; attempt < 2; attempt++) {
      revised(NEW_MEMBER).header(IdempotencyKeys.HEADER, key)
          .body(Map.of("roles", List.of(role)))
          .put(path("/members/" + person.value())).then().statusCode(200)
          .header("ETag", "\"1\"").body("revision", is(1));
    }
  }

  @Test
  void acceptsTheRevisionReturnedByEachCreation() {
    Response created = given().contentType(ContentType.JSON)
        .body(Map.of("name", AccessSeeds.uniqueName("Criado")))
        .post("/workspaces");
    created.then().statusCode(201).header("ETag", "\"1\"");
    String url = "/workspaces/" + created.path("id");

    revised(created.header("ETag"))
        .body(Map.of("name", AccessSeeds.uniqueName("Renomeado"))).patch(url)
        .then().statusCode(200);

    Response role = given().contentType(ContentType.JSON)
        .body(Map.of("name", "Leitura", "permissions", List.of("boards:read")))
        .post(url + "/roles");
    revised(role.header("ETag"))
        .delete(url + "/roles/" + role.path("id")).then().statusCode(204);
  }

  private String path(String rest) {
    return "/workspaces/" + workspace.value() + rest;
  }

  private static RequestSpecification revised(String revision) {
    return given().contentType(ContentType.JSON).header(IF_MATCH, revision);
  }

  private Response editRole(String role, String name) {
    return revised(FIRST)
        .body(Map.of("name", name, "permissions",
            List.of(Permission.BOARDS_READ.code())))
        .put(path("/roles/" + role));
  }

  private Response editGroup(String group, String name) {
    return revised(FIRST)
        .body(Map.of("name", AccessSeeds.uniqueName(name), "members",
            List.of()))
        .put(path("/groups/" + group));
  }

  private Response assignRole(String person, String role, String revision) {
    return revised(revision).body(Map.of("roles", List.of(role)))
        .put(path("/members/" + person));
  }

  private Response changeAttributes(String person, String revision) {
    return revised(revision).body(Map.of("attributes", Map.of()))
        .put(path("/members/" + person + "/attributes"));
  }

  private PersonId seededMember(String name) {
    PersonId person = seeds.person(name);
    seeds.member(workspace, person, Permission.BOARDS_READ);
    return person;
  }

  private Response editAgent(String agent, PersonId supervisor, String name) {
    return revised(FIRST).body(registration(supervisor, name))
        .put(path("/agents/" + agent));
  }

  private static Map<String, Object> registration(PersonId supervisor,
      String name) {
    return Map.of("name", name, "supervisorId", supervisor.value(), "profile",
        Map.of("name", "purpose-triage", "version", 1), "provider",
        "anthropic", "reads", List.of("justification"), "writes",
        List.of("purpose"), "actions", List.of("contribute"));
  }
}
