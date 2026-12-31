package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * A conferência da proposta contra o pedido e o desenho, com as mesmas regras
 * para qualquer fornecedor (ADR 0065). Uma operação que quebra uma regra
 * recusa a proposta inteira, porque as operações dependem umas das outras.
 */
final class ProposalReview {

  private final SuggestionIntent intent;
  private final SuggestionSelection selection;
  private final Graph design;

  ProposalReview(SuggestionIntent intent, SuggestionSelection selection,
      Graph design) {
    this.intent = intent;
    this.selection = selection;
    this.design = design;
  }

  ProposalVerdict of(Map<String, Object> output) {
    try {
      Proposal proposal = ProposalContract.read(output);
      return ProposalVerdict.accepted(reviewed(proposal));
    } catch (RefusedProposal refused) {
      return ProposalVerdict.refused(refused.reason());
    }
  }

  /** Confere o conjunto montado por partes como uma resposta inteira. */
  ProposalVerdict of(Proposal assembled) {
    try {
      ProposalContract.requireShape(assembled);
      return ProposalVerdict.accepted(reviewed(assembled));
    } catch (RefusedProposal refused) {
      return ProposalVerdict.refused(refused.reason());
    }
  }

  /**
   * Confere o que já chegou, sem exigir o que só o conjunto completo tem.
   *
   * <p>
   * NOTE: a decisão nova pode ligar a porta de um ramo que ainda vem.
   */
  Optional<SuggestionFailure> refusalSoFar(Proposal unfinished) {
    try {
      ProposalContract.requireShape(unfinished);
      requireContents(unfinished,
          ProposedDesign.awaitingBranches(design, selection));
      return Optional.empty();
    } catch (RefusedProposal refused) {
      return Optional.of(refused.reason());
    }
  }

  private Proposal reviewed(Proposal proposal) {
    if (proposal.saysNothing()) {
      throw outOfContract();
    }
    Graph after = requireContents(proposal,
        new ProposedDesign(design, selection));
    if (intent == SuggestionIntent.DESCRIBE_PROCESS) {
      requireRoutedDecisions(proposal, after);
    }
    List<String> bypassed = GuardedApprovals.bypassed(design, after);
    List<StepChange> changes = selection.hasNode()
        ? List.of()
        : ChangedSteps.between(design, after, proposal.operations());
    return proposal.reviewed(bypassed, changes);
  }

  /** O desenho como ficaria, depois de conferir cada item da proposta. */
  private Graph requireContents(Proposal proposal, ProposedDesign proposed) {
    for (ProposedOperation operation : proposal.operations()) {
      requireAllowed(operation);
      proposed.create(operation);
    }
    proposal.operations().forEach(proposed::link);
    Graph after = proposed.graph();
    for (ProposedOperation operation : proposal.operations()) {
      requireMeaning(proposal, operation, proposed, after);
    }
    for (OpenQuestion question : proposal.openQuestions()) {
      requireQuestion(question, proposed);
    }
    for (ProposedExample example : proposal.examples()) {
      requireExample(example, after);
    }
    requireExplanation(proposal.explanation(), proposed);
    return after;
  }

  private void requireAllowed(ProposedOperation operation) {
    if (!intent.allows(operation.type())) {
      throw outOfContract();
    }
  }

  /** O que a operação diz, conferido no desenho com a proposta inteira. */
  private void requireMeaning(Proposal proposal, ProposedOperation operation,
      ProposedDesign proposed, Graph after) {
    OperationType type = operation.type();
    if (type == OperationType.SET_BRANCH_COMPARISON) {
      requireComparison(operation,
          proposed.changeableNode(operation.nodeId()), after);
    } else if (type == OperationType.SET_DEFAULT_BRANCH) {
      requireDefaultBranch(proposal, operation);
    } else if (type == OperationType.SET_FIELD_RULE) {
      requireRule(operation, proposed.changeableNode(operation.nodeId()));
    } else if (type == OperationType.SET_ASSIGNEE) {
      requireAssignee(operation,
          proposed.changeableNode(operation.nodeId()));
    }
  }

  /** O ramo que a decisão segue quando nenhuma condição vale. */
  private void requireDefaultBranch(Proposal proposal,
      ProposedOperation operation) {
    requireSelected(operation.branchId(), selection.branchId());
    if (isCompared(proposal, operation.nodeId(), operation.branchId())) {
      throw outOfContract();
    }
  }

