package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.quarkus.test.security.oidc.UserInfo;
import jakarta.inject.Inject;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class PlatformAdminsResourceTest {

  private static final ExternalIdentity ROOT_LOGIN = new ExternalIdentity(
      AccessSeeds.ISSUER, "sub-root");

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
    given().when().get("/platform-admins").then().statusCode(401);
    given().when().put("/platform-admins/p-1").then().statusCode(401);
    given().when().delete("/platform-admins/p-1").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void listsThePeopleOfThePlatformGroup() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@a.test");
    PersonId bia = seeds.person(AccessSeeds.uniqueName("Bia"), "bia@a.test");
    seeds.person(AccessSeeds.uniqueName("Caio"), "caio@a.test");
    seeds.platformAdmin(ana);
    seeds.platformAdmin(bia);

    given().when().get("/platform-admins").then().statusCode(200)
        .body("items.id", containsInAnyOrder(ana.value(), bia.value()))
        .body("items.email", containsInAnyOrder("ana@a.test", "bia@a.test"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void listsNoOneWhenTheGroupIsEmptyOrNobodyInItHasEntered() {
    given().when().get("/platform-admins").then().statusCode(200)
        .body("items", empty());

    identities.addToGroup(
        new ExternalIdentity(AccessSeeds.ISSUER, "sub-never-entered"));

    given().when().get("/platform-admins").then().statusCode(200)
        .body("items", empty());
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void grantsTheAdministrationAndAcceptsTheSameRequestAgain() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@b.test");

    given().when().put("/platform-admins/" + ana.value()).then()
        .statusCode(204);
    given().when().put("/platform-admins/" + ana.value()).then()
        .statusCode(204);

    given().when().get("/platform-admins").then().statusCode(200)
        .body("items.id", contains(ana.value()));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void refusesToGrantTheAdministrationToAnInactivePerson() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@d.test");
    seeds.markInactive(ana);

    given().when().put("/platform-admins/" + ana.value()).then()
        .statusCode(403).body("error.code", is("person_inactive"));

    given().when().get("/platform-admins").then().statusCode(200)
        .body("items.id", not(contains(ana.value())));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void revokesTheAdministrationWhileAnotherAdministratorRemains() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@c.test");
    PersonId bia = seeds.person(AccessSeeds.uniqueName("Bia"), "bia@c.test");
    seeds.platformAdmin(ana);
    seeds.platformAdmin(bia);

    given().when().delete("/platform-admins/" + ana.value()).then()
        .statusCode(204);

    given().when().get("/platform-admins").then().statusCode(200)
        .body("items.id", contains(bia.value()));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void refusesToRevokeTheLastAdministrator() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@d.test");
    seeds.platformAdmin(ana);

    given().when().delete("/platform-admins/" + ana.value()).then()
        .statusCode(409).body("error.code", is("last_platform_admin"))
        .body("error.message",
            is("Esta é a última pessoa que administra a plataforma"));

    given().when().get("/platform-admins").then().statusCode(200)
        .body("items.id", contains(ana.value()));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void letsTheAdministratorRevokeThemselvesWhenAnotherRemains() {
    String myId = given().when().get("/me").then().statusCode(200).extract()
        .path("id");
    identities.enroll(ROOT_LOGIN, new Profile("Root", "root@e.test"));
    identities.addToGroup(ROOT_LOGIN);
    seeds.platformAdmin(
        seeds.person(AccessSeeds.uniqueName("Ana"), "ana@e.test"));

    given().when().delete("/platform-admins/" + myId).then().statusCode(204);

    assertEquals(1, identities.group().size());
    assertFalse(identities.group().contains(ROOT_LOGIN));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void answersNotFoundForAnUnknownPerson() {
    given().when().put("/platform-admins/p-ghost").then().statusCode(404)
        .body("error.code", is("not_found"));
    given().when().delete("/platform-admins/p-ghost").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void answersServiceUnavailableWhenTheProviderFails() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@f.test");
    identities.failing(true);

    given().when().get("/platform-admins").then().statusCode(503)
        .body("error.code", is("identity_unavailable"));
    given().when().put("/platform-admins/" + ana.value()).then()
        .statusCode(503).body("error.code", is("identity_unavailable"));
    given().when().delete("/platform-admins/" + ana.value()).then()
        .statusCode(503).body("error.code", is("identity_unavailable"));
  }

  @Test
  @TestSecurity(user = "sub-gabi")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-gabi")},
      userinfo = @UserInfo(key = "name", value = "Gabi"))
  void forbidsWhoDoesNotAdministerThePlatform() {
    PersonId ana = seeds.person(AccessSeeds.uniqueName("Ana"), "ana@g.test");

    given().when().get("/platform-admins").then().statusCode(403)
        .body("error.code", is("forbidden"));
    given().when().put("/platform-admins/" + ana.value()).then()
        .statusCode(403).body("error.code", is("forbidden"));
    given().when().delete("/platform-admins/" + ana.value()).then()
        .statusCode(403).body("error.code", is("forbidden"));
    assertEquals(Set.of(), identities.group());
  }
}
