package dev.processplatform.assistance.core.domain.model;

import java.util.List;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** O nível do desenho que está aberto no editor, e o que se seleciona nele. */
final class OpenLevel {

  private OpenLevel() {
  }

  /** Desce do processo ao nível aberto, um subprocesso por vez. */
  static Graph of(Graph process, List<String> levelPath) {
    Graph level = process;
    for (String nodeId : levelPath) {
      Graph inner = level.node(nodeId).map(node -> node.data().process())
          .orElse(null);
      if (inner == null) {
        throw AssistanceError.invalidField("base.levelPath",
            "O nível aberto não existe mais no desenho.");
      }
      level = inner;
    }
    return level;
  }

  /** Recusa a seleção de um item que o nível não tem. */
  static void requireSelected(Graph level, SuggestionSelection selection) {
    if (!selection.hasNode()) {
      return;
    }
    Node node = level.node(selection.nodeId())
        .orElseThrow(() -> missing("selection.nodeId"));
    if (!selection.branchId().isEmpty()
        && branchOf(node, selection.branchId()) == null) {
      throw missing("selection.branchId");
    }
    if (!selection.fieldId().isEmpty()
        && fieldOf(node, selection.fieldId()) == null) {
      throw missing("selection.fieldId");
    }
  }

  /**
   * Recusa o ajuste da condição ou da regra escrita à mão, que o construtor do
   * painel não lê.
   */
  static void requireReadableRule(Graph level, SuggestionIntent intent,
      SuggestionSelection selection) {
    boolean readable = switch (intent) {
      case EDIT_BRANCH -> isReadableCondition(branchOf(
          level.node(selection.nodeId()).orElseThrow(), selection.branchId())
          .condition());
      case EDIT_FIELD -> isReadableFieldRule(fieldOf(
          level.node(selection.nodeId()).orElseThrow(), selection.fieldId())
          .visibleWhen());
      case DESCRIBE_PROCESS, CHANGE_PROCESS, EDIT_DEADLINE, FILL_FIELD ->
        true;
    };
    if (!readable) {
      throw AssistanceError.advancedExpression();
    }
  }

  private static boolean isReadableCondition(String condition) {
    return condition == null || condition.isBlank()
        || ConditionWriting.readCondition(condition).isPresent()
        || ConditionWriting
            .readPresence(condition, ExpressionEngine.STEPS_ROOT).isPresent();
  }

  private static boolean isReadableFieldRule(String rule) {
    return rule == null || rule.isBlank()
        || ConditionWriting.readFieldRule(rule).isPresent();
  }

  static Branch branchOf(Node node, String branchId) {
    for (Branch branch : node.data().branches()) {
      if (branch.id().equals(branchId)) {
        return branch;
      }
    }
    return null;
  }

  static StepField fieldOf(Node node, String fieldId) {
    for (StepField field : node.data().fields()) {
      if (field.id().equals(fieldId)) {
        return field;
      }
    }
    return null;
  }

  private static AssistanceError missing(String field) {
    return AssistanceError.invalidField(field,
        "O item selecionado não existe mais no desenho.");
  }
}