  /**
   * WHY: a decisão nova que ganha regra passa a decidir sozinha, e o ramo sem
   * condição nem padrão a deixaria sem caminho. A pergunta sobre ela adia a
   * conferência, porque o destino ainda depende da pessoa.
   */
  private void requireRoutedDecisions(Proposal proposal, Graph after) {
    for (Node node : after.nodes()) {
      if (isNewAutomaticDecision(proposal, node)
          && !isAskedAbout(proposal, node.id())) {
        requireEveryBranchRouted(proposal, node);
      }
    }
  }

  private boolean isNewAutomaticDecision(Proposal proposal, Node node) {
    return node.kind() == NodeKind.DECISION && design.node(node.id()).isEmpty()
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
          && !isCompared(proposal, decision.id(), branch.id())) {
        throw outOfContract();
      }
    }
  }

  private static boolean isCompared(Proposal proposal, String nodeId,
      String branchId) {
    return proposal.operations().stream()
        .anyMatch(operation -> operation
            .type() == OperationType.SET_BRANCH_COMPARISON
            && operation.nodeId().equals(nodeId)
            && operation.branchId().equals(branchId));
  }

  private void requireComparison(ProposedOperation operation, Node decision,
      Graph after) {
    if (OpenLevel.branchOf(decision, operation.branchId()) == null) {
      throw unknownReference();
    }
    requireSelected(operation.branchId(), selection.branchId());
    OfferedData data = OfferedData.readBy(after, decision.id(),
        operation.dataNodeId(), operation.dataKey());
    ComparisonOperators.requireInBranch(data, operation.operator(),
        operation.value());
  }

  private void requireRule(ProposedOperation operation, Node node) {
    if (OpenLevel.fieldOf(node, operation.fieldId()) == null) {
      throw unknownReference();
    }
    requireSelected(operation.fieldId(), selection.fieldId());
    if (operation.hasComparison()) {
      OfferedData data = OfferedData.before(node, operation.fieldId(),
          operation.dataKey());
      ComparisonOperators.requireInField(data, operation.operator(),
          operation.value());
    }
  }

  /** Com um ramo ou um campo selecionado, só ele muda. */
  private static void requireSelected(String itemId, String selectedId) {
    if (!selectedId.isEmpty() && !selectedId.equals(itemId)) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_SELECTION);
    }
  }

  private static void requireAssignee(ProposedOperation operation,
      Node node) {
    if (!StepBlocks.takesAssignee(node.kind())
        || operation.assignee().isBlank()) {
      throw outOfContract();
    }
  }

  private static void requireQuestion(OpenQuestion question,
      ProposedDesign proposed) {
    if (question.question().isBlank()) {
      throw outOfContract();
    }
    if (!question.nodeId().isEmpty()) {
      proposed.existingNode(question.nodeId());
    }
  }

  private void requireExample(ProposedExample example, Graph after) {
    if (intent == SuggestionIntent.DESCRIBE_PROCESS
        || example.values().isEmpty()) {
      throw outOfContract();
    }
    Node selected = after.node(selection.nodeId()).orElseThrow();
    if (intent == SuggestionIntent.EDIT_BRANCH
        && OpenLevel.branchOf(selected,
            example.expectedBranchId()) == null) {
      throw unknownReference();
    }
    for (ExampleValue value : example.values()) {
      ComparisonOperators.requireValue(dataOf(value, selected, after),
          value.value());
    }
  }

  private OfferedData dataOf(ExampleValue value, Node selected,
      Graph after) {
    return intent == SuggestionIntent.EDIT_BRANCH
        ? OfferedData.readBy(after, selected.id(), value.nodeId(),
            value.dataKey())
        : OfferedData.before(selected, selection.fieldId(),
            value.dataKey());
  }

  private static void requireExplanation(Explanation explanation,
      ProposedDesign proposed) {
    for (DesignReference reference : explanation.references()) {
      requireReference(reference, proposed.existingNode(reference.nodeId()));
    }
    if (!explanation.fieldSuggestion().isEmpty()) {
      throw outOfContract();
    }
  }

  private static void requireReference(DesignReference reference,
      Node node) {
    boolean exists = switch (reference.kind()) {
      case STEP -> true;
      case BRANCH -> OpenLevel.branchOf(node, reference.itemId()) != null;
      case FIELD -> OpenLevel.fieldOf(node, reference.itemId()) != null;
    };
    if (!exists) {
      throw unknownReference();
    }
  }

  private static RefusedProposal outOfContract() {
    return new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
  }

  private static RefusedProposal unknownReference() {
    return new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
  }
}
