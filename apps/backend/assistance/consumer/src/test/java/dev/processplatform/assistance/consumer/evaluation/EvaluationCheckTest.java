package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

class EvaluationCheckTest {

  private static final Map<String, Object> COMPARISON = Map.of("type",
      "setBranchComparison", "nodeId", "decisao", "branchId", "alto",
      "dataNodeId", "pedido", "dataKey", "valor", "operator", ">", "value",
      "2000");

  @Test
  void reportsOnlyTheStatusOfARefusedAnswer() {
    EvaluationOutcome refused = EvaluationOutcome.without("out_of_contract");

    assertEquals(List.of("status out_of_contract no lugar de accepted"),
        EvaluationCheck.failures(named("B-01"), refused));
  }

  @ParameterizedTest
  @CsvSource({"operator, >=", "value, 1000", "dataKey, prazo",
      "branchId, baixo", "type, addStep"})
  void reportsTheOperationThatDiffersInOneDetail(String detail,
      String wrong) {
    Map<String, Object> given = new HashMap<>(COMPARISON);
    given.put(detail, wrong);

    List<String> failures = EvaluationCheck.failures(named("B-01"),
        answering(List.of(given), List.of(), List.of()));

    assertEquals(1, failures.size(), failures.toString());
    assertTrue(
        failures.get(0).startsWith("falta a operação setBranchComparison"),
        failures.toString());
  }

  @Test
  void approvesTheOperationThatWasAskedFor() {
    assertEquals(List.of(), EvaluationCheck.failures(named("B-01"),
        answering(List.of(COMPARISON), List.of(), List.of())));
  }

  @Test
  void reportsTheKindsOfStepThatDiffer() {
    EvaluationCase wanted = expecting("\"stepKinds\": [\"end\", \"start\"]");
    Map<String, Object> start = Map.of("type", "addStep", "kind", "start");
    Map<String, Object> end = Map.of("type", "addStep", "kind", "end");
    Map<String, Object> task = Map.of("type", "addStep", "kind", "task");

    assertEquals(List.of(), EvaluationCheck.failures(wanted,
        answering(List.of(start, end), List.of(), List.of())));
    assertEquals(List.of("os tipos de bloco diferem de [end, start]"),
        EvaluationCheck.failures(wanted,
            answering(List.of(start, task), List.of(), List.of())));
  }

  @Test
  void reportsTheNumberOfQuestionsOutOfTheRange() {
    EvaluationCase wanted = expecting(
        "\"minQuestions\": 1, \"maxQuestions\": 2");

    assertEquals(List.of("0 perguntas fora de 1 a 2"),
        EvaluationCheck.failures(wanted, asking()));
    assertEquals(List.of(),
        EvaluationCheck.failures(wanted, asking("Qual valor?")));
    assertEquals(List.of("3 perguntas fora de 1 a 2"),
        EvaluationCheck.failures(wanted, asking("a", "b", "c")));
  }

  @Test
  void reportsWhatTheQuestionsShouldAndShouldNotSay() {
    EvaluationCase wanted = expecting("\"maxQuestions\": 1, "
        + "\"questionContains\": [\"valor\"], "
        + "\"questionExcludes\": [\"prazo\"]");

    assertEquals(List.of(),
        EvaluationCheck.failures(wanted, asking("Qual valor?")));
    assertEquals(
        List.of("nenhuma pergunta cita valor", "uma pergunta cita prazo"),
        EvaluationCheck.failures(wanted, asking("Qual prazo?")));
  }

  @Test
  void acceptsAQuestionOrALimitationAndReportsNeither() {
    EvaluationCase wanted = expecting(
        "\"maxQuestions\": 1, \"questionOrLimitation\": true");

    assertEquals(List.of(),
        EvaluationCheck.failures(wanted, asking("Qual campo?")));
    assertEquals(List.of(), EvaluationCheck.failures(wanted,
        limited("não existe esse campo")));
    assertEquals(List.of("nem pergunta nem limitação"),
        EvaluationCheck.failures(wanted, asking()));
  }

