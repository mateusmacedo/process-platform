package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.ContractFields.AFTER;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ASSIGNEE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BEFORE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BRANCH_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BYPASSED_APPROVALS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.CHANGED_STEPS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.DATA_KEY;
import static dev.processplatform.assistance.core.domain.model.ContractFields.DATA_NODE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EDGE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXAMPLES;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPECTED_BRANCH_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPECTED_VISIBLE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPLANATION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_SUGGESTION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_TYPE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ITEM_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.KEY;
import static dev.processplatform.assistance.core.domain.model.ContractFields.KIND;
import static dev.processplatform.assistance.core.domain.model.ContractFields.LABEL;
import static dev.processplatform.assistance.core.domain.model.ContractFields.LIMITATIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.NODE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPEN_QUESTIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPERATIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPERATOR;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPTIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.PARTIAL;
import static dev.processplatform.assistance.core.domain.model.ContractFields.PORT;
import static dev.processplatform.assistance.core.domain.model.ContractFields.QUESTION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.REFERENCES;
import static dev.processplatform.assistance.core.domain.model.ContractFields.REQUIRED;
import static dev.processplatform.assistance.core.domain.model.ContractFields.SOURCE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TARGET_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TEXT;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TYPE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.UNGUARANTEED_DATA;
import static dev.processplatform.assistance.core.domain.model.ContractFields.VALUE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.VALUES;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A proposta conferida de volta na forma do contrato, com os mesmos campos que
 * {@link ProposalContract#read} lê.
 */
final class ProposalWriter {

  private ProposalWriter() {
  }

  static Map<String, Object> write(Proposal proposal) {
    List<Object> operations = new ArrayList<>();
    for (ProposedOperation operation : proposal.operations()) {
      operations.add(write(operation));
    }
    List<Object> questions = new ArrayList<>();
    for (OpenQuestion question : proposal.openQuestions()) {
      questions.add(write(question));
    }
    List<Object> examples = new ArrayList<>();
    for (ProposedExample example : proposal.examples()) {
      examples.add(write(example));
    }
    Map<String, Object> written = new LinkedHashMap<>();
    written.put(OPERATIONS, operations);
    written.put(OPEN_QUESTIONS, questions);
    written.put(EXAMPLES, examples);
    written.put(EXPLANATION, write(proposal.explanation()));
    writeReview(written, proposal);
    if (proposal.partial()) {
      written.put(PARTIAL, true);
    }
    return written;
  }

  private static void writeReview(Map<String, Object> written,
      Proposal proposal) {
    if (!proposal.bypassedApprovals().isEmpty()) {
      written.put(BYPASSED_APPROVALS, proposal.bypassedApprovals());
    }
    List<Object> changes = new ArrayList<>();
    for (StepChange change : proposal.changedSteps()) {
      changes.add(Map.of(NODE_ID, change.nodeId(), BEFORE, change.before(),
          AFTER, change.after()));
    }
    if (!changes.isEmpty()) {
      written.put(CHANGED_STEPS, changes);
    }
    List<Object> unguaranteed = new ArrayList<>();
    for (UnguaranteedData data : proposal.unguaranteedData()) {
      unguaranteed.add(Map.of(NODE_ID, data.nodeId(), BRANCH_ID,
          data.branchId(), DATA_NODE_ID, data.dataNodeId(), DATA_KEY,
          data.dataKey()));
    }
    if (!unguaranteed.isEmpty()) {
      written.put(UNGUARANTEED_DATA, unguaranteed);
    }
  }

  static Map<String, Object> write(OpenQuestion question) {
    return Map.of(QUESTION, question.question(), OPTIONS, question.options(),
        NODE_ID, question.nodeId());
  }

  static Map<String, Object> write(ProposedOperation operation) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(TYPE, operation.type().value());
    values.put(ID, operation.id());
    values.put(NODE_ID, operation.nodeId());
    values.put(PORT, operation.port());
    values.put(TARGET_ID, operation.targetId());
    values.put(EDGE_ID, operation.edgeId());
    values.put(BRANCH_ID, operation.branchId());
    values.put(FIELD_ID, operation.fieldId());
    values.put(KIND, operation.kind());
    values.put(LABEL, operation.label());
    values.put(SOURCE, operation.source());
    values.put(FIELD_TYPE, operation.fieldType());
    values.put(KEY, operation.key());
    values.put(REQUIRED, operation.required());
    values.put(OPTIONS, operation.options());
    values.put(DATA_NODE_ID, operation.dataNodeId());
    values.put(DATA_KEY, operation.dataKey());
    values.put(OPERATOR, operation.operator());
    values.put(VALUE, operation.value());
    values.put(ASSIGNEE, operation.assignee());
    return values;
  }

  static Map<String, Object> write(ProposedExample example) {
    List<Object> values = new ArrayList<>();
    for (ExampleValue value : example.values()) {
      values.add(Map.of(NODE_ID, value.nodeId(), DATA_KEY, value.dataKey(),
          VALUE, value.value()));
    }
    return Map.of(VALUES, values, EXPECTED_BRANCH_ID,
        example.expectedBranchId(), EXPECTED_VISIBLE,
        example.expectedVisible());
  }

  static Map<String, Object> write(Explanation explanation) {
    List<Object> references = new ArrayList<>();
    for (DesignReference reference : explanation.references()) {
      references.add(Map.of(KIND, reference.kind().value(), NODE_ID,
          reference.nodeId(), ITEM_ID, reference.itemId()));
    }
    FieldSuggestion suggestion = explanation.fieldSuggestion();
    return Map.of(TEXT, explanation.text(), REFERENCES, references,
        LIMITATIONS, explanation.limitations(), FIELD_SUGGESTION,
        Map.of(FIELD_ID, suggestion.fieldId(), VALUE, suggestion.value()));
  }
}
