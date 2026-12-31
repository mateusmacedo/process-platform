package dev.processplatform.assistance.consumer.adapters.out.inference;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.ScriptedConversation;
import dev.processplatform.inference.ScriptedTurn;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;

/**
 * Os roteiros do caso de referência de "Descrever processo", para a resposta do
 * ambiente sem fornecedor mostrar o exemplo, uma rodada de perguntas por vez.
 */
final class DescribeProcessScripts {

  private static final String CASE_TEXT = "O solicitante informa o valor do pedido";
  private static final String HIGH_VALUE = "Os pedidos de valor alto passam pela Diretoria";
  private static final String THE_OTHERS = "Os demais vão para Compras";
  private static final String URGENCY = "Quando houver urgência, precisa justificar";
  private static final String THRESHOLD_QUESTION = "Que valor exige aprovação da Diretoria?";
  private static final String EXACT_VALUE_QUESTION = "Exatamente R$ 1.000 vai para quem?";
  private static final String REFUSAL_QUESTION = "O que acontece quando a Diretoria recusa o pedido?";
  private static final String A_THOUSAND = "mil";
  private static final String ABOVE_A_THOUSAND = "acima de mil";
  private static final String TO_PURCHASING = "Compras";
  private static final String REFUSED = "O pedido é encerrado como recusado";

  private DescribeProcessScripts() {
  }

  /** WHY: o trecho casa por "contém", e o mais específico vem primeiro. */
  static List<ScriptedConversation> all() {
    return List.of(
        script(wholeProcess(), ABOVE_A_THOUSAND, REFUSED),
        script(wholeProcess(), A_THOUSAND, TO_PURCHASING, REFUSED),
        script(afterAboveAThousand(), ABOVE_A_THOUSAND),
        script(afterAThousand(), A_THOUSAND),
        script(firstRound()));
  }

  private static ScriptedConversation script(List<ScriptedCall> calls,
      String... answers) {
    Map<String, String> when = new LinkedHashMap<>();
    when.put("intent", SuggestionIntent.DESCRIBE_PROCESS.value());
    when.put("text", CASE_TEXT);
    for (int index = 0; index < answers.length; index++) {
      when.put("answers." + index + ".answer", answers[index]);
    }
    ScriptedTurn turn = new ScriptedTurn(calls, TurnStatus.COMPLETED,
        new InferenceUsage("deterministic", 0, 0, 0), Duration.ZERO, "");
    return new ScriptedConversation(when, List.of(turn));
  }

  private static List<ScriptedCall> firstRound() {
    List<ScriptedCall> calls = theRequest();
    calls.add(question(THRESHOLD_QUESTION, List.of()));
    return calls;
  }

  private static List<ScriptedCall> afterAThousand() {
    List<ScriptedCall> calls = theRequest();
    calls.add(question(EXACT_VALUE_QUESTION,
        List.of("Diretoria", TO_PURCHASING)));
    calls.add(question(REFUSAL_QUESTION, List.of()));
    return calls;
  }

  private static List<ScriptedCall> afterAboveAThousand() {
    List<ScriptedCall> calls = theRequest();
    calls.add(understanding(
        "Entendi: acima de R$ 1.000 passa pela Diretoria.", ""));
    calls.add(question(REFUSAL_QUESTION, List.of()));
    return calls;
  }

  private static List<ScriptedCall> wholeProcess() {
    List<ScriptedCall> calls = theRequest();
    calls.addAll(steps());
    calls.addAll(links());
    calls.addAll(routingAndAssignees());
    return calls;
  }

  private static List<ScriptedCall> theRequest() {
    List<ScriptedCall> calls = new ArrayList<>();
    calls.add(understanding("Um pedido com valor, que passa pela Diretoria "
        + "quando é alto e segue para Compras.", CASE_TEXT));
    calls.add(call("add_step",
        Map.of("id", "n1", "kind", "start", "label", "Início")));
    calls.add(call("add_step", Map.of("id", "n2", "kind", "human-task",
        "label", "Informar pedido", "source", CASE_TEXT)));
    calls.add(connect("n1", "out", "n2"));
    calls.add(call("add_field",
        Map.of("id", "f1", "nodeId", "n2", "label", "Valor", "source",
            CASE_TEXT, "fieldType", "number", "key", "valor", "required",
            true)));
    calls.add(call("add_field",
        Map.of("id", "f2", "nodeId", "n2", "label", "Urgente", "source",
            URGENCY, "fieldType", "checkbox", "key", "urgente")));
    calls.add(call("add_field",
        Map.of("id", "f3", "nodeId", "n2", "label", "Justificativa", "source",
            URGENCY, "fieldType", "long-text", "key", "justificativa")));
    calls.add(call("set_field_rule",
        Map.of("nodeId", "n2", "fieldId", "f3", "source", URGENCY, "required",
            true, "dataKey", "urgente", "operator", "==", "value", "true")));
    return calls;
  }

