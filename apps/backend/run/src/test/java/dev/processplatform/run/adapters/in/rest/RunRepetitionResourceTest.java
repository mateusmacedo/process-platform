package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.core.domain.model.TaskForm;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/** A instância da etapa que se repete, na execução e no incidente. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class RunRepetitionResourceTest extends ResourceTestBase {

  private static final String INCIDENTS = "/v1/workspaces/w-1/incidents";

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private static TaskForm formOf(Optional<StepInstance> instance) {
    return new TaskForm(TaskForm.StepKind.APPROVAL, TaskForm.Resolution.CHOOSE,
        List.of(new TaskForm.Option("approved", "Aprovado")), List.of(),
        List.of(), Map.of(), Optional.empty(), Optional.empty(),
        TaskBriefing.NONE, instance);
  }

  private static TaskForm perSupplier() {
    return formOf(Optional.of(new StepInstance(Mode.PARALLEL, 2, 3,
        Map.of("nome", "Gráfica Sul"))));
  }

  private void project(InterpreterEffect effect) {
    runs.put(WORKSPACE,
        store("r-1", "c-1", 0).project(effect, bySystem("evt-1")).state());
  }

  private void openTask(TaskForm form) {
    project(new InterpreterEffect.StepOpened(new ActivationId("token-1"),
        "n-ok", "Aprovar", form, Optional.empty(), Optional.empty()));
  }

  private void expireTask(TaskForm form) {
    project(new InterpreterEffect.IncidentOpened(new IncidentId("incident-1"),
        new ActivationId("token-1"), "n-ok", "Aprovar",
        Incident.Cause.TASK_EXPIRED, Optional.empty(), Optional.of(form)));
  }

  @Test
  void showsTheInstanceOfTheOpenTask() {
    openTask(perSupplier());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].repetition.mode", is("parallel"))
        .body("activations[0].repetition.loopCounter", is(2))
        .body("activations[0].repetition.instancesToGenerate", is(3))
        .body("activations[0].repetition.item.nome", is("Gráfica Sul"));
  }

  @Test
  void leavesTheRepetitionOutOfTheTaskOfAStepThatHappensOnce() {
    openTask(formOf(Optional.empty()));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0]", not(hasKey("repetition")));
  }

  @Test
  void showsTheInstanceOfTheExpiredTaskInTheIncident() {
    expireTask(perSupplier());

    given().when().get(INCIDENTS + "?state=open").then().statusCode(200)
        .body("items[0].repetition.loopCounter", is(2))
        .body("items[0].repetition.item.nome", is("Gráfica Sul"));
  }

  @Test
  void leavesTheRepetitionOutOfTheIncidentOfAStepThatHappensOnce() {
    expireTask(formOf(Optional.empty()));

    given().when().get(INCIDENTS + "?state=open").then().statusCode(200)
        .body("items[0]", not(hasKey("repetition")));
  }

  @Test
  void showsWhyTheSourceOfTheRepetitionWasNotRead() {
    project(new InterpreterEffect.IncidentOpened(new IncidentId("incident-1"),
        new ActivationId("token-1"), "n-ok", "Aprovar",
        Incident.Cause.REPETITION_INPUT, Optional.empty(), Optional.empty(),
        Optional.of(new Incident.Detail(Optional.of("repetition_input_error"),
            "A lista da repetição não se calculou."))));

    given().when().get(INCIDENTS + "?state=open").then().statusCode(200)
        .body("items[0].cause", is("repetition-input"))
        .body("items[0].allowedResolutions", contains("retry"))
        .body("items[0].resolution", nullValue())
        .body("items[0].detail.code", is("repetition_input_error"));
  }
}
