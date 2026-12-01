package dev.playground.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.PersonId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.quarkus.test.security.oidc.UserInfo;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

@QuarkusTest
class PeopleResourceTest {

  @Inject
  AccessSeeds seeds;

  @Test
  void rejectsRequestsWithoutAToken() {
    given().queryParam("query", "ana").when().get("/people").then()
        .statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void findsPeopleByNameOrEmailForThePlatformAdmin() {
    String name = AccessSeeds.uniqueName("Pessoa");
    String email = name.replace(' ', '.').toLowerCase() + "@example.com";
    PersonId person = seeds.person(name, email);

    given().queryParam("query", email.toUpperCase()).when().get("/people")
        .then().statusCode(200).body("items.id", contains(person.value()))
        .body("items[0].name", is(name)).body("items[0].email", is(email))
        .body("nextCursor", nullValue());
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void refusesAnEmptySearch() {
    given().queryParam("query", "  ").when().get("/people").then()
        .statusCode(400).body("error.code", is("invalid_input"))
        .body("error.message", is("Informe um nome ou e-mail para buscar"));
  }

  @Test
  @TestSecurity(user = "sub-gabi")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-gabi")},
      userinfo = @UserInfo(key = "name", value = "Gabi"))
  void letsWhoManagesMembersSearch() {
    String name = AccessSeeds.uniqueName("Colega");
    seeds.person(name);
    seeds.member(seeds.workspace(AccessSeeds.uniqueName("Equipe")), me(),
        Permission.MEMBERS_MANAGE);

    given().queryParam("query", name).when().get("/people").then()
        .statusCode(200).body("items.name", contains(name));
  }

  @Test
  @TestSecurity(user = "sub-hugo")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-hugo")},
      userinfo = @UserInfo(key = "name", value = "Hugo"))
  void forbidsWhoDoesNotManageMembers() {
    seeds.member(seeds.workspace(AccessSeeds.uniqueName("Equipe")), me(),
        Permission.BOARDS_READ);

    given().queryParam("query", "ana").when().get("/people").then()
        .statusCode(403).body("error.code", is("forbidden"));
  }

  private static PersonId me() {
    return new PersonId(
        given().when().get("/me").then().statusCode(200).extract().path("id"));
  }
}