  private static List<ScriptedCall> steps() {
    return List.of(
        call("add_step", Map.of("id", "n3", "kind", "decision", "label",
            "Valor alto?", "source", HIGH_VALUE)),
        call("add_branch", Map.of("id", "b1", "nodeId", "n3", "label",
            "Valor alto", "source", HIGH_VALUE)),
        call("add_branch", Map.of("id", "b2", "nodeId", "n3", "label",
            "Demais", "source", THE_OTHERS)),
        call("add_step", Map.of("id", "n4", "kind", "approval", "label",
            "Aprovação Diretoria", "source", HIGH_VALUE)),
        call("add_step",
            Map.of("id", "n5", "kind", "merge", "label", "Convergência")),
        call("add_step", Map.of("id", "n6", "kind", "human-task", "label",
            TO_PURCHASING, "source", THE_OTHERS)),
        call("add_step", Map.of("id", "n7", "kind", "end", "label", "Fim")),
        call("add_step",
            Map.of("id", "n8", "kind", "end", "label", "Fim de recusa")));
  }

  private static List<ScriptedCall> links() {
    return List.of(connect("n2", "out", "n3"), connect("n3", "b1", "n4"),
        connect("n3", "b2", "n5"), connect("n4", "approved", "n5"),
        connect("n4", "rejected", "n8"), connect("n5", "out", "n6"),
        connect("n6", "out", "n7"));
  }

  private static List<ScriptedCall> routingAndAssignees() {
    return List.of(
        call("set_branch_comparison",
            Map.of("nodeId", "n3", "branchId", "b1", "source", HIGH_VALUE,
                "dataNodeId", "n2", "dataKey", "valor", "operator", ">",
                "value", "1000")),
        call("set_default_branch",
            Map.of("nodeId", "n3", "branchId", "b2", "source", THE_OTHERS)),
        assignee("n2", CASE_TEXT, "o solicitante"),
        assignee("n4", HIGH_VALUE, "Diretoria"),
        assignee("n6", THE_OTHERS, TO_PURCHASING));
  }

  private static ScriptedCall understanding(String said, String excerpt) {
    return call("declare_understanding",
        Map.of("understanding", said, "sourceExcerpt", excerpt));
  }

  private static ScriptedCall question(String asked, List<String> options) {
    return call("ask_question",
        Map.of("question", asked, "options", options));
  }

  private static ScriptedCall connect(String source, String port,
      String target) {
    return call("connect",
        Map.of("nodeId", source, "port", port, "targetId", target));
  }

  private static ScriptedCall assignee(String nodeId, String excerpt,
      String who) {
    return call("set_assignee",
        Map.of("nodeId", nodeId, "source", excerpt, "assignee", who));
  }

  /**
   * WHY: a ferramenta exige todos os argumentos dela, e o roteiro escreve só os
   * que dizem algo.
   */
  private static ScriptedCall call(String tool, Map<String, Object> said) {
    Map<String, Object> arguments = new LinkedHashMap<>();
    argumentsOf(tool)
        .forEach(name -> arguments.put(name, blank(name)));
    arguments.putAll(said);
    return new ScriptedCall(tool, arguments);
  }

  private static Iterable<String> argumentsOf(String tool) {
    return PartTool.offeredTo(SuggestionIntent.DESCRIBE_PROCESS).stream()
        .filter(offered -> offered.definition().name().equals(tool))
        .findFirst().orElseThrow().definition().input().properties().keySet();
  }

  private static Object blank(String argument) {
    return switch (argument) {
      case "required" -> false;
      case "options" -> List.of();
      default -> "";
    };
  }
}
