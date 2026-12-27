package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * As expressões da etapa que se repete: o que cada uma pode ler e o resultado
 * que não serve quando ela não lê dado nenhum.
 */
class RepetitionDataRulesTest {

  private static final String ITEMS = "etapas.pedido.itens";
  private static final String THREE = "3";

  private final Constants expressions = new Constants().returning(THREE, 3.0);
  private final DataRules rules = new DataRules(expressions);

  /** O falso da linguagem que calcula só as constantes combinadas. */
  private static final class Constants implements ExpressionEngine {

    private final ExpressionEngine writing = new FakeExpressions();
    private final Map<String, Object> results = new HashMap<>();

    Constants returning(String expression, Object value) {
      results.put(expression, value);
      return this;
    }

    @Override
    public Check check(String expression) {
      return writing.check(expression);
    }

    @Override
    public Evaluation evaluate(String expression, Scope scope) {
      Object value = results.get(expression);
      return value == null
          ? writing.evaluate(expression, scope)
          : new Evaluated(value);
    }
  }

  private static Node order() {
    return node("p", NodeKind.TASK).with(NodeField.KEY, "pedido")
        .with(NodeField.FIELDS, List.of(StepField
            .of("f", "Itens", StepField.LIST).withItemType("text")
            .withKey("itens")));
  }

  private static Node approval(Repetition repetition) {
    return repeated(node("a", NodeKind.APPROVAL)
        .with(NodeField.KEY, "aprovacao"), repetition);
  }

  private static Node after() {
    return node("t", NodeKind.TASK);
  }

  private List<ValidationIssue> issuesOf(Node step, Node next) {
    return rules.of(graph(
        List.of(node("s", NodeKind.START), order(), step, next, end("e")),
        List.of(link("s", "p"), link("p", "a"), link("a", "t"),
            link("t", "e"))),
        null);
  }

  private void assertProblem(String code, String message, Node step) {
    List<ValidationIssue> issues = issuesOf(step, after());

    assertEquals(List.of(code + ":a"), keys(issues));
    assertEquals("a: " + message, issues.get(0).message());
    assertEquals("repetition", issues.get(0).field());
  }

  @Test
  void theOriginReadsWhatTheStepReads() {
    assertEquals(List.of(),
        issuesOf(approval(perItem(PARALLEL, ITEMS)), after()));
    assertEquals(List.of(),
        issuesOf(approval(times(PARALLEL, THREE)), after()));
  }

  @Test
  void theOriginReadsNeitherTheRepetitionNorAStepThatDoesNotExist() {
    assertProblem("repetition-source-expression",
        "a origem da repetição: \"repeticao\" só existe dentro de um bloco que"
            + " repete.",
        approval(perItem(PARALLEL, "repeticao.item")));
    assertProblem("repetition-source-expression",
        "a origem da repetição: não existe bloco com a chave \"outro\".",
        approval(perItem(PARALLEL, "etapas.outro.itens")));
  }

  @Test
  void theConstantOriginNeedsAResultThatServes() {
    expressions.returning("2.5", 2.5);

    assertProblem("repetition-source-expression",
        "a origem da repetição: A expressão precisa resultar em um número"
            + " inteiro de 0 a 100.",
        approval(times(PARALLEL, "2.5")));
    assertProblem("repetition-source-expression",
        "a origem da repetição: A expressão precisa resultar em uma lista de"
            + " textos, de números ou de linhas de um grupo, sem posição"
            + " vazia.",
        approval(perItem(PARALLEL, THREE)));
    assertProblem("repetition-source-expression",
        "a origem da repetição: O falso não calcula.",
        approval(times(PARALLEL, "7")));
  }

  @Test
  void onlyTheCompletionConditionReadsTheAnswersOfTheStepItself() {
    String own = "etapas.aprovacao.saida";

    assertEquals(List.of(), issuesOf(
        approval(until(times(PARALLEL, THREE), own + " repeticao.terminadas")),
        after()));

    List<ValidationIssue> issues = issuesOf(
        approval(times(PARALLEL, THREE)).with(NodeField.SUBJECT, own),
        after());
    assertEquals(List.of("subject-expression:a"), keys(issues));
    assertEquals(Severity.WARNING, issues.get(0).severity());
  }

  @Test
  void theItemOnlyExistsWhenTheInstancesComeFromAList() {
    assertEquals(List.of(), issuesOf(
        approval(until(perItem(PARALLEL, ITEMS), "repeticao.item")),
        after()));
    assertProblem("repetition-condition-expression",
        "a condição de conclusão: a repetição não tem o dado \"item\"; use"
            + " numero, total, criadas, ativas, concluidas, terminadas.",
        approval(until(times(PARALLEL, THREE), "repeticao.item")));
  }

  @Test
  void theConstantConditionIsTrueOrFalse() {
    expressions.returning("true", true);

    assertEquals(List.of(), issuesOf(
        approval(until(times(PARALLEL, THREE), "true")), after()));
    assertProblem("repetition-condition-expression",
        "a condição de conclusão: precisa resultar em verdadeiro ou falso.",
        approval(until(times(PARALLEL, THREE), THREE)));
  }

  @Test
  void theUnknownOriginAndTheOnePerCandidateHaveNoExpressionToCheck() {
    assertEquals(List.of(),
        issuesOf(approval(perCandidate(PARALLEL)), after()));
    assertEquals(List.of(),
        issuesOf(approval(new Repetition(PARALLEL, null,
            new Repetition.Source("people", "etapas.outro.x"), null)),
            after()));
    assertEquals(List.of(),
        issuesOf(approval(perItem(PARALLEL, " ")), after()));
  }

  @Test
  void theTextsAndTheFieldsOfEachInstanceReadTheRepetition() {
    Node step = approval(perItem(PARALLEL, ITEMS))
        .with(NodeField.SUBJECT, "repeticao.item")
        .with(NodeField.FIELDS, List.of(StepField.of("c", "Item", "text")
            .withInitial("repeticao.terminadas")));

    assertEquals(List.of(), issuesOf(step, after()));
  }

  @Test
  void theForEachReadsTheVerdictsAsAList() {
    Node each = node("t", NodeKind.FOR_EACH).with(NodeField.SOURCE,
        "etapas.aprovacao.saida");

    assertEquals(List.of(),
        issuesOf(approval(times(PARALLEL, THREE)), each));
  }
}
