package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.nested;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;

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
    PublishedGraphs unreadable = PublishedGraphs.none();
    ProcessError error = assertThrows(ProcessError.class,
        () -> SubprocessCall.of(CALLED, unreadable));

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
  void flagsTheSubprocessThatTakesTheDrawingPastFiveLevels() {
    Node deep = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        nested(5));
    Node limit = node("q", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        nested(4));
    Node task = node("t", NodeKind.TASK).with(NodeField.PROCESS, nested(5));
    Node empty = node("e", NodeKind.SUBPROCESS);

    List<ValidationIssue> issues = CallRules.depthIssues(Graph.of(
        List.of(deep, limit, task, empty), List.of()));

    assertEquals(List.of("call-too-deep:p"), keys(issues));
    assertEquals("p: com ele, o desenho passa de 5 níveis de subprocesso.",
        issues.get(0).message());
    assertEquals("process", issues.get(0).field());
  }

  @Test
  void theValidationFlagsTheDepthOfTheOwnDrawingOnceAtTheRoot() {
    Node deep = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        nested(5));

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(around(deep));

    assertEquals(1, keys(issues).stream()
        .filter("call-too-deep:p"::equals).count());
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
}
