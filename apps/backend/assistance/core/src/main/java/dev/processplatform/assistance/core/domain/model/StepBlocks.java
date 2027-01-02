package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

/** Os blocos e os tipos de campo que uma proposta pode criar. */
final class StepBlocks {

  private static final Set<NodeKind> KINDS = EnumSet.of(NodeKind.START,
      NodeKind.HUMAN_TASK, NodeKind.AUTOMATED_TASK, NodeKind.DECISION,
      NodeKind.APPROVAL, NodeKind.MERGE, NodeKind.END);

  static final String TEXT = "text";
  static final String LONG_TEXT = "long-text";
  static final String NUMBER = "number";
  static final String DATE = "date";
  static final String CHOICE = "choice";
  static final String CHECKBOX = "checkbox";
  /** O dado que uma expressão calcula, sem tipo declarado no desenho. */
  static final String COMPUTED = "computed";
  static final String GROUP = "group";
  /** O desfecho que não está na lista e por isso leva nome. */
  static final String OTHER_OUTCOME = "other";

  static final List<String> FIELD_TYPES = List.of(TEXT, LONG_TEXT, NUMBER,
      DATE, CHOICE, CHECKBOX);

  private StepBlocks() {
  }

  static List<String> kindCodes() {
    List<String> codes = new ArrayList<>();
    for (NodeKind kind : KINDS) {
      codes.add(kind.value());
    }
    return codes;
  }

  static NodeKind kindOf(String code) {
    for (NodeKind kind : KINDS) {
      if (kind.value().equals(code)) {
        return kind;
      }
    }
    throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
  }

  /**
   * Têm prazo a tarefa humana, a aprovação e a espera de evento que não tem
   * relógio próprio, que o editor acusa como prazo em conflito.
   */
  static boolean takesDeadline(Node node) {
    return node.kind() == NodeKind.HUMAN_TASK
        || node.kind() == NodeKind.APPROVAL
        || node.kind() == NodeKind.WAIT_EVENT && !isTimed(node);
  }

  private static boolean isTimed(Node node) {
    return node.data().eventDefinitions().stream()
        .anyMatch(EventDefinition.TimerDefinition.class::isInstance);
  }

  /** Só a tarefa humana e a aprovação têm responsável. */
  static boolean takesAssignee(NodeKind kind) {
    return kind == NodeKind.HUMAN_TASK || kind == NodeKind.APPROVAL;
  }
}
