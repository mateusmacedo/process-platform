package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import java.util.List;

import org.junit.jupiter.api.Test;

/** O que muda no desenho e no plano da etapa que se repete. */
class RepeatedStepsTest {

  private static final Node APPROVAL = node("a", NodeKind.APPROVAL)
      .with(NodeField.DUE_IN, hours(2));
  private static final Node REPEATED = repeated(APPROVAL,
      times(PARALLEL, "3"));

  private static RunStep compiled(Node node, Semantics semantics) {
    return RunLevel.of(around(node), PublishedGraphs.none(), semantics)
        .step(node.id()).orElseThrow();
  }

  private static List<String> listKeys(Node node) {
    return OfferedStep.listKeys(node, Semantics.CURRENT, Declarations.empty(),
        ActivityTypes.none());
  }

  @Test
  void theRepeatedStepHasASingleOutput() {
    assertEquals(List.of("approved", "rejected", "expired"),
        Ports.outputIdsOf(APPROVAL));
    assertEquals(List.of("out"), Ports.outputIdsOf(REPEATED));
  }

  @Test
  void theRepeatedApprovalStillOffersTheVerdicts() {
    RunStep step = compiled(REPEATED, Semantics.CURRENT);

    assertTrue(step.repeats());
    assertEquals(RunStep.Resolution.CHOOSE, step.resolution());
    assertEquals(List.of("approved", "rejected"),
        step.choices().stream().map(RunStep.Exit::id).toList());
    assertEquals("out", step.firstExit().id());
  }

  @Test
  void everyDataOfTheRepeatedStepIsAList() {
    Node form = RunGraphs.withFields(REPEATED,
        StepField.of("n", "Nota", "number"));
    Node task = repeated(RunGraphs.withFields(node("t", NodeKind.HUMAN_TASK),
        StepField.of("n", "Nota", "number")), times(PARALLEL, "3"));

    assertEquals(List.of("nota", "saida", "parecer"),
        listKeys(form));
    assertEquals(List.of("nota", "parecer"),
        listKeys(task));
    assertEquals(List.of("nota", "parecer"),
        OfferedStep.of(around(task)).get(0).data());
  }

  @Test
  void theListAndTheGroupStayOutOfTheFormThatRepeats() {
    Node form = RunGraphs.withFields(REPEATED,
        StepField.of("n", "Nota", "number"), RunGraphs.list("l", "text"));

    assertEquals(List.of("n"), compiled(form, Semantics.CURRENT).fields()
        .stream().map(StepField::id).toList());
  }

  @Test
  void theSemanticsBeforeTheFourthOpensTheStepOnce() {
    RunStep step = compiled(REPEATED, new Semantics(3));

    assertFalse(step.repeats());
    assertNull(step.repetition());
    assertEquals("approved", step.firstExit().id());
  }

  @Test
  void theRepetitionOutOfTheRuleRepeatsWithoutAForm() {
    RunStep step = compiled(repeated(APPROVAL, times(PARALLEL, null)),
        Semantics.CURRENT);

    assertTrue(step.repeats());
    assertNull(step.repetition());
  }
}
