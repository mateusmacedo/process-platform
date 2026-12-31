package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.domain.model.DesignReference;
import dev.processplatform.assistance.core.domain.model.ExampleValue;
import dev.processplatform.assistance.core.domain.model.Explanation;
import dev.processplatform.assistance.core.domain.model.FieldSuggestion;
import dev.processplatform.assistance.core.domain.model.OpenQuestion;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.ProposedExample;
import dev.processplatform.assistance.core.domain.model.ProposedOperation;
import dev.processplatform.assistance.core.domain.model.StepChange;
import dev.processplatform.assistance.core.domain.model.UnguaranteedData;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * A proposta conferida: o conteúdo depois das revisões, os avisos e a diferença
 * por bloco.
 *
 * @param bypassedApprovals
 *          os blocos de aprovação que a proposta deixa contornar
 * @param changedSteps
 *          cada bloco alterado, antes e depois
 * @param partial
 *          a resposta parou antes de terminar
 * @param unguaranteedData
 *          as comparações com dado de um bloco por onde o fluxo pode não passar
 */
public record ProposalView(List<OperationView> operations,
    List<QuestionView> openQuestions, List<ExampleView> examples,
    ExplanationView explanation, List<String> bypassedApprovals,
    List<StepChangeView> changedSteps, boolean partial,
    @Schema(description = "Comparações com um dado que pode faltar: o bloco "
        + "que o deixa nem sempre é executado antes da decisão.") List<UnguaranteedDataView> unguaranteedData) {

  public record OperationView(String type, String id, String nodeId,
      String port, String targetId, String edgeId, String branchId,
      String fieldId, String kind, String label, String source,
      String fieldType, String key, boolean required, List<String> options,
      String dataNodeId, String dataKey, String operator, String value,
      String assignee) {

    static OperationView of(ProposedOperation operation) {
      return new OperationView(operation.type().value(), operation.id(),
          operation.nodeId(), operation.port(), operation.targetId(),
          operation.edgeId(), operation.branchId(), operation.fieldId(),
          operation.kind(), operation.label(), operation.source(),
          operation.fieldType(), operation.key(), operation.required(),
          operation.options(), operation.dataNodeId(), operation.dataKey(),
          operation.operator(), operation.value(), operation.assignee());
    }
  }

  public record QuestionView(String question, List<String> options,
      String nodeId) {

    static QuestionView of(OpenQuestion question) {
      return new QuestionView(question.question(), question.options(),
          question.nodeId());
    }
  }

  public record ExampleValueView(String nodeId, String dataKey, String value) {

    static ExampleValueView of(ExampleValue value) {
      return new ExampleValueView(value.nodeId(), value.dataKey(),
          value.value());
    }
  }

  public record ExampleView(List<ExampleValueView> values,
      String expectedBranchId, boolean expectedVisible) {

    static ExampleView of(ProposedExample example) {
      return new ExampleView(
          example.values().stream().map(ExampleValueView::of).toList(),
          example.expectedBranchId(), example.expectedVisible());
    }
  }

  public record ReferenceView(String kind, String nodeId, String itemId) {

    static ReferenceView of(DesignReference reference) {
      return new ReferenceView(reference.kind().value(), reference.nodeId(),
          reference.itemId());
    }
  }

  public record FieldSuggestionView(String fieldId, String value) {

    static FieldSuggestionView of(FieldSuggestion suggestion) {
      return new FieldSuggestionView(suggestion.fieldId(), suggestion.value());
    }
  }

  public record ExplanationView(String text, List<ReferenceView> references,
      List<String> limitations, FieldSuggestionView fieldSuggestion) {

    static ExplanationView of(Explanation explanation) {
      return new ExplanationView(explanation.text(),
          explanation.references().stream().map(ReferenceView::of).toList(),
          explanation.limitations(),
          FieldSuggestionView.of(explanation.fieldSuggestion()));
    }
  }

  public record StepChangeView(String nodeId, Map<String, Object> before,
      Map<String, Object> after) {

    static StepChangeView of(StepChange change) {
      return new StepChangeView(change.nodeId(), change.before(),
          change.after());
    }
  }

  public record UnguaranteedDataView(String nodeId, String branchId,
      String dataNodeId, String dataKey) {

    static UnguaranteedDataView of(UnguaranteedData data) {
      return new UnguaranteedDataView(data.nodeId(), data.branchId(),
          data.dataNodeId(), data.dataKey());
    }
  }

  static ProposalView of(Proposal proposal) {
    return new ProposalView(
        proposal.operations().stream().map(OperationView::of).toList(),
        proposal.openQuestions().stream().map(QuestionView::of).toList(),
        proposal.examples().stream().map(ExampleView::of).toList(),
        ExplanationView.of(proposal.explanation()),
        proposal.bypassedApprovals(),
        proposal.changedSteps().stream().map(StepChangeView::of).toList(),
        proposal.partial(), proposal.unguaranteedData().stream()
            .map(UnguaranteedDataView::of).toList());
  }
}
