package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.ProcessData.Field;
import dev.processplatform.task.core.domain.model.ProcessData.Step;
import dev.processplatform.task.core.domain.model.ProcessData.Subfield;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPresentation;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/** O que a pessoa lê na tarefa além do formulário. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskBriefResourceTest extends ResourceTestBase {

  private static final String TASK_PATH = TASKS + "/r-1.token-1";
  private static final TaskId TASK_ID = new TaskId("r-1.token-1");

  private static TaskForm presentedForm() {
    TaskForm form = approvalForm();
    return new TaskForm(form.kind(), form.resolution(), form.choices(),
        form.exceptions(), form.fields(), form.initialValues(), form.item(),
        form.description(),
        new TaskPresentation(Optional.of("Compra de Notebook"),
            Optional.of("Confira o orçamento."),
            Optional.of("Compra decidida")));
  }

  private static Field field(String id, String type, Object value) {
    return new Field(id, "Rótulo " + id, type, Optional.empty(), List.of(),
        value);
  }

  private static Field costs() {
    return new Field("f-costs", "Centros de custo", "group",
        Optional.empty(), List.of(new Subfield("s-area", "Área", "text")),
        List.of(Map.of("s-area", "TI")));
  }

  private void storeWith(ProcessData data) {
    store("token-1", "b-1", approvalForm(), 0);
    tasks.putProcessData(WORKSPACE, TASK_ID, data);
  }

  private static ProcessData orderData(int omittedFields) {
    return new ProcessData(List.of(),
        List.of(new Step("n-order", "Registrar pedido",
            List.of(field("f-item", "text", "Notebook"), costs()))),
        omittedFields);
  }

  @Test
  void showsTheSubjectTheInstructionsAndTheExpectedResult() {
    store("token-1", "b-1", presentedForm(), 0);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("subject", equalTo("Compra de Notebook"))
        .body("instructions", equalTo("Confira o orçamento."))
        .body("expectedResult", equalTo("Compra decidida"))
        .body("stepName", equalTo("Aprovar compra"));
  }

  @Test
  void showsTheSubjectInTheList() {
    store("token-1", "b-1", presentedForm(), 0);

    given().when().get(TASKS).then().statusCode(200)
        .body("items.subject", contains("Compra de Notebook"));
  }

  @Test
  void showsTheNameOfTheStepAsTheSubjectOfATaskWithoutOne() {
    store("token-1", "b-1", approvalForm(), 0);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("subject", equalTo("Aprovar compra"))
        .body("instructions", nullValue())
        .body("expectedResult", nullValue());
  }

  @Test
  void showsWhatEachStepLeftInTheDetail() {
    storeWith(orderData(0));

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("processData.inputs", empty())
        .body("processData.steps.step", contains("n-order"))
        .body("processData.steps[0].name", equalTo("Registrar pedido"))
        .body("processData.steps[0].fields.id", contains("f-item", "f-costs"))
        .body("processData.steps[0].fields[0].label",
            equalTo("Rótulo f-item"))
        .body("processData.steps[0].fields[0].value", equalTo("Notebook"))
        .body("processData.steps[0].fields[0]", not(hasKey("itemType")))
        .body("processData.steps[0].fields[0]", not(hasKey("fields")))
        .body("processData.steps[0].fields[1].fields.id", contains("s-area"))
        .body("processData.steps[0].fields[1].value[0].'s-area'",
            equalTo("TI"))
        .body("processData.omittedFields", equalTo(0));
  }

  @Test
  void showsHowManyFieldsWereCut() {
    storeWith(orderData(3));

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("processData.omittedFields", equalTo(3));
  }

  @Test
  void leavesTheProcessDataOutOfATaskThatHasNone() {
    store("token-1", "b-1", approvalForm(), 0);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("$", not(hasKey("processData")));
  }

  @Test
  void leavesTheProcessDataOutOfTheList() {
    storeWith(orderData(0));

    given().when().get(TASKS).then().statusCode(200)
        .body("items[0].taskId", equalTo("r-1.token-1"))
        .body("items[0]", not(hasKey("processData")));
  }

  @Test
  void leavesTheProcessDataOutOfTheAnswerOfACommand() {
    storeWith(orderData(0));

    given().header("Idempotency-Key", "k-claim").when()
        .post(TASK_PATH + "/claims").then().statusCode(200)
        .body("taskId", equalTo("r-1.token-1"))
        .body("$", not(hasKey("processData")));
  }
}
