package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;
import dev.processplatform.run.core.domain.model.PendingCheck;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.CheckReports;

class ResolutionFieldCheckTest {

  private static final IncidentId INCIDENT = new IncidentId("incident-1");
  private static final String JUSTIFICATION = "Conferido no cartório.";
  private static final String HIDDEN = "formulario.nunca";

  private static final ExpressionEngine HIDES_THE_RULE = new ExpressionEngine() {
    @Override
    public Evaluation evaluate(String expression, Scope scope) {
      return new Evaluated(!HIDDEN.equals(expression));
    }

    @Override
    public Check check(String expression) {
      return new Checked(List.of());
    }
  };

  private static final class Reports implements CheckReports {

    private final List<String> lines = new ArrayList<>();

    @Override
    public void refused(WorkspaceId workspace, RunId run, IncidentId incident,
        int fields) {
      lines.add("refused " + run.value() + " " + incident.value() + " "
          + fields);
    }

    @Override
    public void overridden(WorkspaceId workspace, RunId run,
        IncidentId incident, int fields) {
      lines.add("overridden " + run.value() + " " + incident.value() + " "
          + fields);
    }
  }

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final FakeFieldChecker checker = new FakeFieldChecker();
  private final Reports reports = new Reports();
  private final RequestResolution requestResolution = new RequestResolution(
      grants, runs, CLOCK, HIDES_THE_RULE,
      new FieldChecks(checker, Duration.ofMillis(200)), reports);

  @BeforeEach
  void allowTheManagerWhoMayNotOverride() {
    grants.allow(WORKSPACE, RunPermission.MANAGE);
  }

  private void allowTheOverride() {
    grants.allow(WORKSPACE, RunPermission.MANAGE, RunPermission.OVERRIDE_CHECK);
  }

  private static TaskForm.FormField checked(String id, String whenUnavailable,
      Optional<String> visibleWhen) {
    return new TaskForm.FormField(id, id, TaskForm.FieldType.TEXT, false,
        List.of(), Optional.empty(), Optional.empty(), visibleWhen, List.of(),
        Optional.empty(), Optional.of(new FieldCheck("c-1", "/v1/{valor}",
            "recusado " + id, whenUnavailable)));
  }

  private static TaskForm.FormField checked(String id) {
    return checked(id, FieldCheck.ALLOW, Optional.empty());
  }

  private static TaskForm.FormField group(TaskForm.FormField... subfields) {
    return new TaskForm.FormField("socios", "Sócios",
        TaskForm.FieldType.GROUP, false, List.of(), Optional.empty(),
        Optional.empty(), Optional.empty(), List.of(subfields));
  }

