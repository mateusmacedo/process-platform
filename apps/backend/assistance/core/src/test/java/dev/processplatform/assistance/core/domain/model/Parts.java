package dev.processplatform.assistance.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.model.NodeKind;

/** As partes que o modelo entrega, sobre o processo de compra. */
public final class Parts {

  private Parts() {
  }

  public static SuggestionPart comparison(String dataKey, String value) {
    return operation(branchComparison(Purchase.HIGH, dataKey, value));
  }

  public static SuggestionPart operation(ProposedOperation operation) {
    return new SuggestionPart(0, PartKind.OPERATION, operation, null, "",
        null, null, "", 0, "");
  }

  public static SuggestionPart quoting(SuggestionPart part, String excerpt) {
    return new SuggestionPart(part.seq(), part.kind(), part.operation(),
        part.question(), part.understanding(), part.example(),
        part.explanation(), excerpt, part.replaces(), part.reason());
  }

  public static SuggestionPart revision(ProposedOperation operation,
      int replaces, String reason) {
    return new SuggestionPart(0, PartKind.REVISION, operation, null, "", null,
        null, "", replaces, reason);
  }

  public static SuggestionPart understanding(String text) {
    return new SuggestionPart(0, PartKind.UNDERSTANDING, null, null, text,
        null, null, "", 0, "");
  }

  public static SuggestionPart explanation(String text) {
    Explanation explanation = new Explanation(text, List.of(), List.of(),
        new FieldSuggestion("", ""));
    return new SuggestionPart(0, PartKind.EXPLANATION, null, null, "", null,
        explanation, "", 0, "");
  }

  public static ProposedOperation branchComparison(String branchId,
      String dataKey, String value) {
    return new ProposedOperation(OperationType.SET_BRANCH_COMPARISON, "",
        Purchase.DECISION, "", "", "", branchId, "", "", "", "", "", "",
        false, List.of(), Purchase.REQUEST, dataKey, ">", value, "");
  }

  public static ProposedOperation addStep(String id, NodeKind kind,
      String label) {
    return new ProposedOperation(OperationType.ADD_STEP, id, "", "", "", "",
        "", "", kind.value(), label, "", "", "", false, List.of(), "", "", "",
        "", "");
  }

  public static ProposedOperation insertStep(String id, NodeKind kind,
      String label, String edgeId, String port) {
    return new ProposedOperation(OperationType.INSERT_STEP, id, "", port, "",
        edgeId, "", "", kind.value(), label, "", "", "", false, List.of(), "",
        "", "", "", "");
  }

  public static ProposedOperation addBranch(String id, String nodeId,
      String label) {
    return new ProposedOperation(OperationType.ADD_BRANCH, id, nodeId, "", "",
        "", "", "", "", label, "", "", "", false, List.of(), "", "", "", "",
        "");
  }

  public static ProposedOperation connect(String nodeId, String port,
      String targetId) {
    return new ProposedOperation(OperationType.CONNECT, "", nodeId, port,
        targetId, "", "", "", "", "", "", "", "", false, List.of(), "", "",
        "", "", "");
  }

  public static ProposedOperation addNumberField(String id, String nodeId,
      String label, String key) {
    return new ProposedOperation(OperationType.ADD_FIELD, id, nodeId, "", "",
        "", "", "", "", label, "", "number", key, false, List.of(), "", "",
        "", "", "");
  }
}
