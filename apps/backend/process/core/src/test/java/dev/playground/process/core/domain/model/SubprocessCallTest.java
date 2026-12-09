package dev.playground.process.core.domain.model;

import static dev.playground.process.core.domain.model.TestGraphs.around;
import static dev.playground.process.core.domain.model.TestGraphs.issue;
import static dev.playground.process.core.domain.model.TestGraphs.keys;
import static dev.playground.process.core.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.process.core.ProcessError;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SubprocessCallTest {

  private static final CalledProcess CALLED = new CalledProcess("process-2",
      "Pagamento", 3);

  @Test
  void copiesTheMainDrawingOfThePublishedVersionWithoutLanes() {
    Graph version = around(node("t", NodeKind.TASK))
        .withLanes(List.of(new Lane("l", "Raia")));
    PublishedGraphs published = PublishedGraphs.of(Map.of(CALLED.ref(),
        version));

    SubprocessCall call = SubprocessCall.of(CALLED, published);

    assertEquals(CALLED, call.called());
    assertEquals(version.nodes(), call.process().nodes());
    assertEquals(List.of(), call.process().lanes());
  }

  @Test
  void refusesAVersionThatCannotBeRead() {
    ProcessError error = assertThrows(ProcessError.class,
        () -> SubprocessCall.of(CALLED, PublishedGraphs.none()));

    assertEquals(ProcessError.Code.INVALID_INPUT, error.code());
    assertEquals("Não foi possível ler essa versão do processo.",
        error.getMessage());
  }

  @Test
  void refusesAVersionWithFiveLevelsOfSubprocess() {
    PublishedGraphs published = PublishedGraphs.of(Map.of(CALLED.ref(),
        nested(5)));

    ProcessError error = assertThrows(ProcessError.class,
        () -> SubprocessCall.of(CALLED, published));

    assertEquals("Essa versão já tem 5 níveis de subprocesso; escolha uma "
        + "mais simples.", error.getMessage());
  }

  @Test
  void measuresTheDepthOfNestedSubprocesses() {
    assertEquals(0, SubprocessCall.depthOf(Graph.empty()));
    assertEquals(4, SubprocessCall.depthOf(nested(4)));
  }

  @Test
  void listsTheCalledVersionsAtAnyLevelOnce() {
    Node inner = node("q", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    Node outer = node("p", NodeKind.SUBPROCESS).with(NodeField.CALLED, CALLED)
        .with(NodeField.PROCESS, Graph.of(List.of(inner), List.of()));

    assertEquals(List.of(CALLED.ref()),
        SubprocessCall.calledIn(around(outer)));
  }

  @Test
  void flagsACallToAVersionThatCannotBeRead() {
    Node call = node("p", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(around(call));

    ValidationIssue unreadable = issue(issues, "call-unreadable:p");
    assertEquals("p: não foi possível ler essa versão do processo.",
        unreadable.message());
    assertEquals("called", unreadable.field());
  }

  @Test
  void flagsACallToAVersionThatIsTooDeep() {
    Node call = node("p", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    PublishedGraphs published = PublishedGraphs.of(Map.of(CALLED.ref(),
        nested(5)));

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(around(call), published);

    assertEquals(List.of("call-too-deep:p"), keys(issues));
  }

  @Test
  void acceptsACallToAReadableVersion() {
    Node call = node("p", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    Node notASubprocess = node("t", NodeKind.TASK).with(NodeField.CALLED,
        CALLED);
    PublishedGraphs published = PublishedGraphs.of(Map.of(CALLED.ref(),
        nested(1)));

    assertEquals(List.of(), CallRules.of(around(call), published));
    assertEquals(List.of(), CallRules.of(around(notASubprocess),
        PublishedGraphs.none()));
  }

  /** Um desenho com {@code levels} subprocessos, um dentro do outro. */
  private static Graph nested(int levels) {
    Graph graph = Graph.empty();
    for (int level = 0; level < levels; level++) {
      Node sub = node("p" + level, NodeKind.SUBPROCESS)
          .with(NodeField.PROCESS, graph);
      graph = Graph.of(List.of(sub), List.of());
    }
    return graph;
  }
}
