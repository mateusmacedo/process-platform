package dev.processplatform.access.adapters.in.rest;

import org.junit.jupiter.api.BeforeEach;
import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import jakarta.inject.Inject;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.List;

import org.jose4j.jwt.JwtClaims;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@TestProfile(OtherClaimPathProfile.class)
class OtherClaimPathTest {

  @Inject
  InMemoryIdentityAdministration identities;

  @BeforeEach
  void knowThePersonAtTheProvider() {
    identities.enroll(
        new ExternalIdentity(FakeIdentityProvider.ISSUER,
            FakeIdentityProvider.SUBJECT),
        new Profile("Keycloak User", "user@example.com"));
  }

  @Test
  void acceptsATokenWithOnlyTheSignInScopeAndNoProfileEndpoint() {
    JwtClaims claims = FakeIdentityProvider.validClaims(List.of());
    claims.setClaim("scope", "aws.cognito.signin.user.admin");

    given().auth().oauth2(FakeIdentityProvider.sign(claims)).when().get("/me")
        .then().statusCode(200).body("name", is("Keycloak User"))
        .body("email", is("user@example.com"));
  }

  @Test
  void recognizesThePlatformGroupAtTheConfiguredClaimPath() {
    String token = FakeIdentityProvider
        .sign(FakeIdentityProvider.validClaims(List.of("platform-admins")));

    given().auth().oauth2(token).when().get("/me").then().statusCode(200)
        .body("platformAdmin", is(true)).body("name", is("Keycloak User"));
  }

  @Test
  void doesNotGrantThePlatformGroupWhenThePersonIsNotInIt() {
    String token = FakeIdentityProvider
        .sign(FakeIdentityProvider.validClaims(List.of("other-group")));

    given().auth().oauth2(token).when().get("/me").then().statusCode(200)
        .body("platformAdmin", is(false));
  }

  @Test
  void ignoresTheGroupsAtAnotherClaimPath() {
    JwtClaims claims = FakeIdentityProvider.validClaims(List.of());
    claims.setStringListClaim("cognito:groups", List.of("platform-admins"));

    given().auth().oauth2(FakeIdentityProvider.sign(claims)).when().get("/me")
        .then()
        .statusCode(200).body("platformAdmin", is(false));
  }

  @Test
  void rejectsATokenFromAnotherClient() {
    JwtClaims claims = FakeIdentityProvider
        .validClaims(List.of("platform-admins"));
    claims.setClaim("azp", "another-client");

    given().auth().oauth2(FakeIdentityProvider.sign(claims)).when().get("/me")
        .then()
        .statusCode(401);
  }

  @Test
  void rejectsATokenWithAnotherTokenUse() {
    JwtClaims claims = FakeIdentityProvider
        .validClaims(List.of("platform-admins"));
    claims.setClaim("typ", "ID");

    given().auth().oauth2(FakeIdentityProvider.sign(claims)).when().get("/me")
        .then()
        .statusCode(401);
  }

  @Test
  void rejectsATokenWithoutTheTokenUseClaim() {
    JwtClaims claims = FakeIdentityProvider
        .validClaims(List.of("platform-admins"));
    claims.unsetClaim("typ");

    given().auth().oauth2(FakeIdentityProvider.sign(claims)).when().get("/me")
        .then()
        .statusCode(401);
  }

  @Test
  void rejectsAnExpiredToken() {
    JwtClaims claims = FakeIdentityProvider
        .validClaims(List.of("platform-admins"));
    claims.setExpirationTimeMinutesInTheFuture(-5);

    given().auth().oauth2(FakeIdentityProvider.sign(claims)).when().get("/me")
        .then()
        .statusCode(401);
  }

  @Test
  void rejectsATokenSignedWithAnotherKey() {
    String token = FakeIdentityProvider.signWithAnotherKey(
        FakeIdentityProvider.validClaims(List.of("platform-admins")));

    given().auth().oauth2(token).when().get("/me").then().statusCode(401);
  }
}
