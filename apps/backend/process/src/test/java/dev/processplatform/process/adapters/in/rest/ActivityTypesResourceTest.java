package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ActivityTypesResourceTest extends ResourceTestBase {

  private static final String ACTIVITY_TYPES = WS + "/activity-types";

  @Test
  void answersEachVersionOfTheCatalogWithItsFields() {
    given().get(ACTIVITY_TYPES).then().statusCode(200)
        .body("items", hasSize(4))
        .body("items.name",
            equalTo(List.of("email.send", "http.operation", "http.request",
                "soap.call")))
        .body("items.find { it.name == 'http.request' }.version", equalTo(1))
        .body("items.find { it.name == 'http.request' }.category",
            equalTo("request"))
        .body("items.find { it.name == 'http.request' }.connectionType",
            equalTo("http"))
        .body("items.find { it.name == 'http.request' }.safeToRepeat",
            equalTo(false))
        .body("items.find { it.name == 'http.request' }.retry.maximumAttempts",
            equalTo(5))
        .body("items.find { it.name == 'http.request' }.input.required",
            equalTo(List.of("method", "path")))
        .body("items.find { it.name == 'email.send' }.category",
            equalTo("message"))
        .body("items.find { it.name == 'email.send' }.output.properties"
            + ".messageId.type", equalTo("string"));
  }

  @Test
  void saysWhichActivityTakesItsFieldsFromTheOperationOfTheBlock() {
    given().get(ACTIVITY_TYPES).then().statusCode(200)
        .body("items.contract",
            equalTo(Arrays.asList(null, "operation", null, "operation")))
        .body("items[1].input.required", hasSize(0))
        .body("items[1].output.required", hasSize(0));
  }

  @Test
  void answersTheEmbeddedInterfacesWithEachActivityAsAnOperation() {
    String request = "interfaces[0].operations.find "
        + "{ it.id == 'http.request.v1' }";

    given().get(ACTIVITY_TYPES).then().statusCode(200)
        .body("interfaces.id",
            equalTo(List.of("catalog.activities.v1", "platform.messages.v1")))
        .body("interfaces[0].name", equalTo("Atividades do catálogo"))
        .body("interfaces[0].operations.id",
            equalTo(List.of("email.send.v1", "http.request.v1")))
        .body(request + ".name", equalTo("Requisição HTTP"))
        .body(request + ".input.required", equalTo(List.of("method", "path")))
        .body(request + ".output.properties.status.type", equalTo("number"))
        .body(request + ".errors", hasItem("http_client_error"))
        .body("interfaces[1].operations", hasSize(0));
  }

  @Test
  void refusesAPersonWithoutThePermissionToRead() {
    grant(List.of("workspace:manage"));

    given().get(ACTIVITY_TYPES).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }
}
