package dev.playground.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * As recusas da chamada a subprocesso viram problemas do nó: a versão
 * chamada precisa existir e ter menos de {@value SubprocessCall#MAX_DEPTH}
 * níveis de subprocesso. No editor elas só barravam a escolha da versão;
 * aqui valem também para o desenho que chega pronto.
 */
final class CallRules {

  static final String UNREADABLE = "call-unreadable";
  static final String TOO_DEEP = "call-too-deep";

  private CallRules() {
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
    if (SubprocessCall.depthOf(version.get()) >= SubprocessCall.MAX_DEPTH) {
      return List.of(issue(TOO_DEEP, node, SubprocessCall.TOO_DEEP));
    }
    return List.of();
  }

  private static ValidationIssue issue(String code, Node node, String text) {
    String sentence = Character.toLowerCase(text.charAt(0))
        + text.substring(1);
    return ValidationIssue
        .ofNode(code, node.id(), node.name() + ": " + sentence)
        .about(NodeField.CALLED);
  }
}
