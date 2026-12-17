package dev.playground.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import dev.playground.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.playground.access.core.domain.model.Permission;
import dev.playground.access.core.domain.model.PersonId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.quarkus.test.security.oidc.UserInfo;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.util.Map;
import org.junit.jupiter.api.Test;

@QuarkusTest
class PeopleResourceTest {

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryIdentityAdministration identities;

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

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void createsAPersonThePlatformAdministratorCanThenFind() {
    String name = AccessSeeds.uniqueName("Nova");
    String email = name.replace(' ', '.').toLowerCase() + "@example.com";

    String id = given().contentType(ContentType.JSON)
        .body(Map.of("email", email, "name", name)).when().post("/people")
        .then().statusCode(201).body("name", is(name))
        .body("email", is(email)).extract().path("id");

    given().queryParam("query", email).when().get("/people").then()
        .statusCode(200).body("items.id", contains(id));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void refusesToCreateAnInvalidPerson() {
    given().contentType(ContentType.JSON)
        .body(Map.of("email", "sem-arroba", "name", "Ana")).when()
        .post("/people").then().statusCode(400)
        .body("error.code", is("invalid_input"))
        .body("error.message", is("O e-mail informado não é válido"));
    given().contentType(ContentType.JSON)
        .body(Map.of("email", "ana@example.com", "name", " ")).when()
        .post("/people").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    given().contentType(ContentType.JSON).body(Map.of("name", "Ana")).when()
        .post("/people").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void answersConflictWhenTheProviderAlreadyHasTheEmail() {
    String email = AccessSeeds.uniqueName("dup").replace(' ', '.')
        + "@example.com";
    Map<String, String> body = Map.of("email", email, "name", "Dup");
    given().contentType(ContentType.JSON).body(body).when().post("/people")
        .then().statusCode(201);

    given().contentType(ContentType.JSON).body(body).when().post("/people")
        .then().statusCode(409).body("error.code", is("identity_exists"));
  }

  @Test
  @TestSecurity(user = "sub-root", roles = "platform-admins")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-root")},
      userinfo = @UserInfo(key = "name", value = "Root"))
  void answersServiceUnavailableWhenTheProviderFails() {
    seeds.reset();
    identities.failing(true);
    try {
      given().contentType(ContentType.JSON)
          .body(Map.of("email", "fora@example.com", "name", "Fora")).when()
          .post("/people").then().statusCode(503)
          .body("error.code", is("identity_unavailable"));
    } finally {
      identities.failing(false);
    }
  }

  @Test
  @TestSecurity(user = "sub-gabi")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
          @Claim(key = "sub", value = "sub-gabi")},
      userinfo = @UserInfo(key = "name", value = "Gabi"))
  void forbidsCreatingAPersonWhoDoesNotAdministerThePlatform() {
    seeds.member(seeds.workspace(AccessSeeds.uniqueName("Equipe")), me(),
        Permission.MEMBERS_MANAGE);

    given().contentType(ContentType.JSON)
        .body(Map.of("email", "x@example.com", "name", "X")).when()
        .post("/people").then().statusCode(403)
        .body("error.code", is("forbidden"));
  }
}
