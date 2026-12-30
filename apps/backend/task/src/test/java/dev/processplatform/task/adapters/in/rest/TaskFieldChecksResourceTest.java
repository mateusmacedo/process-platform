package dev.processplatform.task.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.adapters.out.rest.HttpFieldChecker;
import dev.processplatform.task.core.TaskError;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskFieldChecksResourceTest extends ResourceTestBase {

  private static final String TASK = TASKS + "/r-1.token-1";

  @InjectMock
  HttpFieldChecker checker;

  @BeforeEach
  void openATaskWithACheckedField() {
    store("token-1", "b-1", checkedForm(), 0);
  }

  private void answer(FieldVerdict verdict) {
    when(checker.check(any())).thenReturn(Uni.createFrom().item(verdict));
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

  private static Response decide() {
    return given().header("Idempotency-Key", "k-1")
        .contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values", Map.of("f-cnpj", "11")))
        .when().post(TASK + "/decisions");
  }

  @Test
  void showsTheCheckOfTheField() {
    given().when().get(TASK).then().statusCode(200)
        .body("fields[0].check.message", equalTo(CHECK_MESSAGE))
        .body("fields[0].check.whenUnavailable", equalTo("allow"));
  }

  @Test
  void answersTheDesignedMessageOnlyWhenTheValueIsRefused() {
    answer(FieldVerdict.REFUSED);
    check("11").then().statusCode(200).body("result", equalTo("refused"))
        .body("message", equalTo(CHECK_MESSAGE));

    answer(FieldVerdict.UNAVAILABLE);
    check("11").then().statusCode(200).body("result", equalTo("unavailable"))
        .body("message", nullValue());
  }

  @Test
  void refusesAnEmptyValueWithoutAsking() {
    check("").then().statusCode(400).body("error.code",
        equalTo("invalid_input"));

    verifyNoInteractions(checker);
  }

  @Test
  void refusesTheDecisionWithTheRefusedField() {
    answer(FieldVerdict.REFUSED);

    decide().then().statusCode(422)
        .body("error.code", equalTo("field_check_refused"))
        .body("error.message", equalTo(CHECK_MESSAGE))
        .body("error.fields[0].name", equalTo("f-cnpj"))
        .body("error.fields[0].message", equalTo(CHECK_MESSAGE));
  }

  @Test
  void recordsTheFieldThatPassedWithoutAnswerAndRepeatsWithoutAsking() {
    answer(FieldVerdict.UNAVAILABLE);
    decide().then().statusCode(202).body("decision.uncheckedFields[0]",
        equalTo("f-cnpj"));

    answer(FieldVerdict.REFUSED);
    decide().then().statusCode(202).body("decision.uncheckedFields[0]",
        equalTo("f-cnpj"));
  }

  @Test
  void omitsTheMarkWhenEveryFieldWasChecked() {
    answer(FieldVerdict.ACCEPTED);

    decide().then().statusCode(202).body("decision",
        not(hasKey("uncheckedFields")));
  }

  @Test
  void answersTooManyRequestsWhenTheLimitIsReached() {
    when(checker.check(any())).thenReturn(
        Uni.createFrom().failure(TaskError.tooManyChecks("limite")));

    check("11").then().statusCode(429).body("error.code",
        equalTo("too_many_checks"));
    decide().then().statusCode(429);
  }

  @Test
  void refusesTheDecisionOfABlockingFieldWithoutAnswer() {
    answer(FieldVerdict.UNAVAILABLE);

    given().header("Idempotency-Key", "k-2").contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values",
            Map.of("f-cnpj", "11", "f-code", "22")))
        .when().post(TASK + "/decisions").then().statusCode(409)
        .body("error.code", equalTo("field_check_unavailable"))
        .body("error.fields[0].name", equalTo("f-code"));
  }

  @Test
  void refusesACheckWithoutTheIdempotencyKeyWithoutAsking() {
    given().contentType(ContentType.JSON)
        .body(Map.of("fieldId", "f-cnpj", "value", "11")).when()
        .post(TASK + "/field-checks").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));

    verifyNoInteractions(checker);
  }

  @Test
  void refusesAKeyShortEnoughToBeGuessedWithoutAsking() {
    check("k".repeat(21), "11").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.fields[0].message",
            equalTo("Envie uma Idempotency-Key aleatória, de 22 a 128"
                + " caracteres."));

    verifyNoInteractions(checker);
  }

  @Test
  void acceptsAKeyOfTheMinimumLength() {
    answer(FieldVerdict.ACCEPTED);

    check("k".repeat(22), "11").then().statusCode(200).body("result",
        equalTo("accepted"));
  }

  @Test
  void aRepeatedCheckAsksOnceAndAnswersTheFirstVerdict() {
    String key = UUID.randomUUID().toString();
    answer(FieldVerdict.ACCEPTED);
    check(key, "11").then().statusCode(200).body("result",
        equalTo("accepted"));

    answer(FieldVerdict.REFUSED);
    check(key, "11").then().statusCode(200)
        .body("result", equalTo("accepted"))
        .body("message", nullValue());

    verify(checker, times(1)).check(any());
  }

  @Test
  void theSameKeyWithAnotherValueIsRefusedWithoutAsking() {
    String key = UUID.randomUUID().toString();
    answer(FieldVerdict.ACCEPTED);
    check(key, "11").then().statusCode(200);

    check(key, "22").then().statusCode(409).body("error.code",
        equalTo("idempotency_key_reused"));

    verify(checker, times(1)).check(any());
  }

  @Test
  void logsAndMeasuresTheRecognisedRepetitionWithoutKeyOrValue() {
    String key = UUID.randomUUID().toString();
    answer(FieldVerdict.ACCEPTED);
    check(key, "11222333000181").then().statusCode(200);
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      check(key, "11222333000181").then().statusCode(200);

      List<String> replayed = measures.of("ReplayedRequests");
      assertEquals(1, replayed.size());
      assertFalse(replayed.getFirst().contains(key), replayed.getFirst());
      assertTrue(log.text().contains("Request replayed operation="),
          log.text());
      assertTrue(log.text().contains("checkTaskField"), log.text());
      assertFalse(
          log.text().contains(key) || log.text().contains("11222333000181"),
          log.text());
    } finally {
      log.stop();
    }
  }

  @Test
  void logsAndMeasuresTheVerdictItCouldNotKeepWithoutKeyOrValue() {
    String key = UUID.randomUUID().toString();
    answer(FieldVerdict.ACCEPTED);
    fieldCheckReceipts.failWrites(new IllegalStateException("put"));
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      check(key, "11222333000181").then().statusCode(200).body("result",
          equalTo("accepted"));

      assertEquals(1, measures.of("UnkeptFieldVerdicts").size());
      assertTrue(log.text().contains(
          "Field verdict answered without keeping it operation=checkTaskField"),
          log.text());
      assertFalse(
          log.text().contains(key) || log.text().contains("11222333000181"),
          log.text());
    } finally {
      log.stop();
      fieldCheckReceipts.clear();
    }
  }

  @Test
  void keepsTheReceiptUnderSomethingElseThanTheSentKey() {
    String key = UUID.randomUUID().toString();
    answer(FieldVerdict.ACCEPTED);

    check(key, "11").then().statusCode(200);

    assertEquals(1, fieldCheckReceipts.kept().size());
    ReceiptScope kept = fieldCheckReceipts.kept().keySet().iterator().next();
    assertNotEquals(key, kept.key().value());
  }

  @Test
  void keepsTheRequestHashBoundToTheSentKey() {
    answer(FieldVerdict.ACCEPTED);

    check(UUID.randomUUID().toString(), "11").then().statusCode(200);
    check(UUID.randomUUID().toString(), "11").then().statusCode(200);

    assertEquals(2, fieldCheckReceipts.kept().values().stream()
        .map(Receipt::requestHash).distinct().count());
  }
}
