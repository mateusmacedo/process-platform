package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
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
  void closingDropsTheProgressOfTheLoopsInCourse() {
    StepStates looping = new StepStates(inCourse().states(), TAKEN, DATA,
        Map.of("n-loop", new StepStates.Progress(2, 3)));

    ProcessRun ended = closed(activeRun().markSteps(looping));

    assertEquals(Map.of("n-loop", new StepStates.Progress(2, 3)),
        looping.progress());
    assertEquals(Optional.of(resolvedOnly()), ended.steps());
  }

  @Test
  void refusesAProgressWithoutTheStepOrBelowZero() {
    Map<String, StepStates.Progress> blank = Map.of(" ",
        new StepStates.Progress(1, 2));
    Map<String, StepStates.State> none = Map.of();

    assertThrows(IllegalArgumentException.class,
        () -> new StepStates(none, List.of(), Map.of(), blank));
    assertThrows(IllegalArgumentException.class,
        () -> new StepStates.Progress(-1, 2));
    assertThrows(IllegalArgumentException.class,
        () -> new StepStates.Progress(1, -2));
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
  void theDataOfAStepIsTextNumberMarkOrAListOfThem() {
    StepStates.StepData data = new StepStates.StepData(
        Map.of("nome", "Ana", "valor", 500.0, "ok", true, "itens",
            List.of("a", 2.0), "conferidos", Arrays.asList(true, null)),
        Optional.of("Sim"), Optional.empty(), Map.of("pedido", 1));
    Map<String, Object> nestedList = Map.of("lista", List.of(List.of("a")));
    Map<String, Object> blankInput = Map.of(" ", "a");
    Map<String, Object> none = Map.of();
    Optional<String> absent = Optional.empty();

    assertEquals(Map.of("nome", "Ana", "valor", 500.0, "ok", true, "itens",
        List.of("a", 2.0), "conferidos", Arrays.asList(true, null)),
        data.values());
    assertThrows(IllegalArgumentException.class,
        () -> new StepStates.StepData(nestedList, absent, absent, none));
    assertThrows(IllegalArgumentException.class,
        () -> new StepStates.StepData(none, absent, absent, blankInput));
  }

  @Test
  void theDataOfAGroupIsTheListOfItsRows() {
    Map<String, Object> ana = new LinkedHashMap<>();
    ana.put("nome", "Ana");
    ana.put("cota", 60.5);
    ana.put("assina", true);
    List<Object> rows = new ArrayList<>(
        List.of(ana, Map.of("nome", "Beto", "assina", false)));

    Map<String, Object> values = new StepStates.StepData(
        Map.of("socios", rows), Optional.empty(), Optional.empty(), Map.of())
        .values();
    ana.put("nome", "Outra");
    rows.clear();

    assertEquals(Map.of("socios",
        List.of(Map.of("nome", "Ana", "cota", 60.5, "assina", true),
            Map.of("nome", "Beto", "assina", false))),
        values);
  }

  @Test
  void theDataOfAnEventKeepsTheObjectsAndTheListsOfItsPayload() {
    Map<String, Object> address = new LinkedHashMap<>(
        Map.of("cidade", "Recife"));
    Map<String, Object> customer = new LinkedHashMap<>(Map.of("nome", "Ana",
        "endereco", address, "fones", new ArrayList<>(List.of("81", "11"))));
    List<Object> items = new ArrayList<>(
        List.of(Map.of("sku", "a", "lotes", List.of(Map.of("n", 1)))));

    Map<String, Object> values = new StepStates.StepData(
        Map.of("pagamento.cliente", customer, "pagamento.itens", items),
        Optional.empty(), Optional.empty(), Map.of("pedido", customer))
        .values();
    address.put("cidade", "Outra");
    customer.clear();
    items.clear();

    assertEquals(
        Map.of("pagamento.cliente",
            Map.of("nome", "Ana", "endereco", Map.of("cidade", "Recife"),
                "fones", List.of("81", "11")),
            "pagamento.itens",
            List.of(Map.of("sku", "a", "lotes", List.of(Map.of("n", 1))))),
        values);
  }

  @Test
  void refusesTheObjectWithoutNamedValuesAndTheMixedList() {
    Map<Object, Object> unnamed = Map.of(1, "Ana");
    Map<String, Object> withoutValue = new LinkedHashMap<>();
    withoutValue.put("nome", null);
    Optional<String> absent = Optional.empty();
    Map<String, Object> none = Map.of();

    for (List<Object> refused : List.<List<Object>>of(
        List.of(Map.of("nome", "Ana"), "Beto"),
        List.of("Beto", Map.of("nome", "Ana")),
        List.of(Map.of(" ", "Ana")), List.of(unnamed),
        List.of(Map.of("notas", List.of(List.of(1)))),
        List.of(Map.of("socio", Map.of(" ", "Ana"))),
        List.of(withoutValue))) {
      Map<String, Object> values = Map.of("socios", refused);
      assertThrows(IllegalArgumentException.class,
          () -> new StepStates.StepData(values, absent, absent, none));
    }
  }

  @Test
  void eachStateHasTheNameTheApiShows() {
    assertEquals(List.of("active", "waiting", "done"), List.of(
        StepStates.State.ACTIVE.value(), StepStates.State.WAITING.value(),
        StepStates.State.DONE.value()));
  }

  @Test
  void theDataOfAFileIsItsReferenceAloneOrInTheResultOfAForEach() {
    Map<String, Object> reference = new LinkedHashMap<>(Map.of("fileId",
        "f-1", "taskId", "t-1", "name", "contrato.pdf", "mediaType",
        "application/pdf", "size", 1500));

    Map<String, Object> values = new StepStates.StepData(
        Map.of("contrato", reference, "notas",
            Arrays.asList(reference, null)),
        Optional.empty(), Optional.empty(), Map.of()).values();
    reference.put("name", "outro.pdf");

    assertEquals("contrato.pdf",
        ((Map<?, ?>) values.get("contrato")).get("name"));
    assertEquals(Arrays.asList(values.get("contrato"), null),
        values.get("notas"));
  }
}
