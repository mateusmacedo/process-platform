package dev.playground.run.core.domain.model;

import static dev.playground.run.core.RunSamples.activeRun;
import static dev.playground.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProcessRunStepStatesTest {

  private static final List<String> TAKEN = List.of("n-start:out",
      "n-split:a");

  private static final Map<String, StepStates.StepData> DATA = Map.of(
      "n-order", new StepStates.StepData(Map.of("valor", 500.0),
          Optional.empty(), Optional.of("Urgente"), Map.of()));

  private static StepStates inCourse() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("n-start", StepStates.State.DONE);
    states.put("n-split", StepStates.State.DONE);
    states.put("n-approve", StepStates.State.ACTIVE);
    states.put("n-join", StepStates.State.WAITING);
    return new StepStates(states, TAKEN, DATA);
  }

  private static StepStates resolvedOnly() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("n-start", StepStates.State.DONE);
    states.put("n-split", StepStates.State.DONE);
    return new StepStates(states, TAKEN, DATA);
  }

  private static ProcessRun closed(ProcessRun run) {
    return run.reconcile(new EngineState.Closed(Closing.Cause.CANCELLED,
        Optional.empty(), Optional.empty()), bySystem("evt-end")).state();
  }

  @Test
  void aNewRunHasNoStateOfItsSteps() {
    assertEquals(Optional.empty(), activeRun().steps());
  }

  @Test
  void keepsTheStateOfEachStepTheWorkflowSent() {
    ProcessRun marked = activeRun().markSteps(inCourse());

    assertEquals(Optional.of(inCourse()), marked.steps());
  }

  @Test
  void pausingKeepsTheStateOfEachStep() {
    ProcessRun paused = activeRun().markSteps(inCourse())
        .reconcile(new EngineState.Paused(), bySystem("evt-pause")).state();

    assertEquals(Lifecycle.PAUSED, paused.lifecycle());
    assertEquals(Optional.of(inCourse()), paused.steps());
  }

  @Test
  void closingLeavesNoStepInCourseNorWaiting() {
    ProcessRun ended = closed(activeRun().markSteps(inCourse()));

    assertEquals(Optional.of(resolvedOnly()), ended.steps());
  }

  @Test
  void closingARunWithoutTheStateOfItsStepsKeepsItAbsent() {
    assertEquals(Optional.empty(), closed(activeRun()).steps());
  }

  @Test
  void aClosedRunKeepsOnlyTheResolvedStepsItIsSent() {
    ProcessRun marked = closed(activeRun()).markSteps(inCourse());

    assertEquals(Optional.of(resolvedOnly()), marked.steps());
  }

  @Test
  void refusesAStateWithoutTheStep() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put(" ", StepStates.State.DONE);

    assertThrows(IllegalArgumentException.class,
        () -> new StepStates(states, List.of(), Map.of()));
  }

  @Test
  void refusesAStepWithoutState() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("n-start", null);

    assertThrows(NullPointerException.class,
        () -> new StepStates(states, List.of(), Map.of()));
  }

  @Test
  void refusesDataWithoutTheStep() {
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    data.put(" ", DATA.get("n-order"));

    assertThrows(IllegalArgumentException.class,
        () -> new StepStates(Map.of(), List.of(), data));
  }

  @Test
  void theDataOfAStepIsTextNumberOrAMark() {
    StepStates.StepData data = new StepStates.StepData(
        Map.of("nome", "Ana", "valor", 500.0, "ok", true), Optional.of("Sim"),
        Optional.empty(), Map.of("pedido", 1));
    Map<String, Object> listValue = Map.of("lista", List.of("a"));
    Map<String, Object> blankInput = Map.of(" ", "a");
    Map<String, Object> none = Map.of();
    Optional<String> absent = Optional.empty();

    assertEquals(Map.of("nome", "Ana", "valor", 500.0, "ok", true),
        data.values());
    assertThrows(IllegalArgumentException.class,
        () -> new StepStates.StepData(listValue, absent, absent, none));
    assertThrows(IllegalArgumentException.class,
        () -> new StepStates.StepData(none, absent, absent, blankInput));
  }

  @Test
  void eachStateHasTheNameTheApiShows() {
    assertEquals(List.of("active", "waiting", "done"), List.of(
        StepStates.State.ACTIVE.value(), StepStates.State.WAITING.value(),
        StepStates.State.DONE.value()));
  }
}
