package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class TaskBriefsTest {

  private static final String SUBJECT = "assunto";
  private static final String PRIORITY = "prioridade";

  private static Node human() {
    return node("h", NodeKind.HUMAN_TASK);
  }

  private static TaskPresentation presented(Node step,
      ExpressionEngine expressions) {
    RunDriver run = RunDriver.started(around(step));
    return TaskBriefs.of(run.plan(), run.state(), step.id(), expressions)
        .orElseThrow().presentation();
  }

  private static TaskPresentation withResults(Object subject,
      Object priority) {
    Node step = human().with(NodeField.SUBJECT, SUBJECT)
        .with(NodeField.PRIORITY, PRIORITY);
    return presented(step, new ScriptedExpressions()
        .returning(SUBJECT, subject).returning(PRIORITY, priority));
  }

  private static List<NodeField> problemsOf(TaskPresentation presentation) {
    return presentation.problems().stream()
        .map(TaskPresentation.Problem::field).toList();
  }

  @Test
  void computesTheSubjectAndThePriorityOfTheDrawing() {
    TaskPresentation presentation = withResults("  Pedido 12 ", 0.0);

    assertEquals("Pedido 12", presentation.subject());
    assertEquals(0, presentation.priority());
    assertEquals(List.of(), presentation.problems());
  }

  @Test
  void carriesTheInstructionsAndTheExpectedResultAsWritten() {
    Node step = human()
        .with(NodeField.INSTRUCTIONS, " Confira {{o valor}}.\nAssine. ")
        .with(NodeField.EXPECTED_RESULT, "Pedido conferido");

    TaskPresentation presentation = presented(step,
        new ScriptedExpressions());

    assertEquals("Confira {{o valor}}.\nAssine.",
        presentation.instructions());
    assertEquals("Pedido conferido", presentation.expectedResult());
  }

  @Test
  void whatTheDrawingLeavesBlankIsAbsentAndIsNoProblem() {
    TaskPresentation presentation = presented(
        human().with(NodeField.SUBJECT, "  ")
            .with(NodeField.INSTRUCTIONS, ""),
        new ScriptedExpressions());

    assertEquals(new TaskPresentation(null, null, null, null, List.of()),
        presentation);
  }

  @Test
  void anExpressionThatIsNotComputedLeavesTheDefaultAndTheReason() {
    Node step = human().with(NodeField.SUBJECT, SUBJECT);

    TaskPresentation presentation = presented(step,
        new ScriptedExpressions().failing(SUBJECT, "Falta o dado."));

    assertNull(presentation.subject());
    assertEquals(List.of(new TaskPresentation.Problem(NodeField.SUBJECT,
        "Falta o dado.")), presentation.problems());
  }

  @Test
  void aResultOfAnotherTypeOrOutOfTheRangeLeavesTheDefault() {
    for (Object wrong : List.of(-1.0, 11.0, 2.5, "3", true)) {
      TaskPresentation presentation = withResults("Pedido", wrong);

      assertNull(presentation.priority());
      assertEquals(List.of(NodeField.PRIORITY), problemsOf(presentation));
    }
    for (Object wrong : List.of(12.0, false, " ", List.of("Pedido"))) {
      TaskPresentation presentation = withResults(wrong, 10.0);

      assertNull(presentation.subject());
      assertEquals(10, presentation.priority());
      assertEquals(List.of(NodeField.SUBJECT), problemsOf(presentation));
    }
  }

  @Test
  void theReasonNeverShowsTheComputedValue() {
    TaskPresentation presentation = withResults(98765.0, "segredo");

    for (TaskPresentation.Problem problem : presentation.problems()) {
      assertTrue(!problem.reason().contains("98765")
          && !problem.reason().contains("segredo"), problem.reason());
    }
  }

  @Test
  void cutsTheLongSubjectWithoutSplittingACharacter() {
    String limit = "a".repeat(TaskPresentation.MAX_SUBJECT);
    String clef = "\uD834\uDD1E";
    String split = "a".repeat(TaskPresentation.MAX_SUBJECT - 1);

    assertEquals(limit, withResults(limit, 5.0).subject());
    assertEquals(limit, withResults(limit + "b", 5.0).subject());
    assertEquals(split, withResults(split + clef, 5.0).subject());
  }

  @Test
  void theExpressionReadsTheScopeOfTheStep() {
    Node order = withFields(task("Pedido"),
        RunGraphs.field("v", "text").withKey("cliente"));
    Node step = human().with(NodeField.SUBJECT, "etapas.pedido.cliente");
    RunDriver run = RunDriver.started(graph(
        List.of(node("s", NodeKind.START), order, step, end("e")),
        List.of(link("s", "Pedido"), link("Pedido", "h"), link("h", "e"))))
        .apply(complete("Pedido", Map.of("v", "Ana")));

    TaskBrief brief = TaskBriefs.of(run.plan(), run.state(), "h",
        new ScriptedExpressions()).orElseThrow();

    assertEquals("Ana", brief.presentation().subject());
    assertEquals(List.of("Pedido"),
        brief.data().steps().stream().map(TaskData.Step::step).toList());
  }

  @Test
  void onlyTheHumanTaskAndTheApprovalAreBriefed() {
    RunDriver approval = RunDriver
        .started(around(node("h", NodeKind.APPROVAL)));
    RunDriver plain = RunDriver.started(around(task("t")));

    assertTrue(briefOf(approval, "h").isPresent());
    assertEquals(Optional.empty(), briefOf(plain, "t"));
    assertEquals(Optional.empty(), briefOf(plain, "nenhuma"));
  }

  private static Optional<TaskBrief> briefOf(RunDriver run, String ref) {
    return TaskBriefs.of(run.plan(), run.state(), ref,
        new ScriptedExpressions());
  }

  @Test
  void aVersionOfAnEarlierSemanticsIsNotBriefed() {
    Graph drawn = around(human().with(NodeField.INSTRUCTIONS, "Confira"));
    RunDriver run = RunDriver.started(RunLevel.of(drawn,
        PublishedGraphs.none(), new Semantics(3)));

    assertEquals(Optional.empty(), briefOf(run, "h"));
  }
}
