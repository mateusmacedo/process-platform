package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.RunFact.StepDecided;

class ProcessRunDecisionPassTest {

  private static DecisionTaken taken(String exit) {
    return new DecisionTaken(Optional.empty(), "n-route", "Rota",
        List.of(exit));
  }

  private static StepDecided decided(String event, String exit) {
    return new StepDecided(occurrence("system", event), Optional.empty(),
        "n-route", "Rota", List.of(exit));
  }

  @Test
  void eachPassageOfTheSameDecisionLeavesItsOwnFact() {
    Change<ProcessRun> first = activeRun().project(taken("x-again"),
        bySystem("evt-1"));
    Change<ProcessRun> second = first.state().project(taken("x-done"),
        bySystem("evt-2"));

    assertEquals(List.of(decided("evt-1", "x-again")), first.facts());
    assertEquals(List.of(decided("evt-2", "x-done")), second.facts());
  }
}
