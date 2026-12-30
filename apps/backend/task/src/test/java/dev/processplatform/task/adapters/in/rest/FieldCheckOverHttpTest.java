package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

/**
 * A conferência com o cliente REST e o cliente OIDC de verdade: o segredo, o
 * token de máquina e o veredito chegam por HTTP do {@link FakeWorkerServer}.
 */
@QuarkusTest
@TestProfile(FakeWorkerProfile.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class FieldCheckOverHttpTest extends ResourceTestBase {

  private static final String TASK = TASKS + "/r-1.token-1";
  private static final String GOOD_VALUE = "11";

  @BeforeEach
  void openATaskWithACheckedField() {
    store("token-1", "b-1", checkedForm(), 0);
  }

  private static Response check(String value) {
    return check(UUID.randomUUID().toString(), value);
  }

  private static Response check(String key, String value) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON)
        .body(Map.of("fieldId", "f-cnpj", "value", value)).when()
        .post(TASK + "/field-checks");
  }

  private static Response decide(String value) {
    return given().header("Idempotency-Key", "k-1")
        .contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values", Map.of("f-cnpj", value)))
        .when().post(TASK + "/decisions");
  }

  @Test
  void answersTheVerdictOfTheWorker() {
    check(FakeWorkerServer.REFUSED_VALUE).then().statusCode(200)
        .body("result", equalTo("refused"))
        .body("message", equalTo(CHECK_MESSAGE));

    check(GOOD_VALUE).then().statusCode(200).body("result",
        equalTo("accepted"));
  }

  @Test
  void refusesTheDecisionThatTheWorkerRefuses() {
    decide(FakeWorkerServer.REFUSED_VALUE).then().statusCode(422)
        .body("error.code", equalTo("field_check_refused"));
  }

  @Test
  void decidesWithoutMarksWhenTheWorkerAccepts() {
    decide(GOOD_VALUE).then().statusCode(202).body("decision",
        not(hasKey("uncheckedFields")));
  }
}
