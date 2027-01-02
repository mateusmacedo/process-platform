package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.inference.domain.model.OutputShape;

class PartToolTest {

  @ParameterizedTest
  @CsvSource({"EDIT_BRANCH, set_branch_comparison",
      "EDIT_FIELD, set_field_rule"})
  void offersOnlyTheOperationOfAnEditingIntent(SuggestionIntent intent,
      String operation) {
    assertEquals(
        List.of("declare_understanding", operation, "ask_question", "explain",
            "revise_understanding", "revise_operation", "revise_question",
            "revise_explanation"),
        namesOf(intent));
  }

  @Test
  void offersToWhoeverDescribesAProcessWhatDoesNotReplaceTheDesign() {
    assertEquals(
        OperationType.values().length
            - OperationType.replacingWhatExists().size() + 7,
        namesOf(SuggestionIntent.DESCRIBE_PROCESS).size());
  }

  @Test
  void offersEveryOperationToWhoeverChangesAProcess() {
    assertEquals(OperationType.values().length + 7,
        namesOf(SuggestionIntent.CHANGE_PROCESS).size());
  }

  @Test
  void asksTheModelForTheOperationWithoutItsType() {
    OutputShape.ObjectOf input = (OutputShape.ObjectOf) tool(
        "set_branch_comparison").definition().input();

    assertFalse(input.properties().containsKey("type"));
  }

  @Test
  void asksTheModelOnlyForTheFieldsTheOperationUses() {
    assertEquals(Set.of("nodeId", "port", "targetId", "source"),
        tool("connect").definition().input().properties().keySet());
    assertEquals(Set.of("id", "kind", "label", "source"),
        tool("add_step").definition().input().properties().keySet());
  }

  @Test
  void leavesBlankWhatTheOperationDoesNotUse() {
    ProposedOperation connected = tool("connect").partOf(Map.of("nodeId", "n1",
        "port", "out", "targetId", "n2", "source", "")).operation();

    assertEquals(OperationType.CONNECT, connected.type());
    assertEquals("n2", connected.targetId());
    assertEquals("", connected.label());
    assertFalse(connected.required());
    assertEquals(List.of(), connected.options());
  }

  @Test
  void turnsTheArgumentsOfAnOperationIntoItsPart() {
    ProposedOperation operation = Parts.branchComparison("b-1", "valor",
        "5000");

    SuggestionPart part = tool("set_branch_comparison")
        .partOf(argumentsOf(operation));

    assertEquals(PartKind.OPERATION, part.kind());
    assertEquals(operation, part.operation());
  }

  @Test
  void turnsTheUnderstandingIntoAPartWithItsExcerpt() {
    SuggestionPart part = tool("declare_understanding").partOf(Map
        .of("understanding", "Compra", "sourceExcerpt", "comprar"));

    assertEquals(PartKind.UNDERSTANDING, part.kind());
    assertEquals("Compra", part.understanding());
    assertEquals("comprar", part.sourceExcerpt());
  }

  @Test
  void turnsAQuestionIntoItsPart() {
    SuggestionPart part = tool("ask_question").partOf(Map.of("question",
        "Qual valor?", "options", List.of("1", "2"), "nodeId", "n1"));

    assertEquals(PartKind.QUESTION, part.kind());
    assertEquals(new OpenQuestion("Qual valor?", List.of("1", "2"), "n1"),
        part.question());
  }

  @Test
  void turnsAnExplanationIntoItsPart() {
    SuggestionPart expected = Parts.explanation("Porque sim");

    SuggestionPart part = tool("explain").partOf(explanationOf(expected));

    assertEquals(expected, part);
  }

  @Test
  void turnsARevisedOperationIntoARevisionOfThePartItNames() {
    ProposedOperation operation = Parts.branchComparison("b-1", "valor",
        "7000");
    Map<String, Object> arguments = new LinkedHashMap<>(argumentsOf(operation));
    arguments.put("type", "setBranchComparison");
    arguments.put("replaces", "3");
    arguments.put("reason", "dado errado");

    SuggestionPart part = tool("revise_operation").partOf(arguments);

    assertEquals(PartKind.REVISION, part.kind());
    assertEquals(3, part.replaces());
    assertEquals("dado errado", part.reason());
    assertEquals(operation, part.operation());
  }

  @Test
  void offersInTheRevisionOnlyTheOperationsOfTheIntent() {
    OutputShape.ObjectOf input = (OutputShape.ObjectOf) PartTool
        .offeredTo(SuggestionIntent.EDIT_FIELD).stream()
        .filter(offered -> offered.definition().name()
            .equals("revise_operation"))
        .findFirst().orElseThrow().definition().input();

    assertEquals(List.of("setFieldRule"),
        ((OutputShape.Choice) input.properties().get("type")).options());
  }

  @Test
  void revisesTheUnderstandingTheQuestionAndTheExplanation() {
    SuggestionPart understanding = tool("revise_understanding")
        .partOf(Map.of("understanding", "Compra maior", "sourceExcerpt", "",
            "replaces", "1", "reason", "faltou o valor"));
    SuggestionPart question = tool("revise_question").partOf(Map.of("question",
        "Qual valor?", "options", List.of(), "nodeId", "", "replaces", "2",
        "reason", "pergunta errada"));
    Map<String, Object> explained = new LinkedHashMap<>(
        explanationOf(Parts.explanation("Porque sim")));
    explained.put("replaces", "3");
    explained.put("reason", "referência errada");
    SuggestionPart explanation = tool("revise_explanation").partOf(explained);

    assertEquals("Compra maior", understanding.understanding());
    assertEquals(1, understanding.replaces());
    assertEquals("Qual valor?", question.question().question());
    assertEquals(2, question.replaces());
    assertEquals("Porque sim", explanation.explanation().text());
    assertEquals(PartKind.REVISION, explanation.kind());
  }

  @ParameterizedTest
  @CsvSource({"abc", "''", "2.5"})
  void pointsNoPartWhenTheNumberOfTheRevisionIsNotOne(String replaces) {
    SuggestionPart part = tool("revise_understanding")
        .partOf(Map.of("understanding", "Compra", "sourceExcerpt", "",
            "replaces", replaces, "reason", "troca"));

    assertEquals(0, part.replaces());
  }

  private static List<String> namesOf(SuggestionIntent intent) {
    return PartTool.offeredTo(intent).stream()
        .map(offered -> offered.definition().name()).toList();
  }

  private static PartTool tool(String name) {
    return PartTool.offeredTo(SuggestionIntent.DESCRIBE_PROCESS).stream()
        .filter(offered -> offered.definition().name().equals(name))
        .findFirst().orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> argumentsOf(ProposedOperation operation) {
    Map<String, Object> values = contentOf(List.of(operation), nothing());
    Map<String, Object> arguments = new LinkedHashMap<>(
        ((List<Map<String, Object>>) values.get("operations")).get(0));
    arguments.remove("type");
    return arguments;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> explanationOf(SuggestionPart part) {
    return (Map<String, Object>) contentOf(List.of(), part.explanation())
        .get("explanation");
  }

  private static Map<String, Object> contentOf(
      List<ProposedOperation> operations, Explanation explanation) {
    return new Proposal(operations, List.of(), List.of(), explanation)
        .toValues();
  }

  private static Explanation nothing() {
    return new Explanation("", List.of(), List.of(),
        new FieldSuggestion("", ""));
  }
}
