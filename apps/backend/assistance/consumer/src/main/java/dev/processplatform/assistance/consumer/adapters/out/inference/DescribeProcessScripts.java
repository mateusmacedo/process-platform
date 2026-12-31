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

  private static final String ADD_STEP = "add_step";
  private static final String ADD_FIELD = "add_field";
  private static final String LABEL = "label";
  private static final String SOURCE = "source";
  private static final String NODE_ID = "nodeId";
  private static final String REQUIRED = "required";
  private static final String FIELD_TYPE = "fieldType";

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
    calls.add(call(ADD_STEP,
        Map.of("id", "n1", "kind", "start", LABEL, "Início")));
    calls.add(call(ADD_STEP, Map.of("id", "n2", "kind", "human-task",
        LABEL, "Informar pedido", SOURCE, CASE_TEXT)));
    calls.add(connect("n1", "out", "n2"));
    calls.add(call(ADD_FIELD,
        Map.of("id", "f1", NODE_ID, "n2", LABEL, "Valor", SOURCE,
            CASE_TEXT, FIELD_TYPE, "number", "key", "valor", REQUIRED,
            true)));
    calls.add(call(ADD_FIELD,
        Map.of("id", "f2", NODE_ID, "n2", LABEL, "Urgente", SOURCE,
            URGENCY, FIELD_TYPE, "checkbox", "key", "urgente")));
    calls.add(call(ADD_FIELD,
        Map.of("id", "f3", NODE_ID, "n2", LABEL, "Justificativa", SOURCE,
            URGENCY, FIELD_TYPE, "long-text", "key", "justificativa")));
    calls.add(call("set_field_rule",
        Map.of(NODE_ID, "n2", "fieldId", "f3", SOURCE, URGENCY, REQUIRED,
            true, "dataKey", "urgente", "operator", "==", "value", "true")));
    return calls;
  }

  private static List<ScriptedCall> steps() {
    return List.of(
        call(ADD_STEP, Map.of("id", "n3", "kind", "decision", LABEL,
            "Valor alto?", SOURCE, HIGH_VALUE)),
        call("add_branch", Map.of("id", "b1", NODE_ID, "n3", LABEL,
            "Valor alto", SOURCE, HIGH_VALUE)),
        call("add_branch", Map.of("id", "b2", NODE_ID, "n3", LABEL,
            "Demais", SOURCE, THE_OTHERS)),
        call(ADD_STEP, Map.of("id", "n4", "kind", "approval", LABEL,
            "Aprovação Diretoria", SOURCE, HIGH_VALUE)),
        call(ADD_STEP,
            Map.of("id", "n5", "kind", "merge", LABEL, "Convergência")),
        call(ADD_STEP, Map.of("id", "n6", "kind", "human-task", LABEL,
            TO_PURCHASING, SOURCE, THE_OTHERS)),
        call(ADD_STEP, Map.of("id", "n7", "kind", "end", LABEL, "Fim")),
        call(ADD_STEP,
            Map.of("id", "n8", "kind", "end", LABEL, "Fim de recusa")));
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
            Map.of(NODE_ID, "n3", "branchId", "b1", SOURCE, HIGH_VALUE,
                "dataNodeId", "n2", "dataKey", "valor", "operator", ">",
                "value", "1000")),
        call("set_default_branch",
            Map.of(NODE_ID, "n3", "branchId", "b2", SOURCE, THE_OTHERS)),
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
        Map.of(NODE_ID, source, "port", port, "targetId", target));
  }

  private static ScriptedCall assignee(String nodeId, String excerpt,
      String who) {
    return call("set_assignee",
        Map.of(NODE_ID, nodeId, SOURCE, excerpt, "assignee", who));
  }

  /**
   * WHY: a ferramenta exige todos os argumentos dela, e o roteiro escreve só os
   * que dizem algo.
   */
  private static ScriptedCall call(String tool, Map<String, Object> said) {
    return call(SuggestionIntent.DESCRIBE_PROCESS, tool, said);
  }

  /** A chamada com todos os argumentos que a ferramenta da intenção exige. */
  static ScriptedCall call(SuggestionIntent intent, String tool,
      Map<String, Object> said) {
    Map<String, Object> arguments = new LinkedHashMap<>();
    argumentsOf(intent, tool)
        .forEach(name -> arguments.put(name, blank(name)));
    arguments.putAll(said);
    return new ScriptedCall(tool, arguments);
  }

  private static Iterable<String> argumentsOf(SuggestionIntent intent,
      String tool) {
    return PartTool.offeredTo(intent).stream()
        .filter(offered -> offered.definition().name().equals(tool))
        .findFirst().orElseThrow().definition().input().properties().keySet();
  }

  private static Object blank(String argument) {
    return switch (argument) {
      case REQUIRED -> false;
      case "options" -> List.of();
      default -> "";
    };
  }
}
