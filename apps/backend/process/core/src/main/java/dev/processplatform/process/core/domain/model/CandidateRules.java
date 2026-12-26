package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeTypes;
import dev.processplatform.process.graph.domain.model.StepCandidate;

/**
 * Os candidatos da tarefa humana e da aprovação: ao menos um, no máximo
 * {@link Candidate#MAX}, sem repetição e sem o responsável junto. Como o
 * responsável, cada um é conferido só na forma: a existência da pessoa, do
 * papel ou do grupo fica com quem atribui a tarefa.
 */
final class CandidateRules {

  private CandidateRules() {
  }

  static List<ValidationIssue> issues(Node node) {
    boolean usesCandidates = NodeTypes.of(node.kind())
        .uses(NodeField.CANDIDATES) && node.data().has(NodeField.CANDIDATES);
    if (!usesCandidates) {
      return List.of();
    }
    List<Candidate> written = node.data().candidates();
    List<ValidationIssue> issues = new ArrayList<>();
    if (written.isEmpty()) {
      issues.add(issue("empty-candidates", node,
          "indique ao menos um candidato"));
    }
    if (!written.stream().allMatch(Candidate::isValid)) {
      issues.add(issue("invalid-candidates", node,
          "há um candidato inválido"));
    }
    if (hasRepeated(written)) {
      issues.add(issue("duplicate-candidates", node,
          "há um candidato repetido"));
    }
    if (written.size() > Candidate.MAX) {
      issues.add(issue("too-many-candidates", node,
          "a tarefa aceita até " + Candidate.MAX + " candidatos"));
    }
    if (node.data().has(NodeField.ASSIGNEE)) {
      issues.add(issue("candidates-with-assignee", node,
          "use os candidatos ou o responsável, e não os dois"));
    }
    return issues;
  }

  private static boolean hasRepeated(List<Candidate> written) {
    List<StepCandidate> valid = written.stream().filter(Candidate::isValid)
        .map(Candidate::interpreted).toList();
    return valid.stream().distinct().count() < valid.size();
  }

  private static ValidationIssue issue(String code, Node node, String text) {
    return ValidationIssue
        .ofNode(code, node.id(), node.name() + ": " + text + ".")
        .about(NodeField.CANDIDATES);
  }
}
