package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskState;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskEndingsResourceTest extends ResourceTestBase {

  private static final String TASK = TASKS + "/r-1.token-1";
  private static final String REFUSAL = "Preencha o campo Valor.";

  /** A atividade automática que uma pessoa resolve, com duas exceções. */
  private static TaskForm automatedForm() {
    return new TaskForm(StepKind.AUTOMATED_TASK, Resolution.COMPLETE,
        List.of(),
        List.of(new ExceptionOption("e-ask", "Pedir dados", false),
            new ExceptionOption("e-cancel", "Cancelar", true)),
        List.of(), Map.of());
  }

  private void refuse(HumanTask task) {
    tasks.put(WORKSPACE, new HumanTask(task.id(), task.workspace(),
        task.run(), task.activation(), task.card(), task.board(),
        task.process(), task.step(), task.stepName(), task.form(),
        TaskState.OPEN, task.runPause(), Optional.empty(), task.openedAt(),
        task.revision(), Optional.of(REFUSAL)));
  }

  @Test
  void showsTheKindTheMarkOfEachExceptionAndTheRefusalOfTheProcess() {
    refuse(store("token-1", "b-1", automatedForm(), 0));

    given().when().get(TASK).then().statusCode(200)
        .body("nodeKind", equalTo("automated-task"))
        .body("exceptions.id", contains("e-ask", "e-cancel"))
        .body("exceptions.interrupting", contains(false, true))
        .body("rejection", equalTo(REFUSAL));
  }

  @Test
  void showsNoRefusalWhenTheProcessDidNotRefuse() {
    store("token-1", "b-1", automatedForm(), 0);

    given().when().get(TASK).then().statusCode(200)
        .body("rejection", nullValue());
  }

  @Test
  void keepsTheTaskOpenAfterTheExceptionThatLeavesTheStepOpen() {
    store("token-1", "b-1", automatedForm(), 0);

    given().header("Idempotency-Key", "k-ask").contentType(ContentType.JSON)
        .body("{\"action\":\"raise\",\"exception\":\"e-ask\"}").when()
        .post(TASK + "/decisions").then().statusCode(202)
        .body("state", equalTo("open"))
        .body("decision.exception", equalTo("e-ask"));
    given().when().get(TASK).then().statusCode(200)
        .body("state", equalTo("open"));
  }
}
