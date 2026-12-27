package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.application.service.StartRig;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;

/** A atividade que faz ocorrer um Início por tempo e o que ela devolve. */
class TimerStartFiringsTest {

  private static final String HOURLY = "R/PT1H";
  private static final StartSubscription TIMER = StartSamples.byCycle("t",
      HOURLY);

  private final StartRig rig = new StartRig(new CelExpressionEngine());
  private final TimerStartFirings firings = new TimerStartFirings(
      rig.timerStarts());

  @BeforeEach
  void subscribeTheStart() {
    rig.processes().publish(StartSamples.PROCESS, StartSamples.PROCESS_NAME,
        StartGraphs.alternatives(StartGraphs.byCycle("t", HOURLY)));
    rig.subscriptions().put(StartSamples.binding(TIMER));
  }

  private static TimerStartInput after(StartSubscription timer,
      int occurrences) {
    return TimerStartInput.of(StartSamples.binding(timer), timer, occurrences,
        "evt-activated");
  }

  @Test
  void theOccurrenceIsTheOneAfterTheCountAndTellsTheRunItAskedFor() {
    TimerStartOutcome outcome = firings.fireStart(after(TIMER, 1));

    String run = rig.occurrences().requested().getFirst().occurrence().run()
        .value();
    assertEquals(new TimerStartOutcome("fired", run, null), outcome);
    assertEquals(List.of("b-1/k-buy/t/2026-12-10T14:00:00Z"), rig.requested());
  }

  @Test
  void theOccurrenceTriedAgainTellsTheSameRun() {
    TimerStartOutcome first = firings.fireStart(after(TIMER, 0));
    TimerStartOutcome again = firings.fireStart(after(TIMER, 0));

    assertEquals("repeated", again.result());
    assertEquals(first.startedRun(), again.startedRun());
    assertEquals(1, rig.requested().size());
  }

  @Test
  void theRefusalTellsItsReasonAndNoRun() {
    rig.processes().deactivate(StartSamples.PROCESS);

    TimerStartOutcome outcome = firings.fireStart(after(TIMER, 0));

    assertEquals("refused", outcome.result());
    assertEquals("version-inactive", outcome.refusal());
    assertNull(outcome.startedRun());
    assertEquals(List.of(), rig.requested());
  }

  @Test
  void theStartThatLeftTheBindingAndTheEndedCycleHaveNothingToFire() {
    TimerStartOutcome ended = firings
        .fireStart(after(StartSamples.byCycle("t", "R1/PT1H"), 1));
    rig.subscriptions().clear();
    TimerStartOutcome left = firings.fireStart(after(TIMER, 0));

    assertTrue(ended.lacksSubscription());
    assertTrue(left.lacksSubscription());
    assertEquals(List.of(), rig.requested());
  }
}
