package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.access.adapters.out.persistence.InMemoryGroups;
import dev.processplatform.access.adapters.out.persistence.InMemoryMemberships;
import dev.processplatform.access.adapters.out.persistence.InMemoryRoles;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.Membership;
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
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * A matriz rota por exigência do {@code access} (ADR 0033; guia
 * {@code docs/guides/permissoes-por-rota.md}): login, participação no
 * workspace, uma permissão do papel ou administração da plataforma. Cada
 * operação do OpenAPI tem a sua linha; operação nova sem linha quebra o teste.
 */
@QuarkusTest
@TestSecurity(user = "sub-matrix")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-matrix")})
class PermissionMatrixTest {

  private static final String WORKSPACE = "/workspaces/{id}";
  private static final String MEMBER = WORKSPACE + "/members/{personId}";
  private static final String GROUPS = WORKSPACE + "/groups";
  private static final String GROUP = GROUPS + "/{groupId}";
  private static final String AGENTS = WORKSPACE + "/agents";
  private static final String AGENT = AGENTS + "/{agentId}";
  private static final String OPERATORS = WORKSPACE + "/agent-operators";
  private static final String REGISTRATION = "{\"name\":\"Triador\","
      + "\"supervisorId\":\"{personId}\","
      + "\"profile\":{\"name\":\"purpose-triage\",\"version\":1},"
      + "\"provider\":\"anthropic\",\"reads\":[\"justification\"],"
      + "\"writes\":[\"purpose\"],\"actions\":[\"contribute\"]}";
  private static final String ROLE = "{\"name\":\"Matriz\","
      + "\"permissions\":[\"boards:read\"]}";

  private static final List<Route> MATRIX = List.of(
      Route.get("/me").needs(Requirement.LOGIN),
      Route.get("/permissions").needs(Requirement.LOGIN),
      Route.get("/agent-profiles").needs(Requirement.LOGIN),
      Route.get(AGENTS).needs(Requirement.MEMBERSHIP),
      Route.post(AGENTS).body(REGISTRATION)
          .needs(Permission.WORKSPACE_MANAGE),
      Route.get(AGENT).needs(Permission.WORKSPACE_MANAGE),
      Route.put(AGENT).body(REGISTRATION).needs(Permission.WORKSPACE_MANAGE),
      Route.get(OPERATORS).needs(Requirement.MEMBERSHIP),
      Route.put(OPERATORS).body("{\"enabled\":true}")
          .needs(Permission.WORKSPACE_MANAGE),
      Route.put("/me/recent-workspaces/{id}")
          .needs(Requirement.LOGIN),
      Route.get("/workspaces").needs(Requirement.LOGIN),
      Route.get("/people").query("query", "Matriz")
          .needs(Requirement.MEMBER_MANAGEMENT_ANYWHERE),
      Route.post("/people")
          .body("{\"email\":\"matriz@example.com\",\"name\":\"Matriz\"}")
          .needs(Requirement.PLATFORM_ADMIN),
      Route.post("/people/{personId}/deactivation")
          .needs(Requirement.PLATFORM_ADMIN),
      Route.post("/people/{personId}/reactivation")
          .needs(Requirement.PLATFORM_ADMIN),
      Route.get("/platform-admins").needs(Requirement.PLATFORM_ADMIN),
      Route.put("/platform-admins/{personId}")
          .needs(Requirement.PLATFORM_ADMIN),
      Route.delete("/platform-admins/{personId}")
          .needs(Requirement.PLATFORM_ADMIN),
      Route.post("/workspaces").body("{\"name\":\"Matriz\"}")
          .needs(Requirement.PLATFORM_ADMIN),
      Route.get(WORKSPACE).needs(Requirement.MEMBERSHIP),
      Route.patch(WORKSPACE).body("{\"name\":\"Matriz\"}")
          .needs(Permission.WORKSPACE_MANAGE),
      Route.delete(WORKSPACE).needs(Permission.WORKSPACE_MANAGE),
      Route.get(MEMBER).needs(Requirement.MEMBERSHIP),
      Route.put(MEMBER).body("{\"roles\":[\"m-role\"]}")
          .needs(Permission.MEMBERS_MANAGE),
      Route.delete(MEMBER).needs(Permission.MEMBERS_MANAGE),
      Route.put(MEMBER + "/attributes").body("{\"attributes\":{}}")
          .needs(Permission.WORKSPACE_MANAGE),
      Route.post(GROUPS)
          .body("{\"kind\":\"group\",\"name\":\"Nova\",\"members\":[]}")
          .needs(Permission.WORKSPACE_MANAGE),
      Route.put(GROUP).body("{\"name\":\"Outra\",\"members\":[]}")
          .needs(Permission.WORKSPACE_MANAGE),
      Route.delete(GROUP).needs(Permission.WORKSPACE_MANAGE),
      Route.post(WORKSPACE + "/invitations")
          .body("{\"email\":\"matriz@example.com\",\"roleId\":\"m-role\"}")
          .needs(Permission.MEMBERS_MANAGE),
      Route.post(WORKSPACE + "/roles").body(ROLE)
          .needs(Permission.ROLES_MANAGE),
      Route.put(WORKSPACE + "/roles/{roleId}").body(ROLE)
          .needs(Permission.ROLES_MANAGE),
      Route.delete(WORKSPACE + "/roles/{roleId}")
          .needs(Permission.ROLES_MANAGE));

