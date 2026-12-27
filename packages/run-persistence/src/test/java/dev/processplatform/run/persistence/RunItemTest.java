package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.TaskForm;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class RunItemTest {

  private static ProcessRun stored(ProcessRun run) {
    return RunSamples.revised(run, STORED);
  }

  @Test
  void keepsTheRunInItsOwnPartitionWithTheIndexKeys() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), STORED);

    assertEquals("WS#w-1#RUN#r-1", item.get("pk").s());
    assertEquals("RUN", item.get("sk").s());
    assertEquals("WS#w-1#RUNS", item.get("gsi1pk").s());
    assertEquals("active#2026-12-10T09:30:00.500000000Z#r-1",
        item.get("gsi1sk").s());
    assertEquals("WS#w-1#CARD#c-1#RUNS", item.get("gsi2pk").s());
    assertEquals("2026-12-10T09:30:00.500000000Z#r-1",
        item.get("gsi2sk").s());
    assertEquals("5", item.get("revision").n());
    assertEquals(List.of("approved", "delivered"),
        item.get("milestones").l().stream().map(AttributeValue::s).toList());
    assertEquals("p-bia", item.get("cardAssignee").s());
  }

  @Test
  void readsBackAnActiveRunWithItsStepsAndThePendingRequest() {
    ProcessRun run = RunSamples.activeRun();

    assertEquals(stored(run),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)));
  }

  @Test
  void readsBackACompletedRunWithTheOutcome() {
    ProcessRun run = RunSamples.completedRun();

    assertEquals(stored(run),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)));
  }

  @Test
  void readsBackAFailedRunWithTheReason() {
    ProcessRun run = RunSamples.failedRun();

    assertEquals(stored(run),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)));
  }

  @Test
  void leavesTheAbsentPartsOutOfTheItem() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.failedRun(), STORED);

    assertFalse(item.containsKey("processName"));
    assertFalse(item.containsKey("pending"));
    assertFalse(item.containsKey("cardAssignee"));
    assertEquals("closed", item.get("lifecycle").s());
    assertEquals("system", item.get("startedBy").s());
  }

  static Stream<Arguments> valuesItCannotRead() {
    return Stream.of(Arguments.of("lifecycle", "sleeping"),
        Arguments.of("steps",
            "{\"states\":{\"start\":\"skipped\"},\"takenExits\":[]}"),
        Arguments.of("activations", "not json"));
  }

  @ParameterizedTest(name = "{0} = {1}")
  @MethodSource("valuesItCannotRead")
  void refusesAStoredValueItCannotRead(String attribute, String value) {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));
    item.put(attribute, AttributeValue.fromS(value));

    assertThrows(IllegalStateException.class, () -> RunItem.toRun(item));
  }

  @Test
  void keepsTheStateOfEachStepAsJsonInTheOrderItCame() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), STORED);

    assertEquals("{\"states\":{\"start\":\"done\",\"approve\":\"active\","
        + "\"sub/join\":\"waiting\"},\"takenExits\":[\"start:out\","
        + "\"split:a\"],\"data\":{\"order\":{\"values\":{\"valor\":500.0,"
        + "\"urgente\":true,\"motivo\":\"Reposição\"},\"exit\":\"Baixo\","
        + "\"note\":\"Sem pressa\",\"inputs\":{}},\"sub\":{\"values\":{},"
        + "\"exit\":null,\"note\":null,\"inputs\":{\"valor\":500.0}}}}",
        item.get("steps").s());
  }

  @Test
  void readsBackTheObjectAndTheListThatAnEventBrought() {
    StepStates.StepData payment = new StepStates.StepData(
        Map.of("pagamento.cliente",
            Map.of("nome", "Ana", "endereco", Map.of("cidade", "Recife")),
            "pagamento.itens", List.of(Map.of("notas", List.of("n")))),
        Optional.empty(), Optional.empty(), Map.of());
    ProcessRun run = RunSamples.activeRun()
        .markSteps(new StepStates(Map.of("payment", StepStates.State.DONE),
            List.of(), Map.of("payment", payment)));

    ProcessRun read = RunItem.toRun(RunItem.of(WORKSPACE, run, STORED));

    assertEquals(run.steps(), read.steps());
  }

  @Test
  void readsBackTheItemOfTheTaskOfAForEach() {
    ProcessRun active = RunSamples.activeRun();
    Activation quoting = new Activation(new ActivationId("token-9"), "quote",
        "Cotar", Activation.Waiting.PERSON, Optional.empty(),
        Optional.of(new TaskForm.Item(1, "Gráfica Sul")));
    List<Activation> activations = new ArrayList<>(active.activations());
    activations.add(quoting);
    ProcessRun withItem = new ProcessRun(active.id(), active.workspace(),
        active.card(), active.board(), active.process(), active.processName(),
        active.binding(), active.milestones(), active.trigger(),
        active.cardAssignee(), active.startedBy(), active.startedAt(),
        active.lifecycle(), activations, active.steps(), active.pending(),
        active.closing(), active.revision());

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, withItem,
        STORED);

    assertTrue(item.get("activations").s().contains(
        "\"item\":{\"index\":1,\"value\":\"Gráfica Sul\"}"));
    assertFalse(item.get("activations").s().contains("\"item\":null"));
    assertEquals(quoting, RunItem.toRun(item).activations().get(2));
  }

  @Test
  void readsBackTheDueDateOfATimerAndLeavesItOutOfTheOtherSteps() {
    ProcessRun active = RunSamples.activeRun();
    Activation waiting = new Activation(new ActivationId("token-9"), "wait",
        "Esperar", Activation.Waiting.TIME, Optional.empty(),
        Optional.empty(), Optional.of(Instant.parse("2026-12-11T12:00:00Z")));
    List<Activation> activations = new ArrayList<>(active.activations());
    activations.add(waiting);
    ProcessRun withTimer = new ProcessRun(active.id(), active.workspace(),
        active.card(), active.board(), active.process(), active.processName(),
        active.binding(), active.milestones(), active.trigger(),
        active.cardAssignee(), active.startedBy(), active.startedAt(),
        active.lifecycle(), activations, active.steps(), active.pending(),
        active.closing(), active.revision());

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, withTimer,
        STORED);

    String stored = item.get("activations").s();
    assertTrue(stored.contains("\"waiting\":\"TIME\""));
    assertTrue(stored.contains("\"dueAt\":\"2026-12-11T12:00:00Z\""));
    assertFalse(stored.contains("\"dueAt\":null"));
    assertEquals(waiting, RunItem.toRun(item).activations().get(2));
  }

  @Test
  void readsBackTheSignalWaitWithItsEventAndTheReceivedSignal() {
    ProcessRun active = RunSamples.activeRun();
    Activation waiting = new Activation(new ActivationId("token-9"), "wait",
        "Esperar", Activation.Waiting.SIGNAL, Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.of("pago"),
        Optional.of(Instant.parse("2026-12-11T09:30:00Z")));
    List<Activation> activations = new ArrayList<>(active.activations());
    activations.add(waiting);
    ProcessRun withSignal = new ProcessRun(active.id(), active.workspace(),
        active.card(), active.board(), active.process(), active.processName(),
        active.binding(), active.milestones(), active.trigger(),
        active.cardAssignee(), active.startedBy(), active.startedAt(),
        active.lifecycle(), activations, active.steps(), active.pending(),
        active.closing(), active.revision());

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, withSignal,
        STORED);

    String stored = item.get("activations").s();
    assertTrue(stored.contains("\"waiting\":\"SIGNAL\""));
    assertTrue(stored.contains("\"eventName\":\"pago\""));
    assertTrue(
        stored.contains("\"signalReceivedAt\":\"2026-12-11T09:30:00Z\""));
    assertFalse(stored.contains("\"eventName\":null"));
    assertFalse(stored.contains("\"signalReceivedAt\":null"));
    assertEquals(waiting, RunItem.toRun(item).activations().get(2));
  }

  @Test
  void readsBackTheCompensationTaskWithTheStepItUndoes() {
    ProcessRun active = RunSamples.activeRun();
    Activation undoing = new Activation(new ActivationId("compensation-1"),
        "pagar", "Desfazer: Pagar", Activation.Waiting.PERSON,
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.of("pagar"));
    List<Activation> activations = new ArrayList<>(active.activations());
    activations.add(undoing);
    ProcessRun withCompensation = new ProcessRun(active.id(),
        active.workspace(), active.card(), active.board(), active.process(),
        active.processName(), active.binding(), active.milestones(),
        active.trigger(), active.cardAssignee(), active.startedBy(),
        active.startedAt(), active.lifecycle(), activations, active.steps(),
        active.pending(), active.closing(), active.revision());

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        withCompensation, STORED);

    String stored = item.get("activations").s();
    assertTrue(stored.contains("\"compensationOf\":\"pagar\""));
    assertFalse(stored.contains("\"compensationOf\":null"));
    assertEquals(undoing, RunItem.toRun(item).activations().get(2));
  }

  @Test
  void readsBackTheProgressOfTheLoopsInCourse() {
    ProcessRun active = RunSamples.activeRun();
    StepStates steps = active.steps().orElseThrow();
    StepStates looping = new StepStates(steps.states(), steps.takenExits(),
        steps.data(), Map.of("loop", new StepStates.Progress(2, 3)));
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        active.markSteps(looping), STORED);

    assertTrue(item.get("steps").s()
        .endsWith(",\"progress\":{\"loop\":{\"done\":2,\"total\":3}}}"));
    assertEquals(looping, RunItem.toRun(item).steps().orElseThrow());
  }

  @Test
  void readsBackTheRowsOfAGroupThatAStepLeft() {
    ProcessRun active = RunSamples.activeRun();
    StepStates steps = active.steps().orElseThrow();
    StepStates.StepData partners = new StepStates.StepData(
        Map.of("socios",
            List.of(Map.of("nome", "Ana", "cota", 60.5, "assina", true),
                Map.of("nome", "Beto", "assina", false))),
        Optional.empty(), Optional.empty(), Map.of());
    StepStates grouped = new StepStates(steps.states(), steps.takenExits(),
        Map.of("partners", partners));

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        active.markSteps(grouped), STORED);

    assertEquals(grouped, RunItem.toRun(item).steps().orElseThrow());
  }

  @Test
  void readsTheStateOfEachStepStoredBeforeTheDataWithoutData() {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));
    item.put("steps", AttributeValue.fromS(
        "{\"states\":{\"start\":\"done\"},\"takenExits\":[]}"));

    assertEquals(Map.of(), RunItem.toRun(item).steps().orElseThrow().data());
  }

  @Test
  void leavesTheStateOfEachStepOutUntilTheWorkflowSendsIt() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.failedRun(), STORED);

    assertFalse(item.containsKey("steps"));
    assertEquals(Optional.empty(), RunItem.toRun(item).steps());
  }

  @Test
  void readsBackTheReferenceOfAFileThatAStepLeft() {
    ProcessRun active = RunSamples.activeRun();
    StepStates steps = active.steps().orElseThrow();
    StepStates.StepData contract = new StepStates.StepData(
        Map.of("contrato",
            Map.of("fileId", "f-1", "taskId", "t-1", "name", "contrato.pdf",
                "mediaType", "application/pdf", "size", 1500)),
        Optional.empty(), Optional.empty(), Map.of());
    StepStates withFile = new StepStates(steps.states(), steps.takenExits(),
        Map.of("contract", contract));

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        active.markSteps(withFile), STORED);

    assertEquals(withFile, RunItem.toRun(item).steps().orElseThrow());
  }

  @Test
  void readsBackTheFieldsThatAStepLeftUnchecked() {
    ProcessRun active = RunSamples.activeRun();
    StepStates steps = active.steps().orElseThrow();
    StepStates marked = new StepStates(steps.states(), steps.takenExits(),
        Map.of("register",
            new StepStates.StepData(Map.of("documento", "1"), Optional.empty(),
                Optional.empty(), Map.of(), List.of("documento"))));

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        active.markSteps(marked), STORED);

    assertEquals(marked, RunItem.toRun(item).steps().orElseThrow());
  }
}
