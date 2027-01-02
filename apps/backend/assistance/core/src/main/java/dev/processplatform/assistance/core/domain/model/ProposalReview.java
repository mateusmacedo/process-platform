package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A conferência da proposta contra o pedido e o desenho, com as mesmas regras
 * para qualquer fornecedor (ADR 0065). Uma operação que quebra uma regra
 * recusa a proposta inteira, porque as operações dependem umas das outras.
 */
final class ProposalReview {

  private static final Pattern DEADLINE_VALUE = Pattern.compile(
      "[1-9]\\d{0,2} (" + String.join("|", Duration.UNITS) + ")");

  private final SuggestionIntent intent;
  private final SuggestionSelection selection;
  private final Graph design;
  private final ExpressionEngine dialect;
  private final List<CatalogActivity> catalog;
  private final ActivityReview activities;
  private final Predicate<Object> justWritten;

  ProposalReview(SuggestionIntent intent, SuggestionSelection selection,
      Graph design) {
    this(intent, selection, design, null);
  }

  /**
   * A conferência que também recusa, com {@code out_of_dialect}, a regra que a
   * linguagem de expressão não aceita.
   */
  ProposalReview(SuggestionIntent intent, SuggestionSelection selection,
      Graph design, ExpressionEngine dialect) {
    this(intent, selection, design, dialect, List.of());
  }

  /** A conferência que também conhece as atividades do catálogo. */
  ProposalReview(SuggestionIntent intent, SuggestionSelection selection,
      Graph design, ExpressionEngine dialect, List<CatalogActivity> catalog) {
    this(intent, selection, design, dialect, catalog, content -> true);
  }

  private ProposalReview(SuggestionIntent intent, SuggestionSelection selection,
      Graph design, ExpressionEngine dialect, List<CatalogActivity> catalog,
      Predicate<Object> justWritten) {
    this.intent = intent;
    this.selection = selection;
    this.design = design;
    this.dialect = dialect;
    this.catalog = catalog;
    this.activities = new ActivityReview(catalog, dialect);
    this.justWritten = justWritten;
  }

  /**
   * A mesma conferência sobre partes já aceitas, em que só o conteúdo de
   * {@code candidate} ainda está como o modelo escreveu.
   *
   * <p>
   * WHY: o número só pode ser lido uma vez: "1,234" vira "1.234", que lido de
   * novo seria mil duzentos e trinta e quatro.
   */
  ProposalReview reading(SuggestionPart candidate) {
    return new ProposalReview(intent, selection, design, dialect, catalog,
        content -> content == candidate.operation()
            || content == candidate.example());
  }

