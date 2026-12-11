package dev.playground.run.persistence;

import static dev.playground.run.persistence.RunSamples.STORED;
import static dev.playground.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.run.core.domain.model.ProcessRun;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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
    assertEquals("closed", item.get("lifecycle").s());
    assertEquals("system", item.get("startedBy").s());
  }

  @Test
  void refusesAStoredValueItDoesNotKnow() {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));
    item.put("lifecycle", AttributeValue.fromS("sleeping"));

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
  void refusesAStepStateItDoesNotKnow() {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));
    item.put("steps", AttributeValue.fromS(
        "{\"states\":{\"start\":\"skipped\"},\"takenExits\":[]}"));

    assertThrows(IllegalStateException.class, () -> RunItem.toRun(item));
  }

  @Test
  void refusesStepsStoredOutsideJson() {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));
    item.put("activations", AttributeValue.fromS("not json"));

    assertThrows(IllegalStateException.class, () -> RunItem.toRun(item));
  }
}