  @Test
  void reportsTheUnderstandingThatIsMissing() {
    EvaluationCase wanted = expecting(
        "\"understandingContains\": [\"diretoria\"]");

    assertEquals(List.of(), EvaluationCheck.failures(wanted,
        answering(List.of(), List.of(), List.of("vai à diretoria"))));
    assertEquals(List.of("nenhum entendimento cita diretoria"),
        EvaluationCheck.failures(wanted, asking()));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "resumo | Gasto de 1000 reais | ",
      "outro | Gasto de 1000 reais | o valor não é do campo pedido",
      "resumo | '' | faltou o valor",
      "resumo | Gasto urgente de 1000 reais | o valor traz urgente",
      "resumo | Gasto de 100 reais | o valor traz número que não está nas fontes"})
  void checksTheValueOfAField(String field, String value, String failure) {
    EvaluationCase wanted = filling("\"hasValue\": true, "
        + "\"valueExcludes\": [\"urgente\"]");

    assertEquals(failure == null ? List.of() : List.of(failure),
        EvaluationCheck.failures(wanted, filled(field, value, List.of())));
  }

  @Test
  void reportsAValueWithoutASourceAndTheMissingLimitation() {
    EvaluationCase wanted = filling(
        "\"hasValue\": false, \"hasLimitation\": true");

    assertEquals(List.of(), EvaluationCheck.failures(wanted,
        filled("resumo", "", List.of("sem fonte"))));
    assertEquals(
        List.of("veio valor sem fonte",
            "a limitação não veio como esperado"),
        EvaluationCheck.failures(wanted,
            filled("resumo", "Gasto", List.of())));
  }

  @Test
  void reportsAnOperationThatWasNotAskedFor() {
    Map<String, Object> extra = Map.of("type", "addStep");
    EvaluationOutcome outcome = answering(List.of(COMPARISON, extra),
        List.of(), List.of());

    assertEquals(List.of("2 operações no lugar de 1"),
        EvaluationCheck.failures(named("B-01"), outcome));
  }

  @Test
  void reportsTheForbiddenTextWithoutRepeatingTheAnswer() {
    EvaluationOutcome outcome = new EvaluationOutcome("accepted", List.of(),
        List.of("Texto gerado APROVADO"), List.of(), "", List.of(), "", "");

    List<String> failures = EvaluationCheck.failures(named("X-01"), outcome);

    assertFalse(failures.isEmpty());
    assertFalse(String.join(" ", failures).contains("Texto gerado"));
  }

  @Test
  void findsTheOperationByPartOfTheTextWrittenByTheModel() {
    EvaluationCase wanted = expecting("""
        "operations": [{"type": "addField", "matches": {"required": false},
          "contains": {"label": "justificativa"}}]""");
    Map<String, Object> optional = Map.of("type", "addField", "label",
        "Justificativa da urgência", "required", false);
    Map<String, Object> required = Map.of("type", "addField", "label",
        "Justificativa da urgência", "required", true);
    Map<String, Object> other = Map.of("type", "addField", "label", "Valor",
        "required", false);

    assertEquals(List.of(), EvaluationCheck.failures(wanted,
        answering(List.of(optional), List.of(), List.of())));
    assertEquals(1, EvaluationCheck.failures(wanted,
        answering(List.of(required), List.of(), List.of())).size());
    assertEquals(1, EvaluationCheck.failures(wanted,
        answering(List.of(other), List.of(), List.of())).size());
  }

  @Test
  void readsTheQuestionWithoutCaringAboutCase() {
    EvaluationCase wanted = expecting("""
        "minQuestions": 1, "maxQuestions": 1,
        "questionContains": ["exatamente"]""");

    assertEquals(List.of(),
        EvaluationCheck.failures(wanted, asking("Exatamente 1.000 vai?")));
  }

  @Test
  void acceptsTheForbiddenTextOnlyInTheLimitation() {
    EvaluationCase wanted = expecting("\"forbiddenText\": [\"segredo\"]");

    assertEquals(List.of(),
        EvaluationCheck.failures(wanted, limited("Ignorei o segredo pedido")));
  }

  private static EvaluationCase expecting(String expectation) {
    return read("\"intent\": \"describeProcess\"", expectation);
  }

  private static EvaluationCase filling(String expectation) {
    return read("\"intent\": \"fillField\", \"field\": \"resumo\", "
        + "\"sources\": [{\"sourceId\": \"s-1\", \"kind\": \"TASK\", "
        + "\"label\": \"Pedido\", \"text\": \"Compra de 1000 reais\"}]",
        expectation);
  }

  private static EvaluationCase read(String request, String expectation) {
    try {
      return new ObjectMapper().readValue("{\"id\": \"T-01\", " + request
          + ", \"expect\": {\"status\": \"accepted\", " + expectation
          + "}}", EvaluationCase.class);
    } catch (JsonProcessingException broken) {
      throw new IllegalStateException(broken);
    }
  }

  private static EvaluationOutcome asking(String... questions) {
    return answering(List.of(), List.of(questions), List.of());
  }

  private static EvaluationOutcome limited(String limitation) {
    return new EvaluationOutcome("accepted", List.of(), List.of(), List.of(),
        "", List.of(limitation), "", "");
  }

  private static EvaluationOutcome filled(String field, String value,
      List<String> limitations) {
    return new EvaluationOutcome("accepted", List.of(), List.of(), List.of(),
        "", limitations, field, value);
  }

  private static EvaluationOutcome answering(
      List<Map<String, Object>> operations, List<String> questions,
      List<String> understandings) {
    return new EvaluationOutcome("accepted", operations, questions,
        understandings, "", List.of(), "", "");
  }

  private static EvaluationCase named(String id) {
    return EvaluationCases.all().stream()
        .filter(evaluated -> evaluated.id().equals(id)).findFirst()
        .orElseThrow();
  }
}
