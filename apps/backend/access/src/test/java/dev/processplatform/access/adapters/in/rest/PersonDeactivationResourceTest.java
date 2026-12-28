package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;

@QuarkusTest
class PersonDeactivationResourceTest {

  private static final ExternalIdentity DOOMED_LOGIN = new ExternalIdentity(
      AccessSeeds.ISSUER, "sub-doomed");

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryIdentityAdministration identities;

  @BeforeEach
  @AfterEach
  void leaveAnEmptyGroupAndAWorkingProvider() {
    seeds.reset();
  }

  @Test
  void rejectsRequestsWithoutAToken() {
    given().when().post("/people/p-1/deactivation").then().statusCode(401);
    given().when().post("/people/p-1/reactivation").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void deactivatesThePersonEndsTheSessionsAndKeepsThemListed() {
    seeds.atTheProvider("sub-root", "Root", "");
    PersonId caio = seeds.person("Caio Desativavel", "caio@d.test");

    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(204);

    assertFalse(seeds.active(caio));
    assertTrue(seeds.disabledAtTheProvider(caio));
    assertTrue(seeds.sessionsEndedAtTheProvider(caio));
    given().queryParam("query", "Desativavel").when().get("/people").then()
        .statusCode(200).body("items.active", hasItem(false));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void reactivatesAPersonWhoWasDeactivated() {
    seeds.atTheProvider("sub-root", "Root", "");
    PersonId caio = seeds.person("Caio Reativavel", "caio@r.test");
    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(204);

    given().when().post("/people/{id}/reactivation", caio.value()).then()
        .statusCode(204);

    assertTrue(seeds.active(caio));
    assertFalse(seeds.disabledAtTheProvider(caio));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void answersNotFoundForAnUnknownPerson() {
    seeds.atTheProvider("sub-root", "Root", "");
    given().when().post("/people/p-ghost/deactivation").then()
        .statusCode(404).body("error.code", equalTo("not_found"));
    given().when().post("/people/p-ghost/reactivation").then()
        .statusCode(404).body("error.code", equalTo("not_found"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void answersConflictWhenThePersonIsAlreadyInTheRequestedState() {
    seeds.atTheProvider("sub-root", "Root", "");
    PersonId caio = seeds.person("Caio Repetido", "caio@x.test");

    given().when().post("/people/{id}/reactivation", caio.value()).then()
        .statusCode(409).body("error.code", equalTo("already_active"));
    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(204);
    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(409).body("error.code", equalTo("already_inactive"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void refusesToDeactivateTheLastPlatformAdministrator() {
    seeds.atTheProvider("sub-root", "Root", "");
    PersonId ana = seeds.person("Ana Unica", "ana@u.test");
    seeds.platformAdmin(ana);

    given().when().post("/people/{id}/deactivation", ana.value()).then()
        .statusCode(409).body("error.code", equalTo("last_platform_admin"));

    assertTrue(seeds.active(ana));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void answersServiceUnavailableWhenTheProviderDoesNotRespond() {
    seeds.atTheProvider("sub-root", "Root", "");
    PersonId caio = seeds.person("Caio Fora", "caio@f.test");
    identities.failing(true);

    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(503).body("error.code", equalTo("identity_unavailable"));

    assertTrue(seeds.active(caio));
  }

  @Test
  @TestSecurity(user = "sub-plain")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-plain")})
  void refusesWhoDoesNotAdministerThePlatform() {
    seeds.atTheProvider("sub-plain", "Plain", "");
    PersonId caio = seeds.person("Caio Protegido", "caio@p.test");

    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(403).body("error.code", equalTo("forbidden"));

    assertTrue(seeds.active(caio));
  }

  @Test
  @TestSecurity(user = "sub-doomed", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-doomed")})
  void refusesTheDeactivatedCallerOnEveryRouteEvenWithAValidToken() {
    seeds.atTheProvider("sub-doomed", "Doomed", "");
    given().when().get("/me").then().statusCode(200);
    seeds.markInactive(seeds.registered(DOOMED_LOGIN));

    given().when().get("/me").then().statusCode(403)
        .body("error.code", equalTo("person_inactive"));
    given().when().get("/workspaces").then().statusCode(403)
        .body("error.code", equalTo("person_inactive"));
    given().when().get("/platform-admins").then().statusCode(403)
        .body("error.code", equalTo("person_inactive"));
    given().when().post("/people/p-1/deactivation").then().statusCode(403)
        .body("error.code", equalTo("person_inactive"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-root")})
  void reportsADeactivatedMemberAsNotParticipating() {
    seeds.atTheProvider("sub-root", "Root", "");
    WorkspaceId workspace = seeds.workspace(AccessSeeds.uniqueName("Equipe"));
    PersonId caio = seeds.person("Caio Membro", "caio@m.test");
    seeds.member(workspace, caio, Permission.BOARDS_READ);
    given().when().get("/workspaces/{w}/members/{p}", workspace.value(),
        caio.value()).then().statusCode(200);

    given().when().post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(204);

    given().when().get("/workspaces/{w}/members/{p}", workspace.value(),
        caio.value()).then().statusCode(404);
  }
}
