package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class PresentationRulesTest {

  private static final String TEXT = "\"Pedido\"";

  private final Constants expressions = new Constants();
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
    return node("p", NodeKind.TASK).with(NodeField.KEY, "pedido").with(
        NodeField.FIELDS,
        List.of(StepField.of("f", "Item", "text").withKey("item")));
  }

  private List<ValidationIssue> issuesOf(Node step) {
    return rules.of(graph(
        List.of(node("s", NodeKind.START), order(), step, end("e")),
        List.of(link("s", "p"), link("p", step.id()),
            link(step.id(), "e"))),
        null);
  }

  private static Node human(NodeField field, String expression) {
    return node("h", NodeKind.HUMAN_TASK).with(field, expression);
  }

  private String messageOf(NodeField field, String expression) {
    List<ValidationIssue> issues = issuesOf(human(field, expression));
    assertEquals(1, issues.size());
    assertEquals(field.jsonName(), issues.get(0).field());
    return issues.get(0).message();
  }

  @Test
  void acceptsTheConstantsAndWhatReadsAnEarlierStep() {
    expressions.returning(TEXT, "Pedido").returning("3", 3.0);
    Node approval = node("h", NodeKind.APPROVAL)
        .with(NodeField.SUBJECT, "  " + TEXT + " ")
        .with(NodeField.PRIORITY, "3");

    assertEquals(List.of(), issuesOf(approval));
    assertEquals(List.of(),
        issuesOf(human(NodeField.SUBJECT, "etapas.pedido.item")));
  }

  @Test
  void theBlankFieldsHaveNoProblem() {
    assertEquals(List.of(), issuesOf(human(NodeField.SUBJECT, " ")));
    assertEquals(List.of(),
        issuesOf(node("h", NodeKind.HUMAN_TASK)));
  }

  @Test
  void refusesAnExpressionBadlyWritten() {
    List<ValidationIssue> issues = issuesOf(
        human(NodeField.SUBJECT, "etapas.pedido.item +")
            .with(NodeField.PRIORITY, "1 >"));

    assertEquals(List.of("subject-expression:h", "priority-expression:h"),
        keys(issues));
    assertEquals("h: o assunto: A expressão tem um erro de escrita perto da "
        + "posição 20.", issues.get(0).message());
    assertTrue(issues.get(0).isError());
  }

  @Test
  void refusesTheDataThatDoesNotExist() {
    assertEquals("h: a prioridade: o bloco p não tem o dado \"valor\".",
        messageOf(NodeField.PRIORITY, "etapas.pedido.valor"));
  }

  @Test
  void refusesTheConstantOfAnotherTypeOrOutOfTheRange() {
    expressions.returning("1", 1.0).returning("11", 11.0)
        .returning(TEXT, "Pedido").returning("\"\"", "");

    String notASubject = "h: o assunto: o resultado precisa ser um texto "
        + "preenchido.";
    String notAPriority = "h: a prioridade: o resultado precisa ser um "
        + "número inteiro de 0 a 10.";
    assertEquals(notASubject, messageOf(NodeField.SUBJECT, "1"));
    assertEquals(notASubject, messageOf(NodeField.SUBJECT, "\"\""));
    assertEquals(notAPriority, messageOf(NodeField.PRIORITY, "11"));
    assertEquals(notAPriority, messageOf(NodeField.PRIORITY, TEXT));
  }

  @Test
  void refusesTheConstantThatIsNotComputed() {
    assertEquals("h: a prioridade: O falso não calcula.",
        messageOf(NodeField.PRIORITY, "1 / 0"));
  }

  @Test
  void warnsAboutTheStepThatMayNotHaveRun() {
    Node later = node("x", NodeKind.TASK).with(NodeField.KEY, "depois").with(
        NodeField.FIELDS,
        List.of(StepField.of("f", "Item", "text").withKey("item")));
    Node step = human(NodeField.SUBJECT, "etapas.depois.item");

    List<ValidationIssue> issues = rules.of(graph(
        List.of(node("s", NodeKind.START), step, later, end("e")),
        List.of(link("s", "h"), link("h", "x"), link("x", "e"))), null);

    assertEquals(List.of("subject-expression:h"), keys(issues));
    assertFalse(issues.get(0).isError());
  }

  @Test
  void refusesTheInstructionsAndTheExpectedResultBeyondTheLimit() {
    assertEquals("h: as instruções passam de 5000 caracteres.",
        messageOf(NodeField.INSTRUCTIONS, "a".repeat(5001)));
    assertEquals("h: o resultado esperado passa de 1000 caracteres.",
        messageOf(NodeField.EXPECTED_RESULT, "a".repeat(1001)));
  }

  @Test
  void acceptsTheTextsUpToTheLimitWithoutTheSpacesAround() {
    Node step = human(NodeField.INSTRUCTIONS, " " + "a".repeat(5000) + " ")
        .with(NodeField.EXPECTED_RESULT, "a".repeat(1000));

    assertEquals(List.of(), issuesOf(step));
  }

  @Test
  void theOtherKindsDoNotUseTheFields() {
    assertEquals(List.of(), issuesOf(node("t", NodeKind.TASK)
        .with(NodeField.SUBJECT, "etapas +")));
  }
}