  /** A mesma conferência, sem ler de novo os valores já canônicos. */
  ProposalReview ofAcceptedParts() {
    return new ProposalReview(intent, selection, design, dialect, catalog,
        content -> false);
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
   * Confere o que já chegou, sem exigir o que só o conjunto completo tem, e
   * devolve a proposta com os valores canônicos.
   *
   * <p>
   * NOTE: a decisão nova pode ligar a porta de um ramo que ainda vem.
   */
  ProposalVerdict ofUnfinished(Proposal unfinished) {
    try {
      ProposalContract.requireShape(unfinished);
      return ProposalVerdict.accepted(requireContents(unfinished,
          ProposedDesign.awaitingBranches(design, selection)).proposal());
    } catch (RefusedProposal refused) {
      return ProposalVerdict.refused(refused.reason());
    }
  }

  private Proposal reviewed(Proposal proposal) {
    if (proposal.saysNothing()) {
      throw outOfContract();
    }
    ProposedDesign proposed = new ProposedDesign(design, selection);
    CheckedContents checked = requireContents(proposal, proposed);
    Proposal canonical = checked.proposal();
    Graph after = checked.after();
    if (intent.drawsTheLevel()) {
      proposed.requireInputsWithinLimit();
      requireRoutedDecisions(canonical, after);
      activities.requireComplete(canonical, design, after);
      requireNoLostData(canonical, after);
    }
    List<String> bypassed = GuardedApprovals.bypassed(design, after);
    List<StepChange> changes = selection.hasNode()
        ? List.of()
        : ChangedSteps.between(design, after, canonical.operations());
    return canonical.reviewed(bypassed, changes,
        unguaranteedDataOf(canonical, after));
  }

  /** O desenho como ficaria e a proposta com os valores canônicos. */
  private record CheckedContents(Graph after, Proposal proposal) {
  }

  /** Confere cada item da proposta contra o desenho como ficaria. */
  private CheckedContents requireContents(Proposal proposal,
      ProposedDesign proposed) {
    for (ProposedOperation operation : proposal.operations()) {
      requireAllowed(operation);
      proposed.create(operation);
    }
    proposal.operations().forEach(proposed::link);
    requireOneRulePerTarget(proposal);
    Graph after = proposed.graph();
    List<ProposedOperation> operations = new ArrayList<>();
    for (ProposedOperation operation : proposal.operations()) {
      operations.add(requireMeaning(proposal, operation, proposed, after));
    }
    for (OpenQuestion question : proposal.openQuestions()) {
      requireQuestion(question, proposed);
    }
    List<ProposedExample> examples = new ArrayList<>();
    for (ProposedExample example : proposal.examples()) {
      examples.add(requireExample(example, after));
    }
    requireExplanation(proposal.explanation(), proposed);
    return new CheckedContents(after,
        proposal.withContents(operations, examples));
  }

  /**
   * Num ajuste, duas regras para o mesmo alvo não dizem qual vale; o desfecho,
   * a atividade e a entrada dela são um só em qualquer pedido.
   */
  private void requireOneRulePerTarget(Proposal proposal) {
    Set<List<String>> targets = new HashSet<>();
    for (ProposedOperation operation : proposal.operations()) {
      List<String> target = List.of(operation.type().value(),
          operation.nodeId(), operation.branchId(), operation.fieldId(),
          operation.key());
      if (hasOneValue(operation.type()) && !targets.add(target)) {
        throw outOfContract();
      }
    }
  }

  private boolean hasOneValue(OperationType type) {
    return type == OperationType.SET_OUTCOME
        || type == OperationType.SET_ACTIVITY
        || type == OperationType.SET_ACTIVITY_INPUT
        || intent != SuggestionIntent.DESCRIBE_PROCESS && isRule(type);
  }

  private static boolean isRule(OperationType type) {
    return type == OperationType.SET_BRANCH_COMPARISON
        || type == OperationType.SET_FIELD_RULE
        || type == OperationType.SET_DEADLINE;
  }

  private static List<UnguaranteedData> unguaranteedDataOf(Proposal proposal,
      Graph after) {
    List<UnguaranteedData> unguaranteed = new ArrayList<>();
    for (ProposedOperation operation : proposal.operations()) {
      if (operation.type() == OperationType.SET_BRANCH_COMPARISON
          && !GraphPaths.alwaysBefore(after, operation.nodeId())
              .contains(operation.dataNodeId())) {
        unguaranteed.add(new UnguaranteedData(operation.nodeId(),
            operation.branchId(), operation.dataNodeId(),
            operation.dataKey()));
      }
    }
    return unguaranteed;
  }

  private void requireAllowed(ProposedOperation operation) {
    if (!intent.allows(operation.type())) {
      throw outOfContract();
    }
  }

  /** A operação conferida no desenho, com o valor na forma canônica. */
  private ProposedOperation requireMeaning(Proposal proposal,
      ProposedOperation operation, ProposedDesign proposed, Graph after) {
    OperationType type = operation.type();
    if (type == OperationType.SET_BRANCH_COMPARISON) {
      return requireComparison(operation,
          proposed.changeableNode(operation.nodeId()), after);
    }
    if (type == OperationType.SET_FIELD_RULE) {
      return requireRule(operation,
          proposed.changeableNode(operation.nodeId()));
    }
    if (type == OperationType.SET_DEFAULT_BRANCH) {
      requireDefaultBranch(proposal, operation);
    } else if (type == OperationType.SET_ASSIGNEE) {
      requireAssignee(operation,
          proposed.changeableNode(operation.nodeId()));
    } else if (type == OperationType.SET_DEADLINE) {
      requireDeadline(operation,
          proposed.changeableNode(operation.nodeId()));
    } else if (type == OperationType.SET_ACTIVITY) {
      activities.requireActivity(operation,
          proposed.changeableNode(operation.nodeId()));
    } else if (type == OperationType.SET_ACTIVITY_INPUT) {
      return activities.requireInput(operation,
          proposed.changeableNode(operation.nodeId()), after,
          justWritten.test(operation));
    }
    return operation;
  }

  private void requireDeadline(ProposedOperation operation, Node node) {
    if (intent == SuggestionIntent.EDIT_DEADLINE) {
      requireSelected(node.id(), selection.nodeId());
    }
    if (!DEADLINE_VALUE.matcher(operation.value()).matches()
        || !StepBlocks.takesDeadline(node)) {
      throw outOfContract();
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
   * Recusa a proposta que tira um bloco e deixa uma condição lendo o dado dele.
   */
  private void requireNoLostData(Proposal proposal, Graph after) {
    for (String lost : keysOnlyIn(design, after)) {
      Pattern reading = Pattern.compile(
          "\\b" + ExpressionEngine.STEPS_ROOT + "\\." + lost + "\\b");
      for (Node node : after.nodes()) {
        for (Branch branch : node.data().branches()) {
          if (branch.condition() != null
              && reading.matcher(branch.condition()).find()
              && !isCompared(proposal, node.id(), branch.id())) {
            throw unknownReference();
          }
        }
      }
    }
  }

  private static Set<String> keysOnlyIn(Graph before, Graph after) {
    Set<String> keys = new HashSet<>();
    OfferedStep.of(before).forEach(step -> keys.add(step.key()));
    OfferedStep.of(after).forEach(step -> keys.remove(step.key()));
    return keys;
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

  private ProposedOperation requireComparison(ProposedOperation operation,
      Node decision, Graph after) {
    if (OpenLevel.branchOf(decision, operation.branchId()) == null) {
      throw unknownReference();
    }
    requireSelected(operation.branchId(), selection.branchId());
    OfferedData data = OfferedData.readBy(after, decision.id(),
        operation.dataNodeId(), operation.dataKey());
    ProposedOperation canonical = read(operation, data);
    ComparisonOperators.requireInBranch(data, canonical.operator(),
        canonical.value());
    if (dialect != null) {
      String reference = ExpressionEngine.STEPS_ROOT + "."
          + OfferedData.stepKeyOf(after, canonical.dataNodeId()) + "."
          + canonical.dataKey();
      requireInDialect(dialect.check(written(reference, data, canonical)));
    }
    return canonical;
  }

  private ProposedOperation requireRule(ProposedOperation operation,
      Node node) {
    if (OpenLevel.fieldOf(node, operation.fieldId()) == null) {
      throw unknownReference();
    }
    requireSelected(operation.fieldId(), selection.fieldId());
    if (!operation.hasComparison()) {
      return operation;
    }
    OfferedData data = OfferedData.before(node, operation.fieldId(),
        operation.dataKey());
    ProposedOperation canonical = read(operation, data);
    ComparisonOperators.requireInField(data, canonical.operator(),
        canonical.value());
    if (dialect != null) {
      String reference = ExpressionEngine.FORM_ROOT + "."
          + canonical.dataKey();
      requireInDialect(
          dialect.checkFormRule(written(reference, data, canonical)));
    }
    return canonical;
  }

  private static String written(String reference, OfferedData data,
      ProposedOperation operation) {
    return ConditionWriting.write(reference, data.type(), operation.operator(),
        operation.value());
  }

  private static void requireInDialect(ExpressionEngine.Check check) {
    if (check instanceof ExpressionEngine.Broken) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_DIALECT);
    }
  }

  private ProposedOperation read(ProposedOperation operation,
      OfferedData data) {
    return justWritten.test(operation)
        ? operation.withValue(canonicalValue(data, operation.value()))
        : operation;
  }

  /**
   * O número que a pessoa escreveu em português na forma com ponto decimal; o
   * valor dos demais tipos e o das perguntas de presença ficam como vieram. O
   * dado calculado, sem tipo declarado, só é lido quando o valor parece um
   * número com separador, escala ou moeda.
   */
  private static String canonicalValue(OfferedData data, String value) {
    boolean number = StepBlocks.NUMBER.equals(data.type())
        || StepBlocks.COMPUTED.equals(data.type())
            && BrazilianAmount.resemblesAmount(value);
    if (!number || value.isEmpty()) {
      return value;
    }
    return BrazilianAmount.canonical(value)
        .orElseThrow(ProposalReview::outOfContract);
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

  private ProposedExample requireExample(ProposedExample example, Graph after) {
    if (intent.drawsTheLevel() || intent == SuggestionIntent.FILL_FIELD
        || example.values().isEmpty()) {
      throw outOfContract();
    }
    Node selected = after.node(selection.nodeId()).orElseThrow();
    if (intent == SuggestionIntent.EDIT_BRANCH
        && OpenLevel.branchOf(selected,
            example.expectedBranchId()) == null) {
      throw unknownReference();
    }
    List<ExampleValue> values = new ArrayList<>();
    for (ExampleValue value : example.values()) {
      OfferedData data = dataOf(value, selected, after);
      String canonical = justWritten.test(example)
          ? canonicalValue(data, value.value())
          : value.value();
      ComparisonOperators.requireValue(data, canonical);
      values.add(new ExampleValue(value.nodeId(), value.dataKey(), canonical));
    }
    return new ProposedExample(values, example.expectedBranchId(),
        example.expectedVisible());
  }

  private OfferedData dataOf(ExampleValue value, Node selected,
      Graph after) {
    return intent == SuggestionIntent.EDIT_BRANCH
        ? OfferedData.readBy(after, selected.id(), value.nodeId(),
            value.dataKey())
        : OfferedData.before(selected, selection.fieldId(),
            value.dataKey());
  }

  private void requireExplanation(Explanation explanation,
      ProposedDesign proposed) {
    for (DesignReference reference : explanation.references()) {
      requireReference(reference, proposed.existingNode(reference.nodeId()));
    }
    if (intent != SuggestionIntent.FILL_FIELD
        && !explanation.fieldSuggestion().isEmpty()) {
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