  private void openTheIncident(TaskForm.FormField... fields) {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(fields),
        Map.of());
    runs.put(WORKSPACE, activeRun()
        .project(new IncidentOpened(INCIDENT, new ActivationId("token-1"),
            "n-ok", "Aprovar", Incident.Cause.TASK_EXPIRED, Optional.empty(),
            Optional.of(form)), bySystem("evt-expired"))
        .state());
  }

  private static ResolutionRequest confirm(Map<String, Object> values,
      Optional<String> justification) {
    return new ResolutionRequest(ResolutionKind.CONFIRM, Optional.empty(),
        values, Optional.empty(), Optional.empty(), justification);
  }

  private static ResolutionRequest confirm(Map<String, Object> values) {
    return confirm(values, Optional.empty());
  }

  private static RequestResolution.Command command(ResolutionRequest asked) {
    return new RequestResolution.Command(new RunTarget(WORKSPACE, RUN),
        INCIDENT, asked, new CommandRequest(new IdempotencyKey("k-resolve"),
            "hash-k-resolve", "corr-1"));
  }

  private void resolve(ResolutionRequest asked) {
    await(requestResolution.execute(command(asked)));
  }

  private RunError refusal(Code code, ResolutionRequest asked) {
    return assertFails(code, requestResolution.execute(command(asked)));
  }

  private RunFact.IncidentResolutionRequested requested() {
    assertEquals(1, runs.facts().size());
    return (RunFact.IncidentResolutionRequested) runs.facts().get(0);
  }

  private List<String> sentAddresses() {
    assertEquals(1, checker.batches().size());
    return checker.batches().get(0).values().stream()
        .map(PendingCheck::address).toList();
  }

  @Test
  void aRefusedValueStopsTheConfirmationAndNamesTheField() {
    openTheIncident(checked("f-a"), checked("f-b"));
    checker.answer("f-b", FieldVerdict.REFUSED);

    RunError error = refusal(Code.FIELD_CHECK_REFUSED,
        confirm(Map.of("f-a", "1", "f-b", "2")));

    assertEquals(List.of(new RunError.Field("f-b", "recusado f-b")),
        error.fields());
    assertEquals(List.of(), runs.facts());
    assertEquals(List.of("refused r-1 incident-1 1"), reports.lines);
  }

  @Test
  void anUnansweredFieldThatAllowsIsRecordedAsNotChecked() {
    openTheIncident(checked("f-a"), checked("f-b"));
    checker.answer("f-a", FieldVerdict.UNAVAILABLE);

    resolve(confirm(Map.of("f-a", "1", "f-b", "2")));

    assertEquals(List.of("f-a"), requested().notChecked());
    assertEquals(Optional.empty(), requested().override());
    assertEquals(List.of(), reports.lines);
    assertEquals(List.of("f-a"), runs.get(WORKSPACE, RUN).incident(INCIDENT)
        .orElseThrow().resolution().orElseThrow().notChecked());
  }

  @Test
  void anUnansweredFieldThatBlocksStopsTheConfirmation() {
    openTheIncident(
        checked("f-a", FieldCheck.BLOCK, Optional.empty()));
    checker.answer("f-a", FieldVerdict.UNAVAILABLE);

    RunError error = refusal(Code.FIELD_CHECK_REFUSED,
        confirm(Map.of("f-a", "1")));

    assertEquals(List.of(new RunError.Field("f-a",
        "A API que confere este campo não respondeu.")), error.fields());
  }

  @Test
  void theCheckerThatDoesNotAnswerInTimeLeavesTheValuesUnanswered() {
    openTheIncident(checked("f-a"));
    checker.staySilent();

    resolve(confirm(Map.of("f-a", "1")));

    assertEquals(List.of("f-a"), requested().notChecked());
  }

  @Test
  void theOverrideNeedsItsOwnPermissionAndAsksNothingWithoutIt() {
    openTheIncident(checked("f-a"));
    checker.answer("f-a", FieldVerdict.REFUSED);

    refusal(Code.FORBIDDEN,
        confirm(Map.of("f-a", "1"), Optional.of(JUSTIFICATION)));

    assertEquals(List.of(), checker.batches());
    assertEquals(List.of(), runs.facts());
  }

  @Test
  void theOverrideRecordsTheBarredFieldsWhoDidItAndWhy() {
    allowTheOverride();
    openTheIncident(checked("f-refused"), checked("f-allow"),
        checked("f-block", FieldCheck.BLOCK, Optional.empty()),
        checked("f-ok"));
    checker.answer("f-refused", FieldVerdict.REFUSED);
    checker.answer("f-allow", FieldVerdict.UNAVAILABLE);
    checker.answer("f-block", FieldVerdict.UNAVAILABLE);

    resolve(confirm(
        Map.of("f-refused", "1", "f-allow", "2", "f-block", "3", "f-ok", "4"),
        Optional.of("   " + JUSTIFICATION + "   ")));

    RunFact.IncidentResolutionRequested fact = requested();
    assertEquals(List.of("f-refused", "f-block"),
        fact.override().orElseThrow().fields());
    assertEquals(JUSTIFICATION, fact.override().orElseThrow().justification());
    assertEquals(List.of("f-allow", "f-block"), fact.notChecked());
    assertEquals(FakeGrants.ANA.value(), fact.occurrence().actor());
    assertEquals(List.of("overridden r-1 incident-1 2"), reports.lines);
  }

  @Test
  void theOverrideOfAConfirmationWithNothingBarredIsInvalid() {
    allowTheOverride();
    openTheIncident(checked("f-a"));

    RunError error = refusal(Code.INVALID_INPUT,
        confirm(Map.of("f-a", "1"), Optional.of(JUSTIFICATION)));

    assertEquals("Não há campo barrado para a exceção passar.",
        error.getMessage());
    assertEquals(List.of(), runs.facts());
  }

  @Test
  void theOverrideOnlyFitsTheConfirmation() {
    allowTheOverride();
    openTheIncident(checked("f-a"));

    RunError error = refusal(Code.INVALID_INPUT,
        new ResolutionRequest(ResolutionKind.RETRY, Optional.empty(), Map.of(),
            Optional.empty(), Optional.empty(), Optional.of(JUSTIFICATION)));

    assertEquals("A exceção só vale ao concluir com os valores.",
        error.getMessage());
  }

  @Test
  void theJustificationHasFromTenToFiveHundredCharactersWithoutTheEdges() {
    allowTheOverride();
    openTheIncident(checked("f-a"));
    checker.answer("f-a", FieldVerdict.REFUSED);

    for (String refused : List.of("a".repeat(9), "  " + "a".repeat(9) + "  ",
        "            ", "a".repeat(501))) {
      refusal(Code.INVALID_INPUT,
          confirm(Map.of("f-a", "1"), Optional.of(refused)));
    }

    assertEquals(List.of(), checker.batches());
    assertEquals(List.of(), runs.facts());
  }

  @Test
  void theShortestJustificationIsEnough() {
    allowTheOverride();
    openTheIncident(checked("f-a"));
    checker.answer("f-a", FieldVerdict.REFUSED);

    assertDoesNotThrow(() -> resolve(
        confirm(Map.of("f-a", "1"), Optional.of("a".repeat(10)))));
  }

  @Test
  void theLongestJustificationIsAccepted() {
    allowTheOverride();
    openTheIncident(checked("f-a"));
    checker.answer("f-a", FieldVerdict.REFUSED);

    assertDoesNotThrow(() -> resolve(
        confirm(Map.of("f-a", "1"), Optional.of("a".repeat(500)))));
  }

  @Test
  void theCellsOfAGroupAreCheckedByTheirAddress() {
    openTheIncident(group(checked("doc")));
    checker.answer("socios/2/doc", FieldVerdict.REFUSED);

    RunError error = refusal(Code.FIELD_CHECK_REFUSED, confirm(Map.of("socios",
        List.of(Map.of("doc", "1"), Map.of("doc", "2")))));

    assertEquals(List.of("socios/1/doc", "socios/2/doc"), sentAddresses());
    assertEquals(
        List.of(new RunError.Field("socios/2/doc", "recusado doc")),
        error.fields());
  }

  @Test
  void theHiddenFieldAndTheHiddenCellAreNotChecked() {
    openTheIncident(checked("f-shown"),
        checked("f-hidden", FieldCheck.ALLOW, Optional.of(HIDDEN)),
        group(checked("doc"),
            checked("extra", FieldCheck.ALLOW, Optional.of(HIDDEN))));

    resolve(confirm(Map.of("f-shown", "1", "f-hidden", "2", "socios",
        List.of(Map.of("doc", "3", "extra", "4")))));

    assertEquals(List.of("f-shown", "socios/1/doc"), sentAddresses());
  }

  @Test
  void anEmptyValueIsNotSentAndNothingIsAskedWhenAllAreEmpty() {
    openTheIncident(checked("f-a"), checked("f-b"));

    resolve(confirm(Map.of("f-a", "   ")));

    assertEquals(List.of(), checker.batches());
    assertEquals(List.of(), requested().notChecked());
  }

  @Test
  void theRepeatedValueIsAskedOnceAndItsVerdictBarsBothFields() {
    openTheIncident(checked("f-a"), checked("f-b"));
    checker.answer("f-a", FieldVerdict.REFUSED);

    RunError error = refusal(Code.FIELD_CHECK_REFUSED,
        confirm(Map.of("f-a", "1", "f-b", "1")));

    assertEquals(List.of("f-a"), sentAddresses());
    assertEquals(2, checker.batches().get(0).cells());
    assertEquals(List.of("f-a", "f-b"),
        error.fields().stream().map(RunError.Field::name).toList());
  }

  @Test
  void aValueThatIsNotTextOrIsTooLongIsInvalidBeforeAnyCall() {
    openTheIncident(checked("f-a"));

    refusal(Code.INVALID_INPUT, confirm(Map.of("f-a", 3)));
    refusal(Code.INVALID_INPUT, confirm(Map.of("f-a", "a".repeat(201))));

    assertEquals(List.of(), checker.batches());
  }

  private static TaskForm.FormField[] fieldsNumbered(int count) {
    return IntStream.range(0, count)
        .mapToObj(number -> checked("f-" + number))
        .toArray(TaskForm.FormField[]::new);
  }

  private static Map<String, Object> valuesNumbered(int count) {
    Map<String, Object> values = new LinkedHashMap<>();
    IntStream.range(0, count)
        .forEach(number -> values.put("f-" + number, "v-" + number));
    return values;
  }

  @Test
  void takesFiftyDistinctValues() {
    openTheIncident(fieldsNumbered(50));

    resolve(confirm(valuesNumbered(50)));

    assertEquals(50, sentAddresses().size());
  }

  @Test
  void refusesFiftyOneDistinctValuesWithoutCalling() {
    openTheIncident(fieldsNumbered(51));

    RunError error = refusal(Code.TOO_MANY_CHECKED_VALUES,
        confirm(valuesNumbered(51)));

    assertTrue(error.getMessage().contains("51"), error.getMessage());
    assertEquals(List.of(), checker.batches());
  }

  @Test
  void anotherKindOfResolutionAsksNothing() {
    openTheIncident(checked("f-a"));

    resolve(new ResolutionRequest(ResolutionKind.RETRY, Optional.empty(),
        Map.of(), Optional.empty(), Optional.empty()));

    assertEquals(List.of(), checker.batches());
  }

  @Test
  void aResolvedIncidentIsRefusedWithoutAskingAgain() {
    openTheIncident(checked("f-a"));
    resolve(confirm(Map.of("f-a", "1")));

    refusal(Code.INCIDENT_RESOLVED, confirm(Map.of("f-a", "1")));

    assertEquals(1, checker.batches().size());
  }

  @Test
  void theDisputedWriteDoesNotAskTheApiAgain() {
    openTheIncident(checked("f-a"));
    runs.interfere(() -> {
      runs.interfere(() -> {
      });
      runs.touch(WORKSPACE, RUN);
    });

    resolve(confirm(Map.of("f-a", "1")));

    assertEquals(2, runs.writes());
    assertEquals(1, checker.batches().size());
    assertEquals(1, runs.facts().size());
  }

  @Test
  void theConfirmationWithoutVerdictsOfACheckedFieldIsNeverRecorded() {
    openTheIncident(checked("f-a"));

    assertThrows(IllegalStateException.class,
        () -> runs.get(WORKSPACE, RUN).requestResolution(INCIDENT,
            confirm(Map.of("f-a", "1")), bySystem("k-direct")));
  }
}