  /**
   * As rotas só do token de máquina, que recusam a pessoa antes de olhar a
   * permissão ({@link MachineTokenTest} e {@link WorkspaceStatusResourceTest}).
   */
  private static final Set<String> MACHINE_ONLY = Set.of(
      "POST " + WORKSPACE + "/directory-resolutions",
      "GET " + WORKSPACE + "/status",
      "GET " + WORKSPACE + "/members/{personId}/permissions");

  @Inject
  AccessSeeds seeds;

  @BeforeEach
  void knowTheSignedInPersonAtTheProvider() {
    RestAssured.filters(new CurrentRevisions(seeds));
    seeds.atTheProvider("sub-matrix", "Matriz", "");
  }

  @Inject
  InMemoryRoles roles;

  @Inject
  InMemoryMemberships memberships;

  @Inject
  InMemoryGroups groups;

  static Stream<String> refusableOperations() {
    return MATRIX.stream().filter(route -> !route.refused().isEmpty())
        .map(Route::operation);
  }

  static Stream<String> refusableOperationsWithIdsInThePath() {
    return MATRIX.stream().filter(route -> !route.refused().isEmpty())
        .filter(Route::hasIdsInThePath).map(Route::operation);
  }

  static Stream<String> operationsOpenToNonAdministrators() {
    return MATRIX.stream().filter(route -> !route.allowed().isEmpty())
        .map(Route::operation);
  }

  static Stream<String> operations() {
    return MATRIX.stream().map(Route::operation);
  }

