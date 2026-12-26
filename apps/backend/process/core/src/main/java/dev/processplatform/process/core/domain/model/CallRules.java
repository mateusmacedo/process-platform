package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;

/**
 * As recusas da chamada a subprocesso viram problemas do nó, no desenho
 * escolhido no editor e no que chega pronto: a versão chamada precisa existir,
 * ter menos de {@value SubprocessCalls#MAX_DEPTH} níveis de subprocesso e um
 * Início sem gatilho por onde a chamada começa.
 */
final class CallRules {

  static final String UNREADABLE = "call-unreadable";
  static final String TOO_DEEP = "call-too-deep";
  static final String NO_CALL_START = "call-start";

  private CallRules() {
  }

  /**
   * O desenho principal não passa de {@value SubprocessCalls#MAX_DEPTH}
   * níveis de subprocesso: o problema fica no subprocesso da raiz cujo canvas
   * passa do limite, uma vez, na raiz.
   */
  static List<ValidationIssue> depthIssues(Graph root) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : root.nodes()) {
      Graph inner = node.data().process();
      boolean tooDeep = node.kind() == NodeKind.SUBPROCESS && inner != null
          && 1 + SubprocessCalls.depthOf(inner) > SubprocessCalls.MAX_DEPTH;
      if (tooDeep) {
        issues.add(ValidationIssue.ofNode(TOO_DEEP, node.id(), node.name()
            + ": com ele, o desenho passa de " + SubprocessCalls.MAX_DEPTH
            + " níveis de subprocesso.").about(NodeField.PROCESS));
      }
    }
    return issues;
  }

  static List<ValidationIssue> of(Graph graph, PublishedGraphs published) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : graph.nodes()) {
      CalledProcess called = node.data().called();
      if (node.kind() == NodeKind.SUBPROCESS && called != null) {
        issues.addAll(callIssues(node, called, published));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> callIssues(Node node,
      CalledProcess called, PublishedGraphs published) {
    Optional<Graph> version = published.find(called.ref());
    if (version.isEmpty()) {
      return List.of(issue(UNREADABLE, node, SubprocessCall.UNREADABLE));
    }
    if (SubprocessCalls.depthOf(version.get()) >= SubprocessCalls.MAX_DEPTH) {
      return List.of(issue(TOO_DEEP, node, SubprocessCall.TOO_DEEP));
    }
    return startsByCall(version.get())
        ? List.of()
        : List.of(issue(NO_CALL_START, node,
            "O processo chamado precisa ter um Início sem gatilho, e um só, "
                + "para a chamada começar por ele."));
  }

  /**
   * WHY: a chamada começa pelo Início sem gatilho, e ignora os outros (BPMN
   * 10.4.2). A versão sem Início nenhum não é publicada, e fica fora daqui.
   */
  private static boolean startsByCall(Graph version) {
    List<Node> starts = version.nodes().stream()
        .filter(node -> node.kind() == NodeKind.START).toList();
    long plain = starts.stream()
        .filter(start -> !start.data().hasEventDefinition()).count();
    return starts.isEmpty() || plain == 1;
  }

  private static ValidationIssue issue(String code, Node node, String text) {
    String sentence = Character.toLowerCase(text.charAt(0))
        + text.substring(1);
    return ValidationIssue
        .ofNode(code, node.id(), node.name() + ": " + sentence)
        .about(NodeField.CALLED);
  }
}
