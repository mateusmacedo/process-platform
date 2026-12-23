package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.task.adapters.out.rest.HttpFieldChecker;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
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
  private static final String MESSAGE = "CNPJ não encontrado";

  @InjectMock
  HttpFieldChecker checker;

  @BeforeEach
  void openATaskWithACheckedField() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(new FormField("f-cnpj", "CNPJ", FieldType.TEXT, true,
            List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
            List.of(), Optional.empty(),
            Optional.of(new FieldCheck("c-1", "/v1/{valor}", MESSAGE,
                FieldCheck.ALLOW))),
            new FormField("f-code", "Código", FieldType.TEXT, false, List.of(),
                Optional.empty(), Optional.empty(), Optional.empty(),
                List.of(), Optional.empty(), Optional.of(new FieldCheck("c-1",
                    "/v1/{valor}", "Código inexistente", FieldCheck.BLOCK)))),
        Map.of());
    store("token-1", "b-1", form, 0, TaskAssignee.anyone(), Optional.empty());
  }

  private void answer(FieldVerdict verdict) {
    when(checker.check(any())).thenReturn(Uni.createFrom().item(verdict));
  }

  private static Response check(String value) {
    return given().contentType(ContentType.JSON)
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
        .body("fields[0].check.message", equalTo(MESSAGE))
        .body("fields[0].check.whenUnavailable", equalTo("allow"));
  }

  @Test
  void answersTheDesignedMessageOnlyWhenTheValueIsRefused() {
    answer(FieldVerdict.REFUSED);
    check("11").then().statusCode(200).body("result", equalTo("refused"))
        .body("message", equalTo(MESSAGE));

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
        .body("error.message", equalTo(MESSAGE))
        .body("error.fields[0].name", equalTo("f-cnpj"))
        .body("error.fields[0].message", equalTo(MESSAGE));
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
}
