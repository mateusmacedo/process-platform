package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Parte do desenho do roteiro de cada caso, que está certo, e muda um detalhe:
 * o que continua a fazer o mesmo passa, e o que faz outra coisa reprova.
 */
class EvaluationCheckPathsTest {

  private static final String COMPARISON = "setBranchComparison";

  @ParameterizedTest
  @CsvSource({"D-02, operator, <=, b2", "D-03, operator, <, b2",
      "D-08, operator, <=, b2", "D-14, value, false, b2"})
  void acceptsTheOppositeConditionWithTheOtherBranchAsDefault(String id,
      String detail, String opposite, String branch) {
    List<Map<String, Object>> design = changed(designOf(id), COMPARISON,
        comparison -> with(with(comparison, detail, opposite), "branchId",
            branch));
    design = changed(design, "setDefaultBranch",
        chosen -> with(chosen, "branchId", "b1"));

    assertEquals(List.of(), failuresOf(id, design));
  }

  @ParameterizedTest
  @CsvSource({"D-02, operator, >=", "D-02, operator, <=", "D-02, value, 999",
      "D-03, operator, >", "D-08, operator, >=", "D-14, value, false",
      "D-02, dataKey, outro", "D-02, dataNodeId, n1"})
  void refusesTheConditionThatSendsAValueToTheWrongPlace(String id,
      String detail, String wrong) {
    assertRefused(id, changed(designOf(id), COMPARISON,
        comparison -> with(comparison, detail, wrong)));
  }

  @Test
  void acceptsTheLastCategoryAsAConditionAndAnotherAsDefault() {
    List<Map<String, Object>> design = changed(designOf("D-05"), COMPARISON,
        comparison -> "b2".equals(comparison.get("branchId"))
            ? with(with(comparison, "branchId", "b3"), "value", "Outros")
            : comparison);

    assertEquals(List.of(),
        failuresOf("D-05", changed(design, "setDefaultBranch",
            chosen -> with(chosen, "branchId", "b2"))));
  }

  @Test
  void refusesTheDesignWithABranchLess() {
    List<Map<String, Object>> design = designOf("D-05").stream()
        .filter(operation -> !operation.containsValue("b2")).toList();

    assertEquals(List.of("com Software, a etapa 2 não cita Sistemas"),
        failuresOf("D-05", design));
  }

  @ParameterizedTest
  @CsvSource({"n4", "n5", "n6"})
  void refusesTheRejectionThatDoesNotGoBackToTheAuthor(String target) {
    assertRefused("D-06", changed(designOf("D-06"), "connect",
        link -> "rejected".equals(link.get("port"))
            ? with(link, "targetId", target)
            : link));
  }

  @Test
  void acceptsACorrectionStepApartFromTheFirstOne() {
    List<Map<String, Object>> design = new ArrayList<>(
        changed(designOf("D-06"), "connect",
            link -> "rejected".equals(link.get("port"))
                ? with(link, "targetId", "n9")
                : link));
    design.add(Map.of("type", "addStep", "id", "n9", "kind", "human-task",
        "label", "Corrigir"));
    design.add(Map.of("type", "connect", "nodeId", "n9", "port", "out",
        "targetId", "n4"));

    assertEquals(List.of(), failuresOf("D-06", design));
  }

  @Test
  void refusesTheGroupsInTheWrongSteps() {
    List<Map<String, Object>> design = changed(designOf("D-09"),
        "setAssignee",
        chosen -> with(chosen, "assignee",
            "Jurídico".equals(chosen.get("assignee"))
                ? "Financeiro"
                : "Jurídico"));

    assertEquals(
        List.of("sem dado, a etapa 1 não é de Jurídico",
            "sem dado, a etapa 2 não é de Financeiro"),
        failuresOf("D-09", design));
  }

  @Test
  void refusesTheDeadlinesInTheWrongSteps() {
    assertRefused("D-10", changed(designOf("D-10"), "setDeadline",
        deadline -> with(deadline, "value",
            "3 days".equals(deadline.get("value")) ? "6 hours" : "3 days")));
  }

  @ParameterizedTest
  @CsvSource({"3 days, 72 hours", "6 hours, 360 minutes"})
  void acceptsTheSameDeadlineInAnotherUnit(String written, String same) {
    assertEquals(List.of(),
        failuresOf("D-10", changed(designOf("D-10"), "setDeadline",
            deadline -> written.equals(deadline.get("value"))
                ? with(deadline, "value", same)
                : deadline)));
  }

  @ParameterizedTest
  @CsvSource({"D-02, n7, 2 weeks", "D-10, n2, 1 days", "D-11, n3, 9 hours"})
  void refusesTheDeadlineThatNobodyAskedFor(String id, String nodeId,
      String invented) {
    List<Map<String, Object>> design = new ArrayList<>(designOf(id));
    design.add(Map.of("type", "setDeadline", "nodeId", nodeId, "value",
        invented));

    assertRefused(id, design);
  }

  @Test
  void refusesTheDesignThatNeverReachesTheEnd() {
    List<Map<String, Object>> design = designOf("D-11").stream()
        .filter(operation -> !"n5".equals(operation.get("targetId")))
        .toList();

    assertEquals(List.of("sem dado, o caminho não chega ao fim"),
        failuresOf("D-11", design));
  }

  private static void assertRefused(String id,
      List<Map<String, Object>> design) {
    assertEquals(List.of(), failuresOf(id, designOf(id)));
    assertFalse(failuresOf(id, design).isEmpty(), id);
  }

  private static List<String> failuresOf(String id,
      List<Map<String, Object>> design) {
    return EvaluationCheck.failures(named(id), new EvaluationOutcome(
        "accepted", design, List.of(), List.of(), "", List.of(), "", ""));
  }

  private static List<Map<String, Object>> designOf(String id) {
    return EvaluationCasesTest.scriptedAnswer(named(id)).outcome()
        .operations();
  }

  private static EvaluationCase named(String id) {
    return EvaluationCases.all().stream()
        .filter(evaluated -> evaluated.id().equals(id)).findFirst()
        .orElseThrow();
  }

  private static List<Map<String, Object>> changed(
      List<Map<String, Object>> design, String type,
      UnaryOperator<Map<String, Object>> change) {
    return design.stream().map(operation -> type.equals(operation.get("type"))
        ? change.apply(operation)
        : operation).toList();
  }

  private static Map<String, Object> with(Map<String, Object> operation,
      String detail, String value) {
    Map<String, Object> changed = new HashMap<>(operation);
    changed.put(detail, value);
    return changed;
  }
}
