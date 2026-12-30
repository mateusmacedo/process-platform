package dev.processplatform.access.adapters.in.rest;

import org.junit.jupiter.api.AfterEach;
import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;

@QuarkusTest
class MeResourceTest {

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryIdentityAdministration identities;

  @AfterEach
  void leaveAWorkingProvider() {
    seeds.reset();
  }

  @Test
  void rejectsRequestsWithoutAToken() {
    given().when().get("/me").then().statusCode(401);
  }

  @Test
  void rejectsTheChoiceOfAWorkspaceWithoutAToken() {
    given().when().put("/me/recent-workspaces/w-1").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "sub", value = "sub-ana")})
  void registersThePersonAndKeepsTheSameIdOnTheNextCall() {
    seeds.atTheProvider("sub-ana", "Ana", "ana@example.com");
    String id = given().when().get("/me").then().statusCode(200)
        .body("name", is("Ana")).body("email", is("ana@example.com"))
        .body("platformAdmin", is(false)).body("id", not(emptyString()))
        .extract().path("id");

    given().when().get("/me").then().statusCode(200).body("id", is(id));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "sub", value = "sub-root")})
  void tellsWhoAdministersThePlatform() {
    seeds.atTheProvider("sub-root", "", "root@example.com");
    given().when().get("/me").then().statusCode(200)
        .body("platformAdmin", is(true)).body("name", is(""))
        .body("email", is("root@example.com"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "sub", value = "sub-root")})
  void listsEveryWorkspaceByNameAsAdministratorForThePlatformAdmin() {
    seeds.atTheProvider("sub-root", "Root", "");
    String name = AccessSeeds.uniqueName("Sem membros");
    seeds.workspace(name);

    List<String> names = given().when().get("/me").then().statusCode(200)
        .body("workspaces.name", hasItem(name))
        .body("workspaces.find { it.name == '" + name + "' }.permissions",
            hasSize(Permission.all().size()))
        .extract().path("workspaces.name");

    List<String> byName = names.stream()
        .sorted(Comparator.comparing(each -> each.toLowerCase(Locale.ROOT)))
        .toList();
    assertEquals(byName, names);
  }

  @Test
  @TestSecurity(user = "sub-hugo")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "sub", value = "sub-hugo")})
  void listsTheWorkspacesWhereThePersonIsAMember() {
    seeds.atTheProvider("sub-hugo", "Hugo", "");
    String id = given().when().get("/me").then().statusCode(200)
        .body("workspaces", empty()).extract().path("id");
    String name = AccessSeeds.uniqueName("Equipe");
    seeds.member(seeds.workspace(name), new PersonId(id),
        Permission.TASKS_READ);

    given().when().get("/me").then().statusCode(200)
        .body("workspaces.name", contains(name))
        .body("workspaces[0].permissions", contains("tasks:read"));
  }

  @Test
  void reportsHealth() {
    given().when().get("/health").then().statusCode(200)
        .body("status", is("UP"));
  }

  @Test
  @TestSecurity(user = "sub-bia")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-bia")})
  void readsTheProviderOnlyOnMeAfterTheFirstAccess() {
    seeds.atTheProvider("sub-bia", "Bia", "bia@example.com");
    ExternalIdentity bia = new ExternalIdentity(AccessSeeds.ISSUER, "sub-bia");
    int before = identities.profileReads(bia);

    given().when().get("/me").then().statusCode(200).body("name", is("Bia"));
    assertEquals(before + 1, identities.profileReads(bia));

    given().when().get("/workspaces").then().statusCode(200);
    assertEquals(before + 1, identities.profileReads(bia));

    seeds.atTheProvider("sub-bia", "Beatriz", "bia@example.com");
    given().when().get("/me").then().statusCode(200)
        .body("name", is("Beatriz"));
    assertEquals(before + 2, identities.profileReads(bia));
  }

  @Test
  @TestSecurity(user = "sub-caio")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-caio")})
  void answersTheStoredProfileWhenTheProviderIsDown() {
    seeds.atTheProvider("sub-caio", "Caio", "caio@example.com");
    given().when().get("/me").then().statusCode(200);
    identities.failing(true);

    given().when().get("/me").then().statusCode(200).body("name", is("Caio"));
  }

  @Test
  @TestSecurity(user = "sub-duda")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-duda")})
  void registersNobodyWhenTheProviderIsDownOnTheFirstAccess() {
    identities.failing(true);

    given().when().get("/me").then().statusCode(503)
        .body("error.code", is("identity_unavailable"));
  }
}
