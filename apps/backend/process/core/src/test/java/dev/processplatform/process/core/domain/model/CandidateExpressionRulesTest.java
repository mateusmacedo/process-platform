package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StepField;

/** As expressões que dizem quem recebe a tarefa. */
class CandidateExpressionRulesTest {

  private static final String STARTER = "execucao.iniciadaPor";
  private static final String BUYER = "etapas.pedido.comprador";

  private final DataRules rules = new DataRules(new FakeExpressions());

  private static Node order() {
    return node("p", NodeKind.TASK).with(NodeField.KEY, "pedido").with(
        NodeField.FIELDS, List.of(
            StepField.of("f", "Comprador", "text").withKey("comprador")));
  }

  private static List<ValidationIssue> issuesOf(DataRules rules, Node step) {
    return rules.of(graph(
        List.of(node("s", NodeKind.START), order(), step, end("e")),
        List.of(link("s", "p"), link("p", step.id()),
            link(step.id(), "e"))),
        null);
  }

  private static Node step(NodeKind kind, Candidate... candidates) {
    return node("h", kind).with(NodeField.CANDIDATES, List.of(candidates));
  }

  @ParameterizedTest
  @EnumSource(value = NodeKind.class, names = {"HUMAN_TASK", "APPROVAL"})
  void acceptsWhatReadsAnEarlierStepAndWhoStartedTheRun(NodeKind kind) {
    Node step = step(kind, new Candidate("person", null, BUYER, null),
        new Candidate("position", "c-1", null, STARTER),
        new Candidate("group", "g-1"));

    assertEquals(List.of(), issuesOf(rules, step));
  }

  @Test
  void readsTheRepetitionOnlyInTheStepThatRepeats() {
    Node quote = step(NodeKind.HUMAN_TASK,
        new Candidate("person", null, "repeticao.item", null));

    assertEquals(List.of(),
        issuesOf(rules, repeated(quote, perItem(PARALLEL, BUYER))));
    assertEquals(List.of("candidate-expression:h:1"),
        keys(issuesOf(rules, quote)));
    assertEquals(List.of("candidate-expression:h:1"),
        keys(issuesOf(rules, repeated(quote, times(PARALLEL, BUYER)))));
  }

  @Test
  void saysWhichCandidateHasTheProblem() {
    List<ValidationIssue> issues = issuesOf(rules,
        step(NodeKind.HUMAN_TASK, new Candidate("group", "g-1"),
            new Candidate("person", null, "etapas.pedido.valor",
                "execucao.cartao")));

    assertEquals(List.of("candidate-expression:h:2", "candidate-unit:h:2"),
        keys(issues));
    assertEquals("h: a expressão do 2º candidato: o bloco p não tem o dado"
        + " \"valor\".", issues.get(0).message());
    assertEquals("h: a pessoa da unidade do 2º candidato: a execução não tem"
        + " o dado \"cartao\"; use iniciadaPor.", issues.get(1).message());
    assertEquals("candidates", issues.get(0).field());
  }

  @Test
  void leavesTheCandidateOutOfTheShapeToTheOtherRule() {
    assertEquals(List.of(), issuesOf(rules, step(NodeKind.HUMAN_TASK,
        new Candidate("group", "g-1", "etapas.nada.valor", null))));
  }

  @Test
  void theConstantThatDoesNotSayWhoIsRefused() {
    DataRules constants = new DataRules(new ScriptedExpressions()
        .returning("12", 12.0).returning("[\"Ana\"]", List.of("Ana")));

    List<ValidationIssue> issues = issuesOf(constants,
        step(NodeKind.HUMAN_TASK, new Candidate("person", null, "12", null),
            new Candidate("group", null, "[\"Ana\"]", "[\"Ana\"]")));

    assertEquals(List.of(
        "h: a expressão do 1º candidato: o resultado precisa ser um texto"
            + " preenchido ou uma lista de textos preenchidos.",
        "h: a pessoa da unidade do 2º candidato: o resultado precisa ser o"
            + " id ou o e-mail de uma pessoa."),
        issues.stream().map(ValidationIssue::message).toList());
  }

  @Test
  void onlyTheCandidateReadsTheExecution() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.SUBJECT,
        STARTER);

    assertEquals("h: o assunto: \"execucao\" só existe na escolha de quem"
        + " recebe a tarefa.", issuesOf(rules, human).get(0).message());
  }

  @Test
  void refusesTheExecutionAlone() {
    List<ValidationIssue> issues = issuesOf(rules, step(NodeKind.HUMAN_TASK,
        new Candidate("person", null, "execucao", null)));

    assertEquals("h: a expressão do 1º candidato: leia um dado da execução"
        + " como execucao.<dado>.", issues.get(0).message());
  }
}
