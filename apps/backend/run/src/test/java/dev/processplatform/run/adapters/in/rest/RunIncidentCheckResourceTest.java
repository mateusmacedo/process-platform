package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.run.adapters.out.rest.HttpFieldChecker;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TaskForm;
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
class RunIncidentCheckResourceTest extends ResourceTestBase {

  private static final String RESOLUTIONS = RUNS
      + "/r-1/incidents/incident-1/resolutions";
  private static final String OVERRIDE = "executions:override-check";
  private static final String JUSTIFIED = "{\"kind\":\"confirm\","
      + "\"values\":{\"f-a\":\"1\"},"
      + "\"override\":{\"justification\":\"Conferido no cartório.\"}}";
  private static final String CONFIRM = "{\"kind\":\"confirm\","
      + "\"values\":{\"f-a\":\"1\"}}";

  @InjectMock
  HttpFieldChecker checker;

  @BeforeEach
  void refuseEveryValue() {
    answer(FieldVerdict.REFUSED);
  }

  private void answer(FieldVerdict verdict) {
    when(checker.checkAll(any())).thenReturn(Uni.createFrom()
        .item(List.of(verdict)));
  }

  private static Response post(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(RESOLUTIONS);
  }

  private static TaskForm.FormField checked(String id) {
    return new TaskForm.FormField(id, id, TaskForm.FieldType.TEXT, false,
        List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(), Optional.empty(), Optional.of(new FieldCheck("c-1",
            "/v1/{valor}", "recusado " + id, FieldCheck.ALLOW)));
  }

  private void storeIncident(List<TaskForm.FormField> fields) {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), fields, Map.of());
    runs.put(WORKSPACE, store("r-1", "c-1", 0)
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"), new ActivationId("token-1"), "n-ok",
            "Aprovar", Incident.Cause.TASK_EXPIRED, Optional.empty(),
            Optional.of(form)),
            new Authorship(WORKSPACE, Actor.system(),
                new IdempotencyKey("evt-expired"), STARTED))
        .state());
  }

  private void storeOneCheckedField() {
    storeIncident(List.of(checked("f-a")));
  }

  private void allowTheOverride() {
    grant(List.of("executions:read", "executions:manage", OVERRIDE));
  }

  @Test
  void aRefusedValueAnswersTheFieldsThatWereRefused() {
    storeOneCheckedField();

    post("k-1", CONFIRM).then().statusCode(422)
        .body("error.code", is("field_check_refused"))
        .body("error.message", is("recusado f-a"))
        .body("error.fields.name", contains("f-a"))
        .body("error.fields.message", contains("recusado f-a"));

    assertEquals(0, runs.facts().size());
  }

  @Test
  void theExceptionIsForbiddenWithoutItsPermission() {
    storeOneCheckedField();

    post("k-1", JUSTIFIED).then().statusCode(403)
        .body("error.code", is("forbidden"));

    verify(checker, times(0)).checkAll(any());
    assertEquals(0, runs.facts().size());
  }

  @Test
  void theExceptionIsRecordedOnceEvenWhenTheRequestIsRepeated() {
    allowTheOverride();
    storeOneCheckedField();

    String first = post("k-1", JUSTIFIED).then().statusCode(202).extract()
        .asString();
    String again = post("k-1", JUSTIFIED).then().statusCode(202).extract()
        .asString();

    assertEquals(first, again);
    verify(checker, times(1)).checkAll(any());
    assertEquals(1, runs.facts().size());
    RunFact.IncidentResolutionRequested fact = (RunFact.IncidentResolutionRequested) runs
        .facts().get(0);
    assertEquals(List.of("f-a"), fact.override().orElseThrow().fields());
    assertEquals("Conferido no cartório.",
        fact.override().orElseThrow().justification());
    assertEquals("p-ana", fact.occurrence().actor());
  }

  @Test
  void refusesTheJustificationOutOfTheSize() {
    allowTheOverride();
    storeOneCheckedField();

    for (String refused : List.of("a".repeat(9), "a".repeat(501),
        "         a")) {
      post("k-1", "{\"kind\":\"confirm\",\"values\":{\"f-a\":\"1\"},"
          + "\"override\":{\"justification\":\"" + refused + "\"}}").then()
          .statusCode(400).body("error.code", is("invalid_input"));
    }
    post("k-2", "{\"kind\":\"confirm\",\"override\":{}}").then()
        .statusCode(400);

    verify(checker, times(0)).checkAll(any());
    assertEquals(0, runs.facts().size());
  }

  @Test
  void theLimitOfTheCheckerAnswersTooManyRequests() {
    storeOneCheckedField();
    when(checker.checkAll(any())).thenReturn(Uni.createFrom()
        .failure(RunError.tooManyChecks("Muitas conferências.")));

    post("k-1", CONFIRM).then().statusCode(429)
        .body("error.code", is("too_many_checks"));

    assertEquals(0, runs.facts().size());
  }

  @Test
  void moreThanFiftyDistinctValuesAreInvalid() {
    storeIncident(IntStream.rangeClosed(0, 50)
        .mapToObj(number -> checked("f-" + number)).toList());
    String values = IntStream.rangeClosed(0, 50)
        .mapToObj(number -> "\"f-" + number + "\":\"v-" + number + "\"")
        .collect(Collectors.joining(",", "{", "}"));

    post("k-1", "{\"kind\":\"confirm\",\"values\":" + values + "}").then()
        .statusCode(400).body("error.code", is("too_many_checked_values"));

    verify(checker, times(0)).checkAll(any());
  }
}
