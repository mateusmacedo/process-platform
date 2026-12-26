package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** O corte do passo pelo número de fatos e pelo tamanho do corpo. */
class ProjectionBatchesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final int ENGINE_LIMIT = 2 * 1024 * 1024;
  private static final String CAUSE = "evt-1";
  private static final BooleanSupplier ON = () -> true;
  private static final BooleanSupplier NOT_ASKED = () -> {
    throw new AssertionError("o marcador só vale para o passo que não cabe");
  };

  private static List<EffectView> withdrawals(int count, String name) {
    List<EffectView> effects = new ArrayList<>();
    for (int index = 0; index < count; index++) {
      effects.add(new EffectView.StepWithdrawn("token-" + index, "fe", name,
          InterpreterWorkflow.INTERRUPTED));
    }
    return effects;
  }

  private static StepStatesView states(String note) {
    return new StepStatesView(Map.of("fe", "active"), List.of(),
        Map.of("pedido",
            new StepStatesView.StepDataView(Map.of(), null, note, Map.of())),
        Map.of());
  }

  private static Projection step(List<EffectView> effects, String note) {
    return new Projection("w-1", "r-1", effects, CAUSE, "corr-1",
        states(note));
  }

  private static List<Integer> sizesOf(List<Projection> batches) {
    return batches.stream().map(batch -> batch.effects().size()).toList();
  }

  private static List<String> causesOf(List<Projection> batches) {
    return batches.stream().map(Projection::cause).toList();
  }

  private static int bytesOf(Projection batch) {
    try {
      return JSON.writeValueAsBytes(batch).length;
    } catch (JsonProcessingException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private static void assertFitTheEngine(List<Projection> batches) {
    for (Projection batch : batches) {
      assertTrue(bytesOf(batch) < ENGINE_LIMIT, batch.cause());
    }
  }

  @Test
  void theStepThatFitsStaysWholeWithoutAskingForTheMarker() {
    Projection full = step(
        withdrawals(ProjectionBatches.MAX_FACTS, "Conferir"), null);

    assertEquals(List.of(full), ProjectionBatches.of(full, NOT_ASKED));
  }

  @Test
  void theOnlyEffectOfAStepIsNeverCutWhateverItsSize() {
    Projection huge = step(withdrawals(1, "x".repeat(ENGINE_LIMIT)), null);

    assertEquals(List.of(huge), ProjectionBatches.of(huge, NOT_ASKED));
  }

  @Test
  void cutsInOrderAtThirtyFactsEachWithItsOwnCauseAndTheSameStates() {
    Projection step = step(withdrawals(100, "Conferir"), "ok");

    List<Projection> batches = ProjectionBatches.of(step, ON);

    assertEquals(List.of(30, 30, 30, 10), sizesOf(batches));
    assertEquals(List.of(CAUSE, "evt-1/2", "evt-1/3", "evt-1/4"),
        causesOf(batches));
    List<EffectView> joined = new ArrayList<>();
    for (Projection batch : batches) {
      joined.addAll(batch.effects());
      assertEquals(step.steps(), batch.steps());
      assertEquals(step.correlationId(), batch.correlationId());
    }
    assertEquals(step.effects(), joined);
  }

  @Test
  void theSameStepIsCutTheSameWayEveryTime() {
    Projection step = step(withdrawals(65, "Conferir"), "ok");

    assertEquals(ProjectionBatches.of(step, ON),
        ProjectionBatches.of(step, ON));
  }

  @Test
  void theStepOfAHistoryWithoutTheMarkerStaysWhole() {
    Projection step = step(withdrawals(100, "Conferir"), null);

    assertEquals(List.of(step), ProjectionBatches.of(step, () -> false));
  }

  @Test
  void cutsBeforeTheBodyPassesTwoMegabytes() {
    Projection step = step(withdrawals(3, "x".repeat(900_000)), null);

    List<Projection> batches = ProjectionBatches.of(step, ON);

    assertEquals(List.of(2, 1), sizesOf(batches));
    assertFitTheEngine(batches);
  }

  @Test
  void theStatesOfTheStepsCountInTheBodyOfEveryBatch() {
    Projection step = step(withdrawals(3, "x".repeat(300_000)),
        "y".repeat(1_500_000));

    List<Projection> batches = ProjectionBatches.of(step, ON);

    assertEquals(List.of(1, 1, 1), sizesOf(batches));
    assertFitTheEngine(batches);
  }

  @Test
  void theEffectLargerThanABodyGoesAlone() {
    List<EffectView> effects = new ArrayList<>(withdrawals(1, "antes"));
    effects.addAll(withdrawals(1, "x".repeat(ENGINE_LIMIT)));
    effects.addAll(withdrawals(1, "depois"));

    assertEquals(List.of(1, 1, 1),
        sizesOf(ProjectionBatches.of(step(effects, null), ON)));
  }
}
