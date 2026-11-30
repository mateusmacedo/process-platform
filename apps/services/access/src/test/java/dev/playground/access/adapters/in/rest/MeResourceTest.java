package dev.playground.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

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
class MeResourceTest {

  @Inject
  AccessSeeds seeds;

  @Test
  void rejectsRequestsWithoutAToken() {
    given().when().get("/me").then().statusCode(401);
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "sub", value = "sub-ana")},
      userinfo = {@UserInfo(key = "name", value = "Ana"),
          @UserInfo(key = "email", value = "ana@example.com")})
  void registersThePersonAndKeepsTheSameIdOnTheNextCall() {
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
          @Claim(key = "sub", value = "sub-root")},
      userinfo = {@UserInfo(key = "email", value = "root@example.com")})
  void tellsWhoAdministersThePlatform() {
    given().when().get("/me").then().statusCode(200)
        .body("platformAdmin", is(true)).body("name", is(""))
        .body("email", is("root@example.com"));
  }

  @Test
  @TestSecurity(user = "sub-hugo")
  @OidcSecurity(
      claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
          @Claim(key = "sub", value = "sub-hugo")},
      userinfo = {@UserInfo(key = "name", value = "Hugo")})
  void listsTheWorkspacesWhereThePersonIsAMember() {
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
}
