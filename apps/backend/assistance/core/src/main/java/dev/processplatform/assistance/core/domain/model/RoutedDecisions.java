package dev.processplatform.assistance.core.domain.model;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/** O caminho de cada ramo das decisões que a proposta cria. */
final class RoutedDecisions {

  private RoutedDecisions() {
  }

  /**
   * WHY: a decisão nova que ganha regra passa a decidir sozinha, e o ramo sem
   * condição nem padrão a deixaria sem caminho. A pergunta sobre ela adia a
   * conferência, porque o destino ainda depende da pessoa.
   */
  static void require(Proposal proposal, Graph before, Graph after) {
    for (Node node : after.nodes()) {
      if (isNewAutomaticDecision(proposal, before, node)
          && !isAskedAbout(proposal, node.id())) {
        requireEveryBranchRouted(proposal, node);
      }
    }
  }

  private static boolean isNewAutomaticDecision(Proposal proposal,
      Graph before, Node node) {
    return node.kind() == NodeKind.DECISION && before.node(node.id()).isEmpty()
        && proposal.operations().stream()
            .anyMatch(operation -> isRoutingOf(operation, node.id()));
  }

  private static boolean isRoutingOf(ProposedOperation operation,
      String nodeId) {
    return (operation.type() == OperationType.SET_BRANCH_COMPARISON
        || operation.type() == OperationType.SET_DEFAULT_BRANCH)
        && operation.nodeId().equals(nodeId);
  }

  private static boolean isAskedAbout(Proposal proposal, String nodeId) {
    return proposal.openQuestions().stream()
        .anyMatch(question -> question.nodeId().equals(nodeId));
  }

  private static void requireEveryBranchRouted(Proposal proposal,
      Node decision) {
    String fallback = decision.data().text(NodeField.DEFAULT_BRANCH_ID);
    for (Branch branch : decision.data().branches()) {
      if (!branch.id().equals(fallback)
          && !proposal.compares(decision.id(), branch.id())) {
        throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
      }
    }
  }
}
