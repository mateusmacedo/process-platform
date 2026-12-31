package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.adapters.out.rest.HttpFieldChecker;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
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
class TaskGroupResourceTest extends ResourceTestBase {

  private static final String TASK = TASKS + "/r-1.token-1";

  @InjectMock
  HttpFieldChecker checker;

  private static FormField top() {
    return new FormField("f-top", "Código do pedido", FieldType.TEXT, false,
        List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(), Optional.empty(), Optional.of(new FieldCheck("c-1",
            "/v1/{valor}", CHECK_MESSAGE, FieldCheck.ALLOW)));
  }

  private static TaskForm groupForm() {
    FormField code = new FormField("s-code", "Código", FieldType.TEXT, false,
        List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(), Optional.empty(), Optional.of(new FieldCheck("c-1",
            "/v1/{valor}", CHECK_MESSAGE, FieldCheck.ALLOW)));
    FormField group = new FormField("g-members", "Sócios", FieldType.GROUP,
        false, List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(code));
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(group, top()), Map.of());
  }

  @BeforeEach
  void openATaskWithACheckedSubfield() {
    store("token-1", "b-1", groupForm(), 0);
  }

  private static Response decide(int rows) {
    List<Object> cells = new ArrayList<>();
    for (int at = 0; at < rows; at++) {
      cells.add(Map.of("s-code", "v-" + at));
    }
    return given().header("Idempotency-Key", UUID.randomUUID().toString())
        .contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values",
            Map.of("g-members", cells)))
        .when().post(TASK + "/decisions");
  }

  @Test
  void refusesTheRefusedCellByItsAddress() {
    when(checker.checkAll(any())).thenReturn(Uni.createFrom()
        .item(List.of(FieldVerdict.ACCEPTED, FieldVerdict.REFUSED)));

    decide(2).then().statusCode(422)
        .body("error.code", equalTo("field_check_refused"))
        .body("error.fields[0].name", equalTo("g-members/2/s-code"))
        .body("error.fields[0].message", equalTo(CHECK_MESSAGE));
  }

  @Test
  void theTypedValueOfACellTakesTheGroup() {
    ArgumentCaptor<FieldChecker.Request> asked = ArgumentCaptor
        .forClass(FieldChecker.Request.class);
    when(checker.check(any()))
        .thenReturn(Uni.createFrom().item(FieldVerdict.ACCEPTED));

    given().header("Idempotency-Key", UUID.randomUUID().toString())
        .contentType(ContentType.JSON)
        .body(Map.of("fieldId", "s-code", "value", "11", "groupId",
            "g-members"))
        .when().post(TASK + "/field-checks").then().statusCode(200)
        .body("result", equalTo("accepted"));

    verify(checker).check(asked.capture());
    assertEquals("g-members/s-code", asked.getValue().field().fieldId());
  }

  @Test
  void theSubfieldWithoutItsGroupIsNotChecked() {
    given().header("Idempotency-Key", UUID.randomUUID().toString())
        .contentType(ContentType.JSON)
        .body(Map.of("fieldId", "s-code", "value", "11")).when()
        .post(TASK + "/field-checks").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));

    verifyNoInteractions(checker);
  }

  @Test
  void aRowWithAProblemComesAsAFieldWithItsAddress() {
    given().header("Idempotency-Key", "k-bad").contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values",
            Map.of("g-members", List.of(Map.of("s-code", "9".repeat(201))))))
        .when().post(TASK + "/decisions").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.fields[0].name", equalTo("g-members/1/s-code"));
  }

  @Test
  void answersTooManyCheckedValuesAsAnInvalidRequest() {
    given().header("Idempotency-Key", "k-many").contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values",
            Map.of("g-members", distinct(50), "f-top", "one-more")))
        .when().post(TASK + "/decisions").then().statusCode(400)
        .body("error.code", equalTo("too_many_checked_values"));

    verifyNoInteractions(checker);
  }

  private static List<Object> distinct(int count) {
    List<Object> cells = new ArrayList<>();
    for (int at = 0; at < count; at++) {
      cells.add(Map.of("s-code", "v-" + at));
    }
    return cells;
  }
}
