package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A conferência da tarefa automatizada contra o catálogo do pedido, sem
 * conhecer atividade nenhuma pelo nome.
 */
final class ActivityReview {

  private final List<CatalogActivity> catalog;
  private final ExpressionEngine dialect;

  ActivityReview(List<CatalogActivity> catalog, ExpressionEngine dialect) {
    this.catalog = catalog;
    this.dialect = dialect;
  }

  void requireActivity(ProposedOperation operation, Node node) {
    requireAutomated(node);
    CatalogActivity.find(catalog, operation.value())
        .orElseThrow(ActivityReview::unknownReference);
  }

  /** A entrada conferida, com o número fixo na forma canônica. */
  ProposedOperation requireInput(ProposedOperation operation, Node node,
      Graph after, boolean justWritten) {
    requireAutomated(node);
    CatalogActivity activity = CatalogActivity
        .find(catalog, activityOf(node))
        .orElseThrow(ActivityReview::unknownReference);
    CatalogActivity.Input input = activity.input(operation.key())
        .orElseThrow(ActivityReview::unknownReference);
    if (activity.guided() || !input.isWritable()
        || operation.value().isBlank()) {
      throw outOfContract();
    }
    TextWithData text = TextWithData.read(operation.value());
    if (text.citations().isEmpty()) {
      return withFixedValue(operation, input, justWritten);
    }
    requireData(operation, input, text, after);
    return operation;
  }

  /**
   * Recusa a tarefa automatizada nova sem atividade e a que deixa vazia uma
   * entrada obrigatória. A pergunta sobre o bloco adia a conferência.
   */
  void requireComplete(Proposal proposal, Graph before, Graph after) {
    Set<String> askedAbout = proposal.openQuestions().stream()
        .map(OpenQuestion::nodeId).collect(Collectors.toSet());
    for (Node node : after.nodes()) {
      if (node.kind() == NodeKind.AUTOMATED_TASK
          && !askedAbout.contains(node.id())
          && (before.node(node.id()).isEmpty()
              || changesActivity(proposal, node))) {
        requireFilled(node);
      }
    }
  }

  private static boolean changesActivity(Proposal proposal, Node node) {
    return proposal.operations().stream()
        .anyMatch(operation -> operation.type() == OperationType.SET_ACTIVITY
            && operation.nodeId().equals(node.id()));
  }

  private void requireFilled(Node node) {
    CatalogActivity activity = CatalogActivity
        .find(catalog, activityOf(node))
        .orElseThrow(ActivityReview::outOfContract);
    if (activity.guided()) {
      return;
    }
    Set<String> filled = node.data().inputMappings().stream()
        .map(DataMapping::key).collect(Collectors.toSet());
    for (CatalogActivity.Input input : activity.inputs()) {
      if (input.required() && input.isWritable()
          && !filled.contains(input.key())) {
        throw outOfContract();
      }
    }
  }

  private static ProposedOperation withFixedValue(ProposedOperation operation,
      CatalogActivity.Input input, boolean justWritten) {
    boolean readsAmount = justWritten
        && StepBlocks.NUMBER.equals(input.type());
    String value = readsAmount
        ? BrazilianAmount.canonical(operation.value())
            .orElseThrow(ActivityReview::outOfContract)
        : operation.value();
    ComparisonOperators.requireValue(OfferedData.of(new StepField(input.key(),
        input.title(), input.type(), input.required(), input.options(),
        input.key(), null, null, null, null, null)), value);
    return operation.withValue(value);
  }

  private void requireData(ProposedOperation operation,
      CatalogActivity.Input input, TextWithData text, Graph after) {
    boolean isText = StepBlocks.TEXT.equals(input.type());
    if (!isText && !text.isOneCitation()) {
      throw outOfContract();
    }
    for (TextWithData.Citation cited : text.citations()) {
      OfferedData data = OfferedData.readBy(after, operation.nodeId(),
          cited.nodeId(), cited.dataKey());
      if (!isText && !fits(input.type(), data.type())) {
        throw outOfContract();
      }
    }
    if (dialect != null && dialect.check(
        expressionOf(text, isText, after)) instanceof ExpressionEngine.Broken) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_DIALECT);
    }
  }

  private static boolean fits(String inputType, String dataType) {
    return dataType.equals(inputType) || StepBlocks.COMPUTED.equals(dataType)
        || StepBlocks.CHOICE.equals(inputType)
            && StepBlocks.TEXT.equals(dataType);
  }

  /** A mesma expressão que o editor grava na entrada da atividade. */
  private static String expressionOf(TextWithData text, boolean asText,
      Graph after) {
    return text.pieces().stream().map(piece -> switch (piece) {
      case TextWithData.Literal(String written) ->
        ConditionWriting.quoted(written);
      case TextWithData.Citation(String nodeId, String dataKey) -> {
        String path = ExpressionEngine.STEPS_ROOT + "."
            + OfferedData.stepKeyOf(after, nodeId) + "." + dataKey;
        yield asText ? "string(" + path + ")" : path;
      }
    }).collect(Collectors.joining(" + "));
  }

  private static String activityOf(Node node) {
    String written = node.data().text(NodeField.ACTIVITY_TYPE);
    return written == null ? "" : written;
  }

  private static void requireAutomated(Node node) {
    if (node.kind() != NodeKind.AUTOMATED_TASK) {
      throw outOfContract();
    }
  }

  private static RefusedProposal unknownReference() {
    return new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
  }

  private static RefusedProposal outOfContract() {
    return new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
  }
}
