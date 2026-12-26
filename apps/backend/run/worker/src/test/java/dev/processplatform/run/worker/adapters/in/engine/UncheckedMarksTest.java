package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStepData;

/** As marcas dos campos sem conferência de um histórico para o seguinte. */
class UncheckedMarksTest {

  private static RunStepData data() {
    return new RunStepData(Map.of("cnpj", "1"), null, null, Map.of());
  }

  private static RunState holding(RunStepData data) {
    return new RunState(RunState.Status.RUNNING, List.of(), 1, List.of(),
        Map.of("pedido", data), null, null, Map.of(), Map.of(), List.of(),
        List.of());
  }

  @Test
  void theMarksAndWhatTheForEachIsCollectingGoToTheNextHistory() {
    RunContinuation.Unchecked carried = new RunContinuation.Unchecked(
        Map.of("pedido", List.of("cnpj")), Map.of("fe", List.of("cep")));
    RunStepData restored = data();
    UncheckedMarks marks = new UncheckedMarks();

    marks.restore(carried, holding(restored));

    assertEquals(List.of("cnpj"), marks.of(restored));
    assertEquals(List.of(), marks.of(data()));
    assertEquals(carried, marks.carriedFrom(holding(restored)));
  }

  @Test
  void theDataWithoutAMarkCarriesNothing() {
    assertEquals(new RunContinuation.Unchecked(Map.of(), Map.of()),
        new UncheckedMarks().carriedFrom(holding(data())));
  }
}
