package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.worker.CapturedLog;
import io.temporal.testing.WorkflowReplayer;

class WorkflowMeasuresTest {

  @Test
  void namesTheApplicationAsTheConfigurationDoes() throws IOException {
    Properties configured = new Properties();
    try (InputStream file = WorkflowMeasures.class
        .getResourceAsStream("/application.properties")) {
      configured.load(file);
    }

    assertEquals(configured.getProperty("quarkus.application.name"),
        WorkflowMeasures.APPLICATION);
  }

  /** NOTE: o histórico tem um sinal que a execução não escuta. */
  @Test
  void theReplayRepeatsNeitherTheLineNorTheMeasureOfTheDiscard()
      throws Exception {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures()) {
      WorkflowReplayer.replayWorkflowExecutionFromResource(
          "histories/signal-broadcast.json", InterpreterWorkflow.class);

      assertEquals(List.of(), log.messages());
      assertEquals(List.of(),
          measures.linesOf(MetricLines.SIGNAL_DISCARDED));
    }
  }
}
