package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.guarded;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/**
 * A entrega que ficou mais antiga que as mil que a execução leva no recomeço
 * continua sendo reconhecida como repetida.
 */
class InterpreterWorkflowForgottenDeliveryTest {

  private static final String RUN = "r-1";
  private static final int NEWER = 1_000;

  private static final Duration LOGGED_WITHIN = Duration.ofSeconds(10);

  /** WHY: o descarte é registrado depois de o workflow consultar fora dele. */
  private static void awaitRepeatedDiscard(CapturedLog log) {
    Instant deadline = Instant.now().plus(LOGGED_WITHIN);
    while (log.messagesStartingWith("Sinal difundido descartado").stream()
        .noneMatch(line -> line
            .contains("motivo=" + WorkflowMeasures.REPEATED))) {
      assertTrue(Instant.now().isBefore(deadline),
          "a repetição não foi reconhecida");
      Thread.onSpinWait();
    }
  }

  private static SignalBroadcast unheard(int number) {
    return new SignalBroadcast("d-" + number, "sem.escuta", Map.of());
  }

  @Test
  void theBroadcastOlderThanTheCarriedOnesIsNotAppliedAgain() {
    SignalBroadcast heard = new SignalBroadcast("d-stop", STOP, Map.of());
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(guarded(task("a"),
            nonInterrupting(catching("aviso", "a", "parada"))))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      workflow.signalBroadcast(heard);
      openedAt("r-aviso", rig.activities().nextProjection());
      for (int sent = 0; sent < NEWER; sent++) {
        workflow.signalBroadcast(unheard(sent));
      }
      rig.renew(RUN);
      rig.current(RUN).signalBroadcast(heard);
      rig.current(RUN).decide(complete(a));

      assertEquals("e-" + a.activation(),
          rig.activities().nextProjection().cause());
      awaitRepeatedDiscard(log);
    }
  }
}
