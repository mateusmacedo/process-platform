package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunStepStates;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;

/** A simulação da aprovação que se repete. */
class SimulationRepetitionTest {

  private static final String STEP = "ap";
  private static final String COUNT = "quantas";
  private static final String CONDITION = "basta";

  private static SimulationResult run(Repetition repetition,
      ScriptedExpressions rules, List<RunEvent> answers) {
    return new Simulation(rules).run(
        around(repeated(node(STEP, NodeKind.APPROVAL), repetition)), Map.of(),
        answers, PublishedGraphs.none(), Semantics.CURRENT);
  }

  private static RunEvent approve(String token) {
    return new RunEvent.Choose(STEP, token, List.of("approved"), Map.of(),
        null);
  }

  private static List<SimulationResult.Issue> issue(String code,
      String message) {
    return List.of(
        new SimulationResult.Issue(code, STEP, STEP, null, "ap: " + message));
  }

  @Test
  void theFirstAnswerEndsTheSetWhenTheConditionHolds() {
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning(COUNT, 2.0).returning(CONDITION, true);

    SimulationResult result = run(until(times(PARALLEL, COUNT), CONDITION),
        rules, List.of(approve("token-1")));

    assertEquals(SimulationResult.Status.COMPLETED, result.status());
    assertEquals(RunStepStates.State.DONE, result.states().get(STEP));
    assertEquals(List.of(), result.issues());
  }

  @Test
  void showsEachOpenInstance() {
    SimulationResult result = run(times(PARALLEL, COUNT),
        new ScriptedExpressions().returning(COUNT, 3.0),
        List.of(approve("token-2")));

    assertEquals(List.of(1, 3), result.open().stream()
        .map(step -> step.repetition().loopCounter()).toList());
  }

  @Test
  void reportsTheOriginThatStoppedTheStep() {
    SimulationResult result = run(times(PARALLEL, COUNT),
        new ScriptedExpressions().returning(COUNT, 101.0), List.of());

    assertEquals(
        issue("repetition-input", "A expressão precisa resultar em um número"
            + " inteiro de 0 a 100."),
        result.issues());
  }

  @Test
  void reportsOnceTheConditionThatWasNotComputed() {
    SimulationResult result = run(until(times(PARALLEL, COUNT), CONDITION),
        new ScriptedExpressions().returning(COUNT, 3.0).failing(CONDITION,
            "O dado não existe."),
        List.of(approve("token-1"), approve("token-2")));

    assertEquals(
        issue("repetition-condition", "a condição de conclusão não se calculou"
            + " e valeu como falsa: O dado não existe."),
        result.issues());
  }
}
