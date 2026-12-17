package dev.playground.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.playground.access.core.domain.model.ExternalIdentity;
import dev.playground.access.core.domain.model.Permission;
import dev.playground.access.core.domain.model.PersonId;
import dev.playground.access.core.domain.model.Profile;
import dev.playground.access.core.domain.model.RoleId;
import dev.playground.access.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.quarkus.test.security.oidc.UserInfo;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class WorkspaceInvitationsResourceTest {

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryIdentityAdministration identities;

  @BeforeEach
  @AfterEach
  void leaveAWorkingProvider() {
    seeds.reset();
  }

  private static String freshEmail() {
    return "convite-" + UUID.randomUUID() + "@example.test";
  }

  private static Map<String, String> invitation(String email, RoleId role) {
    Map<String, String> body = new HashMap<>();
    body.put("email", email);
    body.put("name", "Pessoa Convidada");
    body.put("roleId", role.value());
    return body;
  }

  private static PersonId me() {
    return new PersonId(
        given().when().get("/me").then().statusCode(200).extract().path("id"));
  }

  @Test
  void rejectsRequestsWithoutAToken() {
    given().contentType(ContentType.JSON).body("{}").when()
        .post("/workspaces/w-1/invitations").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-lia")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-lia")},
      userinfo = @UserInfo(key = "name", value = "Lia"))
  void invitesANewPersonAsAPendingMemberAndCreatesThemAtTheProvider() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.MEMBERS_MANAGE);
    RoleId role = seeds.role(workspace, Permission.MEMBERS_MANAGE);
    String email = freshEmail();

    given().contentType(ContentType.JSON).body(invitation(email, role)).when()
        .post("/workspaces/" + workspace.value() + "/invitations").then()
        .statusCode(201).body("email", is(email))
        .body("name", is("Pessoa Convidada")).body("status", is("pending"))
        .body("invitedAt", notNullValue()).body("roles", hasItem(role.value()));

    assertTrue(seeds.providerKnows(email));
    given().when().get("/workspaces/" + workspace.value()).then()
        .statusCode(200).body("members.status", hasItem("pending"));
  }

  @Test
  @TestSecurity(user = "sub-mara")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-mara")},
      userinfo = @UserInfo(key = "name", value = "Mara"))
  void includesAPersonWhoAlreadyHasARecordWithoutCallingTheProvider() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.MEMBERS_MANAGE);
    RoleId role = seeds.role(workspace, Permission.MEMBERS_MANAGE);
    String email = freshEmail();
    PersonId known = seeds.person("Ja Cadastrada", email);
    identities.failing(true);

    given().contentType(ContentType.JSON).body(invitation(email, role)).when()
        .post("/workspaces/" + workspace.value() + "/invitations").then()
        .statusCode(201).body("personId", is(known.value()))
        .body("status", is("active")).body("invitedAt", nullValue());
  }

  @Test
  @TestSecurity(user = "sub-nina")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-nina")},
      userinfo = @UserInfo(key = "name", value = "Nina"))
  void refusesWhoIsAlreadyAMemberAndWhoIsDeactivated() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.MEMBERS_MANAGE);
    RoleId role = seeds.role(workspace, Permission.MEMBERS_MANAGE);
    String memberEmail = freshEmail();
    seeds.member(workspace, seeds.person("Ja Membro", memberEmail),
        Permission.BOARDS_READ);
    String inactiveEmail = freshEmail();
    seeds.markInactive(seeds.person("Desativada", inactiveEmail));
    String path = "/workspaces/" + workspace.value() + "/invitations";

    given().contentType(ContentType.JSON).body(invitation(memberEmail, role))
        .when().post(path).then().statusCode(409)
        .body("error.code", is("already_member"));
    given().contentType(ContentType.JSON)
        .body(invitation(inactiveEmail, role)).when().post(path).then()
        .statusCode(403).body("error.code", is("person_inactive"));
  }

  @Test
  @TestSecurity(user = "sub-olga")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-olga")},
      userinfo = @UserInfo(key = "name", value = "Olga"))
  void refusesWhoDoesNotManageMembersWithoutCreatingAnyone() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.BOARDS_READ);
    RoleId role = seeds.role(workspace, Permission.BOARDS_READ);
    String email = freshEmail();

    given().contentType(ContentType.JSON).body(invitation(email, role)).when()
        .post("/workspaces/" + workspace.value() + "/invitations").then()
        .statusCode(403).body("error.code", is("forbidden"));

    assertFalse(seeds.providerKnows(email));
  }

  @Test
  @TestSecurity(user = "sub-pedro")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-pedro")},
      userinfo = @UserInfo(key = "name", value = "Pedro"))
  void refusesInvalidInputAndAnUnknownRole() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.MEMBERS_MANAGE);
    RoleId role = seeds.role(workspace, Permission.MEMBERS_MANAGE);
    String path = "/workspaces/" + workspace.value() + "/invitations";

    given().contentType(ContentType.JSON).body(invitation("sem-arroba", role))
        .when().post(path).then().statusCode(400)
        .body("error.code", is("invalid_input"));
    given().contentType(ContentType.JSON)
        .body(invitation(freshEmail(), new RoleId("r-nope"))).when().post(path)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    given().contentType(ContentType.JSON)
        .body(Map.of("email", freshEmail())).when().post(path).then()
        .statusCode(400);
    given().contentType(ContentType.JSON).body("{}").when().post(path).then()
        .statusCode(400);
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void answersNotFoundForAWorkspaceThatDoesNotExistToThePlatformAdministrator() {
    given().contentType(ContentType.JSON)
        .body(invitation(freshEmail(), new RoleId("r-any"))).when()
        .post("/workspaces/" + UUID.randomUUID() + "/invitations").then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  @TestSecurity(user = "sub-quiteria")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-quiteria")},
      userinfo = @UserInfo(key = "name", value = "Quiteria"))
  void reportsAPersonTheProviderAlreadyHasAndAnUnavailableProvider() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    seeds.member(workspace, me(), Permission.MEMBERS_MANAGE);
    RoleId role = seeds.role(workspace, Permission.MEMBERS_MANAGE);
    String path = "/workspaces/" + workspace.value() + "/invitations";
    String elsewhere = freshEmail();
    identities.enroll(new ExternalIdentity(AccessSeeds.ISSUER, "sub-fora"),
        new Profile("Fora", elsewhere));

    given().contentType(ContentType.JSON).body(invitation(elsewhere, role))
        .when().post(path).then().statusCode(409)
        .body("error.code", is("identity_exists"));

    identities.failing(true);
    given().contentType(ContentType.JSON)
        .body(invitation(freshEmail(), role)).when().post(path).then()
        .statusCode(503).body("error.code", is("identity_unavailable"));
  }

  @Test
  @TestSecurity(user = "sub-invited-first")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-invited-first")},
      userinfo = @UserInfo(key = "name", value = "Convidada"))
  void activatesThePendingMembershipOnTheFirstAccessOfTheInvitedPerson() {
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    RoleId role = seeds.role(workspace, Permission.BOARDS_READ);
    seeds.invited(new ExternalIdentity(AccessSeeds.ISSUER, "sub-invited-first"),
        freshEmail(), workspace, role);

    PersonId person = me();

    assertFalse(seeds.pending(workspace, person));
    given().when().get("/workspaces/" + workspace.value()).then()
        .statusCode(200).body("permissions", hasItem("boards:read"));
  }
}
