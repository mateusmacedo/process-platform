package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * Os blocos que já existiam e a proposta muda por dentro, na ordem do desenho,
 * com o antes, lido do desenho guardado, e o depois.
 *
 * <p>
 * NOTE: ligar ou inserir um bloco não o muda por dentro.
 */
final class ChangedSteps {

  private static final Set<OperationType> INSIDE_A_STEP = EnumSet.of(
      OperationType.ADD_BRANCH, OperationType.ADD_FIELD,
      OperationType.SET_BRANCH_COMPARISON, OperationType.SET_FIELD_RULE,
      OperationType.SET_DEFAULT_BRANCH, OperationType.SET_ASSIGNEE,
      OperationType.SET_DEADLINE, OperationType.SET_OUTCOME,
      OperationType.SET_ACTIVITY, OperationType.SET_ACTIVITY_INPUT,
      OperationType.RENAME_STEP);

  private ChangedSteps() {
  }

  static List<StepChange> between(Graph stored, Graph after,
      List<ProposedOperation> operations) {
    List<StepChange> changes = new ArrayList<>();
    for (Node node : stored.nodes()) {
      List<ProposedOperation> own = operations.stream()
          .filter(operation -> INSIDE_A_STEP.contains(operation.type())
              && operation.nodeId().equals(node.id()))
          .toList();
      if (!own.isEmpty()) {
        changes.add(new StepChange(node.id(), snapshotOf(stored, node),
            stepAfter(after, node.id(), own)));
      }
    }
    return changes;
  }

  private static Map<String, Object> stepAfter(Graph after, String nodeId,
      List<ProposedOperation> operations) {
    Map<String, Object> step = snapshotOf(after,
        after.node(nodeId).orElseThrow());
    for (ProposedOperation operation : operations) {
      if (operation.type() == OperationType.SET_BRANCH_COMPARISON) {
        compareBranch(step, operation);
      } else if (operation.type() == OperationType.SET_FIELD_RULE) {
        ruleField(step, operation);
      } else if (operation.type() == OperationType.SET_ASSIGNEE) {
        assign(step, operation);
      } else if (operation.type() == OperationType.SET_DEADLINE) {
        step.put(deadlineNameOf(after.node(nodeId).orElseThrow()),
            operation.value());
      }
    }
    return step;
  }

  /**
   * O bloco como a pessoa o vê: com as regras, o responsável e os candidatos.
   *
   * <p>
   * NOTE: a lista de candidatos vazia é escrita, porque não vale para ninguém,
   * e a falta dela, para qualquer membro.
   */
  private static Map<String, Object> snapshotOf(Graph design, Node node) {
    Map<String, Object> step = ModelInput.stepOf(design, node, true);
    writeDeadline(step, node);
    Assignee assignee = node.data().assignee();
    if (assignee != null) {
      Map<String, Object> written = new LinkedHashMap<>();
      written.put(ContractFields.KIND, assignee.kind());
      if (assignee.id() != null) {
        written.put(ContractFields.ID, assignee.id());
      }
      step.put(ContractFields.ASSIGNEE, written);
    }
    if (node.data().has(NodeField.CANDIDATES)) {
      step.put(ContractFields.CANDIDATES,
          node.data().candidates().stream().map(ChangedSteps::candidateOf)
              .toList());
    }
    return step;
  }

  private static void writeDeadline(Map<String, Object> step, Node node) {
    NodeField field = node.kind() == NodeKind.WAIT_EVENT
        ? NodeField.DEADLINE
        : NodeField.DUE_IN;
    Duration deadline = node.data().duration(field);
    if (deadline != null) {
      step.put(deadlineNameOf(node),
          (long) deadline.amount() + " " + deadline.unit());
    }
  }

  private static String deadlineNameOf(Node node) {
    return node.kind() == NodeKind.WAIT_EVENT
        ? ContractFields.DEADLINE
        : ContractFields.DUE_IN;
  }

  private static Map<String, Object> candidateOf(Candidate candidate) {
    Map<String, Object> written = new LinkedHashMap<>();
    written.put(ContractFields.KIND, candidate.kind());
    if (candidate.id() != null) {
      written.put(ContractFields.ID, candidate.id());
    }
    if (candidate.expression() != null) {
      written.put(ContractFields.EXPRESSION, candidate.expression());
    }
    if (candidate.sameUnitAs() != null) {
      written.put(ContractFields.SAME_UNIT_AS, candidate.sameUnitAs());
    }
    return written;
  }

  /**
   * WHY: o modelo escreve quem responde em texto, e não como o desenho. Os
   * candidatos saem, porque o processo recusa o responsável junto deles.
   */
  private static void assign(Map<String, Object> step,
      ProposedOperation operation) {
    step.remove(ContractFields.ASSIGNEE);
    step.remove(ContractFields.CANDIDATES);
    step.put(ContractFields.ASSIGNEE_TEXT, operation.assignee());
  }

  private static void compareBranch(Map<String, Object> step,
      ProposedOperation operation) {
    Map<String, Object> branch = itemOf(step, ContractFields.BRANCHES,
        ContractFields.BRANCH_ID, operation.branchId());
    branch.remove(ContractFields.CONDITION);
    branch.put(ContractFields.COMPARISON, comparisonOf(operation));
  }

  private static void ruleField(Map<String, Object> step,
      ProposedOperation operation) {
    Map<String, Object> field = itemOf(step, ContractFields.FIELDS,
        ContractFields.FIELD_ID, operation.fieldId());
    field.put(ContractFields.REQUIRED, operation.required());
    if (operation.hasComparison()) {
      field.remove(ContractFields.VISIBLE_WHEN);
      field.put(ContractFields.COMPARISON, comparisonOf(operation));
    }
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> itemOf(Map<String, Object> step,
      String list, String idName, String id) {
    for (Object item : (List<Object>) step.get(list)) {
      Map<String, Object> written = (Map<String, Object>) item;
      if (id.equals(written.get(idName))) {
        return written;
      }
    }
    throw new IllegalStateException("item conferido fora do bloco: " + id);
  }

  private static Map<String, Object> comparisonOf(
      ProposedOperation operation) {
    Map<String, Object> comparison = new LinkedHashMap<>();
    comparison.put(ContractFields.DATA_NODE_ID, operation.dataNodeId());
    comparison.put(ContractFields.DATA_KEY, operation.dataKey());
    comparison.put(ContractFields.OPERATOR, operation.operator());
    comparison.put(ContractFields.VALUE, operation.value());
    return comparison;
  }
}