  @Test
  void coversEveryOperationOfTheOpenApi() {
    Set<String> documented = documentedOperations();
    Set<String> covered = new TreeSet<>(MACHINE_ONLY);
    for (Route route : MATRIX) {
      covered.add(route.operation());
    }
    Set<String> withoutRow = new TreeSet<>(documented);
    withoutRow.removeAll(covered);
    Set<String> withoutOperation = new TreeSet<>(covered);
    withoutOperation.removeAll(documented);
    assertAll(
        () -> assertTrue(withoutRow.isEmpty(),
            "operations of the OpenAPI without a row: " + withoutRow),
        () -> assertTrue(withoutOperation.isEmpty(),
            "rows without an operation in the OpenAPI: " + withoutOperation),
        () -> assertEquals(MATRIX.size() + MACHINE_ONLY.size(),
            covered.size(),
            "the matrix repeats an operation"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("refusableOperations")
  void refusesWhoDoesNotMeetTheRequirement(String operation) {
    Route route = routeOf(operation);
    for (Optional<Set<Permission>> standing : route.refused()) {
      Response response = route.call(sceneFor(standing));
      assertEquals(403, response.statusCode(),
          () -> operation + " as " + standing + " answered "
              + response.asString());
      assertEquals("forbidden", response.path("error.code"),
          () -> operation + " answered " + response.asString());
    }
  }

  /**
   * WHY: a recusa vem antes de qualquer leitura do que o caminho aponta (ADR
   * 0033), então um ID que não existe recebe o mesmo 403 que um que existe; um
   * 404 aqui revelaria a quem não pode o que existe na plataforma.
   */
  @ParameterizedTest(name = "{0}")
  @MethodSource("refusableOperationsWithIdsInThePath")
  void refusesTheSameWayWhetherThePathPointsToSomethingOrNot(
      String operation) {
    Route route = routeOf(operation);
    for (Optional<Set<Permission>> standing : route.refused()) {
      for (Scene scene : route.withEachIdUnknown(sceneFor(standing))) {
        Response response = route.call(scene);
        assertEquals(403, response.statusCode(),
            () -> operation + " as " + standing + " on " + scene
                + " answered " + response.asString());
        assertEquals("forbidden", response.path("error.code"),
            () -> operation + " answered " + response.asString());
      }
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("operationsOpenToNonAdministrators")
  void letsWhoMeetsTheRequirementThrough(String operation) {
    Route route = routeOf(operation);
    for (Optional<Set<Permission>> standing : route.allowed()) {
      Response response = route.call(sceneFor(standing));
      assertPassedTheBarrier(operation, standing, response);
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("operations")
  @TestSecurity(user = "sub-matrix-admin", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-matrix-admin")})
  void letsThePlatformAdministratorThroughEveryRoute(String operation) {
    seeds.atTheProvider("sub-matrix-admin", "Matriz Admin", "");
    Optional<Set<Permission>> outsider = Optional.empty();
    Response response = routeOf(operation).call(sceneFor(outsider));
    assertPassedTheBarrier(operation, outsider, response);
  }

  private static void assertPassedTheBarrier(String operation,
      Optional<Set<Permission>> standing, Response response) {
    assertFalse(Route.STOPPED_AT_THE_BARRIER.contains(response.statusCode()),
        () -> operation + " as " + standing + " answered "
            + response.statusCode() + " " + response.asString());
  }

  /**
   * Um workspace novo com uma pessoa alvo, membro por um papel só de leitura e
   * dentro de um agrupamento, e quem chama dentro dele com essas permissões, ou
   * fora dele quando vazio; quem chama sai antes de todos os outros workspaces.
   */
  private Scene sceneFor(Optional<Set<Permission>> standing) {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Matriz"));
    PersonId target = seeds.person("Alvo da matriz");
    Role targetRole = join(workspace, target,
        EnumSet.of(Permission.BOARDS_READ));
    PersonId caller = me();
    leaveEveryWorkspace(caller);
    standing.ifPresent(granted -> join(workspace, caller, granted));
    DirectoryGroup group = groups.add(workspace,
        DirectoryGroup.create(new GroupId(UUID.randomUUID().toString()),
            GroupKind.GROUP, "Matriz", Set.of(target)))
        .await().indefinitely();
    AgentId agent = seeds.agent(workspace, target);
    return new Scene(workspace, target, targetRole.id(), group.id(), agent);
  }

  private Role join(WorkspaceId workspace, PersonId person,
      Set<Permission> granted) {
    Role role = roles.save(workspace,
        Role.create(new RoleId(UUID.randomUUID().toString()), "Matriz",
            granted))
        .await().indefinitely();
    memberships.save(Membership.create(workspace, person, Set.of(role.id())))
        .await().indefinitely();
    return role;
  }

  private void leaveEveryWorkspace(PersonId person) {
    for (Membership joined : memberships.of(person).await().indefinitely()) {
      memberships.remove(joined, List.of()).await().indefinitely();
    }
  }

  private static PersonId me() {
    return new PersonId(
        given().when().get("/me").then().statusCode(200).extract().path("id"));
  }

  private static Route routeOf(String operation) {
    for (Route route : MATRIX) {
      if (route.operation().equals(operation)) {
        return route;
      }
    }
    throw new IllegalArgumentException("no row for " + operation);
  }

  private static Set<String> documentedOperations() {
    Map<String, Map<String, Object>> paths = given()
        .queryParam("format", "json").when().get("/q/openapi").then()
        .statusCode(200).extract().jsonPath().getMap("paths");
    Set<String> operations = new TreeSet<>();
    for (Map.Entry<String, Map<String, Object>> path : paths.entrySet()) {
      for (String method : path.getValue().keySet()) {
        if (Route.HTTP_METHODS.contains(method)) {
          operations.add(
              method.toUpperCase(Locale.ROOT) + " " + path.getKey());
        }
      }
    }
    return operations;
  }

  /** O que a rota exige de quem chama, além do token válido. */
  enum Requirement {
    LOGIN,
    MEMBERSHIP,
    PERMISSION,
    MEMBER_MANAGEMENT_ANYWHERE,
    PLATFORM_ADMIN
  }

  /** O workspace do caso, a pessoa alvo, o papel e o agrupamento dela. */
  record Scene(WorkspaceId workspace, PersonId target, RoleId targetRole,
      GroupId targetGroup, AgentId targetAgent) {
  }

  /**
   * Uma linha da matriz: a operação, a exigência e o pedido mínimo. A situação
   * de quem chama é o conjunto de permissões no workspace do caso, ou vazio
   * quando não participa dele.
   */
  record Route(String method, String path, Map<String, String> query,
      String body, Requirement requirement, Permission permission) {

    static final Set<String> HTTP_METHODS = Set.of("get", "post", "put",
        "patch", "delete");
    static final Set<Integer> STOPPED_AT_THE_BARRIER = Set.of(401, 403, 500);

    static Route get(String path) {
      return new Route("GET", path, Map.of(), null, Requirement.LOGIN, null);
    }

    static Route post(String path) {
      return new Route("POST", path, Map.of(), null, Requirement.LOGIN, null);
    }

    static Route put(String path) {
      return new Route("PUT", path, Map.of(), null, Requirement.LOGIN, null);
    }

    static Route patch(String path) {
      return new Route("PATCH", path, Map.of(), null, Requirement.LOGIN, null);
    }

    static Route delete(String path) {
      return new Route("DELETE", path, Map.of(), null, Requirement.LOGIN,
          null);
    }

    Route query(String name, String value) {
      return new Route(method, path, Map.of(name, value), body, requirement,
          permission);
    }

    Route body(String json) {
      return new Route(method, path, query, json, requirement, permission);
    }

    Route needs(Requirement required) {
      return new Route(method, path, query, body, required, null);
    }

    Route needs(Permission required) {
      return new Route(method, path, query, body, Requirement.PERMISSION,
          required);
    }

    String operation() {
      return method + " " + path;
    }

    boolean hasIdsInThePath() {
      return path.contains("{");
    }

    /**
     * O mesmo caso com cada ID do caminho trocado, um de cada vez, por um que
     * não existe.
     */
    List<Scene> withEachIdUnknown(Scene scene) {
      List<Scene> unknown = new ArrayList<>();
      if (path.contains("{id}")) {
        unknown.add(new Scene(new WorkspaceId(unknownId()), scene.target(),
            scene.targetRole(), scene.targetGroup(), scene.targetAgent()));
      }
      if (path.contains("{personId}")) {
        unknown.add(new Scene(scene.workspace(), new PersonId(unknownId()),
            scene.targetRole(), scene.targetGroup(), scene.targetAgent()));
      }
      if (path.contains("{roleId}")) {
        unknown.add(new Scene(scene.workspace(), scene.target(),
            new RoleId(unknownId()), scene.targetGroup(),
            scene.targetAgent()));
      }
      if (path.contains("{groupId}")) {
        unknown.add(new Scene(scene.workspace(), scene.target(),
            scene.targetRole(), new GroupId(unknownId()),
            scene.targetAgent()));
      }
      if (path.contains("{agentId}")) {
        unknown.add(new Scene(scene.workspace(), scene.target(),
            scene.targetRole(), scene.targetGroup(),
            new AgentId(unknownId())));
      }
      return unknown;
    }

    /** As situações que a rota recusa com 403. */
    List<Optional<Set<Permission>>> refused() {
      return switch (requirement) {
        case LOGIN -> List.of();
        case MEMBERSHIP -> List.of(Optional.empty());
        case PERMISSION -> List.of(Optional.of(allBut(permission)));
        case MEMBER_MANAGEMENT_ANYWHERE ->
          List.of(Optional.of(allBut(Permission.MEMBERS_MANAGE)));
        case PLATFORM_ADMIN -> List.of(Optional.of(Permission.all()));
      };
    }

    /** As situações de quem não administra a plataforma e passa. */
    List<Optional<Set<Permission>>> allowed() {
      return switch (requirement) {
        case LOGIN -> List.of(Optional.empty());
        case MEMBERSHIP, PERMISSION, MEMBER_MANAGEMENT_ANYWHERE ->
          List.of(Optional.of(Permission.all()));
        case PLATFORM_ADMIN -> List.of();
      };
    }

    Response call(Scene scene) {
      RequestSpecification request = given().queryParams(query);
      if (body != null) {
        request.contentType(ContentType.JSON)
            .body(body.replace("{personId}", scene.target().value()));
      }
      String resolved = path.replace("{id}", scene.workspace().value())
          .replace("{workspaceId}", scene.workspace().value())
          .replace("{groupId}", scene.targetGroup().value())
          .replace("{personId}", scene.target().value())
          .replace("{roleId}", scene.targetRole().value())
          .replace("{agentId}", scene.targetAgent().value());
      return request.when().request(method, resolved);
    }

    @Override
    public String toString() {
      return operation();
    }

    private static String unknownId() {
      return "unknown-" + UUID.randomUUID();
    }

    private static Set<Permission> allBut(Permission removed) {
      Set<Permission> granted = EnumSet.allOf(Permission.class);
      granted.remove(removed);
      return granted;
    }
  }
}
