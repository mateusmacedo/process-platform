package dev.playground.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import io.temporal.testing.WorkflowReplayer;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * O replay dos históricos gravados (ADR 0029): o código do workflow, a lib do
 * interpretador e a CEL de hoje refazem cada histórico sem acusar não
 * determinismo. Uma troca que mude o caminho de uma execução aberta falha
 * aqui antes da implantação.
 *
 * <p>
 * NOTE: os históricos saem do {@link SimulationEquivalenceTest}, rodado com
 * {@code RECORD_HISTORIES} apontando para {@code src/test/resources/histories}
 * (README do worker); eles só mudam junto de uma versão nova do worker.
 */
class RecordedHistoriesReplayTest {

  private static final List<String> HISTORIES = List.of("person-steps",
      "gateways", "exception-subprocess");

  @Test
  void replaysEveryRecordedHistoryWithoutNonDeterminism() {
    for (String history : HISTORIES) {
      String resource = "histories/" + history + ".json";
      assertDoesNotThrow(() -> WorkflowReplayer
          .replayWorkflowExecutionFromResource(resource,
              InterpreterWorkflow.class),
          history);
    }
  }
}
