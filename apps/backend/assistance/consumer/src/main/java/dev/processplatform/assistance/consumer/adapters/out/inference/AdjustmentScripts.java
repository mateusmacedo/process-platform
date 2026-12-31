package dev.processplatform.assistance.consumer.adapters.out.inference;

import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.ScriptedConversation;
import dev.processplatform.inference.ScriptedTurn;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Os roteiros dos ajustes do caso de referência: a condição do ramo de valor
 * alto, a regra da justificativa e o prazo da aprovação.
 *
 * <p>
 * NOTE: valem para o desenho que guarda os identificadores do caso, como o
 * importado; nos demais, responde o roteiro geral da intenção.
 */
final class AdjustmentScripts {

  private static final String NODE_ID = "nodeId";
  private static final String VALUE = "value";

  private AdjustmentScripts() {
  }

  static List<ScriptedConversation> all() {
    return List.of(
        script(
            when(SuggestionIntent.EDIT_BRANCH, "n3", "selection.branchId",
                "b1"),
            SuggestionIntent.EDIT_BRANCH, "set_branch_comparison",
            Map.of(NODE_ID, "n3", "branchId", "b1", "dataNodeId", "n2",
                "dataKey", "valor", "operator", ">", VALUE, "1.000")),
        script(
            when(SuggestionIntent.EDIT_FIELD, "n2", "selection.fieldId", "f3"),
            SuggestionIntent.EDIT_FIELD, "set_field_rule",
            Map.of(NODE_ID, "n2", "fieldId", "f3", "required", true,
                "dataKey", "urgente", "operator", "==", VALUE, "true")),
        script(Map.of("intent", SuggestionIntent.EDIT_DEADLINE.value(),
            "selection.nodeId", "n4"), SuggestionIntent.EDIT_DEADLINE,
            "set_deadline", Map.of(NODE_ID, "n4", VALUE, "2 days")));
  }

  private static Map<String, String> when(SuggestionIntent intent,
      String nodeId, String itemPath, String itemId) {
    Map<String, String> when = new LinkedHashMap<>();
    when.put("intent", intent.value());
    when.put("selection.nodeId", nodeId);
    when.put(itemPath, itemId);
    return when;
  }

  private static ScriptedConversation script(Map<String, String> when,
      SuggestionIntent intent, String tool, Map<String, Object> said) {
    List<ScriptedCall> calls = List.of(
        DescribeProcessScripts.call(intent, "declare_understanding",
            Map.of("understanding",
                "Resposta de teste: ajuste do caso de referência.")),
        DescribeProcessScripts.call(intent, tool, said));
    ScriptedTurn turn = new ScriptedTurn(calls, TurnStatus.COMPLETED,
        new InferenceUsage("deterministic", 0, 0, 0), Duration.ZERO, "");
    return new ScriptedConversation(when, List.of(turn));
  }
}
