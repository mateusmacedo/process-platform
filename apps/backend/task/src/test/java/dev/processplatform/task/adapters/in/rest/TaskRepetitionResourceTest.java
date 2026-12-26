package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.task.core.domain.model.TaskForm;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/** A instância da etapa que se repete, no detalhe da tarefa. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskRepetitionResourceTest extends ResourceTestBase {

  private static final String TASK_PATH = TASKS + "/r-1.token-1";

  private static TaskForm formOf(StepInstance instance) {
    TaskForm form = approvalForm();
    return new TaskForm(form.kind(), form.resolution(), form.choices(),
        form.exceptions(), form.fields(), form.initialValues(), form.item(),
        form.description(), form.presentation(), Optional.of(instance));
  }

  @Test
  void showsTheInstanceAndTheItemItResolves() {
    store("token-1", "b-1",
        formOf(new StepInstance(StepRepetition.Mode.PARALLEL, 2, 3,
            Map.of("nome", "Gráfica Sul"))),
        0);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("repetition.mode", equalTo("parallel"))
        .body("repetition.loopCounter", equalTo(2))
        .body("repetition.instancesToGenerate", equalTo(3))
        .body("repetition.item.nome", equalTo("Gráfica Sul"));
  }

  @Test
  void showsTheInstanceWithoutItem() {
    store("token-1", "b-1",
        formOf(new StepInstance(StepRepetition.Mode.SEQUENTIAL, 1, 3, null)),
        0);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("repetition.mode", equalTo("sequential"))
        .body("repetition.item", nullValue());
  }

  @Test
  void leavesTheRepetitionOutOfTheTaskOfAStepThatHappensOnce() {
    store("token-1", "b-1", approvalForm(), 0);

    given().when().get(TASK_PATH).then().statusCode(200)
        .body("$", not(hasKey("repetition")));
  }
}
