package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.atMost;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepField;

class RepetitionRulesTest {

  private static final String THREE = "3";

  private static Node human(Repetition repetition) {
    return repeated(node("h", NodeKind.HUMAN_TASK), repetition);
  }

  private static void assertProblem(String code, String text, Node step) {
    List<ValidationIssue> issues = FieldRules.formatIssues(step);

    assertEquals(List.of(code + ":h"), keys(issues));
    ValidationIssue problem = issue(issues, code + ":h");
    assertEquals("h: " + text, problem.message());
    assertEquals("repetition", problem.field());
    assertEquals(Severity.ERROR, problem.severity());
  }

  private static List<ValidationIssue> issuesWith(Node step, Edge... leaving) {
    List<Edge> edges = new ArrayList<>(List.of(leaving));
    edges.add(link("s", "h"));
    return NodeRules.of(
        graph(List.of(node("s", NodeKind.START), step, end("e"), end("f")),
            edges),
        step);
  }

  @ParameterizedTest
  @EnumSource(value = NodeKind.class, names = {"HUMAN_TASK", "APPROVAL"})
  void acceptsEveryOriginInBothModes(NodeKind kind) {
    Node step = node("h", kind);

    assertEquals(List.of(), FieldRules
        .formatIssues(repeated(step, perItem(PARALLEL, "lista"))));
    assertEquals(List.of(), FieldRules
        .formatIssues(repeated(step, times(SEQUENTIAL, THREE))));
    assertEquals(List.of(), FieldRules.formatIssues(repeated(
        step.with(NodeField.CANDIDATES,
            List.of(new Candidate("person", "p-1"),
                new Candidate("card-assignee", null))),
        perCandidate(PARALLEL))));
    assertEquals(List.of(), FieldRules
        .formatIssues(repeated(step, atMost(times(PARALLEL, THREE), 100))));
  }

  @Test
  void flagsAModeOrAnOriginThatDoesNotExist() {
    String text = "o modo ou a origem da repetição é desconhecido.";

    assertProblem("invalid-repetition", text, human(times("random", THREE)));
    assertProblem("invalid-repetition", text, human(new Repetition(PARALLEL,
        null, new Repetition.Source("people", THREE), null)));
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 101, 2.5})
  void flagsTheLimitThatIsNotAWholeNumberUpToAHundred(double limit) {
    assertProblem("invalid-repetition-concurrency",
        "o número de instâncias ao mesmo tempo precisa ser um número inteiro"
            + " de 1 a 100.",
        human(atMost(times(PARALLEL, THREE), limit)));
  }

  @Test
  void asksForTheExpressionTheOriginNeeds() {
    assertProblem("empty-repetition-source",
        "indique o número de instâncias da repetição.",
        human(times(PARALLEL, null)));
    assertProblem("empty-repetition-source",
        "indique a lista dos itens da repetição.",
        human(perItem(PARALLEL, " ")));
  }

  @Test
  void theRepetitionPerCandidateNeedsTheCandidates() {
    assertProblem("repetition-without-candidates",
        "a repetição por candidato precisa dos candidatos da tarefa.",
        human(perCandidate(PARALLEL)));
    assertProblem("empty-candidates", "indique ao menos um candidato.",
        "candidates", human(perCandidate(PARALLEL))
            .with(NodeField.CANDIDATES, List.of()));
  }

  @ParameterizedTest
  @MethodSource
  void theRepetitionPerCandidateRefusesWhoIsOnlyKnownWhenItRuns(
      Candidate computed) {
    assertProblem("repetition-with-computed-candidates",
        "a repetição por candidato só aceita candidato escolhido no desenho;"
            + " para um candidato calculado, repita por uma lista.",
        human(perCandidate(PARALLEL)).with(NodeField.CANDIDATES,
            List.of(new Candidate("person", "p-1"), computed)));
  }

  static List<Candidate> theRepetitionPerCandidateRefusesWhoIsOnlyKnownWhenItRuns() {
    return List.of(
        new Candidate("person", null, "etapas.pedido.comprador", null),
        new Candidate("position", "c-1", null, "execucao.iniciadaPor"));
  }

  private static void assertProblem(String code, String text, String field,
      Node step) {
    List<ValidationIssue> issues = FieldRules.formatIssues(step);

    assertEquals(List.of(code + ":h"), keys(issues));
    assertEquals("h: " + text, issues.get(0).message());
    assertEquals(field, issues.get(0).field());
  }

  @Test
  void theOtherStepsHaveNoRepetitionToCheck() {
    Node timer = node("h", NodeKind.TIMER).with(NodeField.REPETITION,
        times("random", null));

    assertEquals(List.of(), RepetitionRules.issues(timer));
    assertEquals(List.of(),
        RepetitionRules.issues(node("h", NodeKind.HUMAN_TASK)));
  }

  @Test
  void refusesTheVerdictExitsOfTheApprovalThatRepeats() {
    Node approval = repeated(node("h", NodeKind.APPROVAL),
        times(PARALLEL, THREE));

    List<ValidationIssue> issues = issuesWith(approval,
        link("h", "approved", "e"), link("h", "rejected", "f"));

    ValidationIssue problem = issue(issues, "repetition-exits-connected:h");
    assertEquals("h: a aprovação que se repete tem uma saída só; desligue as"
        + " saídas Aprovado e Rejeitado e decida depois dela, numa Decisão"
        + " exclusiva que lê a lista dos pareceres em etapas.<bloco>.saida.",
        problem.message());
    assertEquals("repetition", problem.field());
  }

  @Test
  void refusesTheOverdueExitOfTheTaskThatRepeats() {
    List<ValidationIssue> issues = issuesWith(human(times(PARALLEL, THREE)),
        link("h", "e"), link("h", "expired", "f"));

    assertTrue(issue(issues, "repetition-exits-connected:h").message()
        .contains("desligue a saída do prazo"));
  }

  @Test
  void theSingleExitServesTheStepThatRepeats() {
    List<String> found = keys(
        issuesWith(human(times(PARALLEL, THREE)), link("h", "e")));

    assertFalse(found.contains("repetition-exits-connected:h"));
    assertFalse(found.contains("no-output:h"));
  }

  @Test
  void theApprovalThatHappensOnceKeepsTheVerdictExits() {
    List<String> found = keys(issuesWith(node("h", NodeKind.APPROVAL),
        link("h", "approved", "e"), link("h", "rejected", "f")));

    assertFalse(found.contains("repetition-exits-connected:h"));
  }

  @Test
  void theFieldOfTheStepThatRepeatsIsNeitherAListNorAGroup() {
    Node step = human(times(PARALLEL, THREE)).with(NodeField.FIELDS,
        List.of(StepField.of("f", "Itens", StepField.LIST)
            .withItemType("text")));

    assertEquals(List.of("for-each-list-field:f:h"),
        keys(StepFieldRules.of(step)));
  }
}
