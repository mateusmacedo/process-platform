package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class CandidateRulesTest {

  private static final Candidate BUYERS = new Candidate("role", "r-1");
  private static final Candidate CARD = new Candidate("card-assignee", null);

  private static Node human(List<Candidate> candidates) {
    return node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        candidates);
  }

  private static List<Candidate> groups(int count) {
    List<Candidate> groups = new ArrayList<>();
    for (int index = 0; index < count; index++) {
      groups.add(new Candidate("group", "g-" + index));
    }
    return groups;
  }

  private static void assertProblem(String code, String text, Node step) {
    List<ValidationIssue> issues = FieldRules.formatIssues(step);

    assertEquals(List.of(code + ":h"), keys(issues));
    ValidationIssue problem = issue(issues, code + ":h");
    assertEquals("h: " + text, problem.message());
    assertEquals("candidates", problem.field());
    assertEquals(Severity.ERROR, problem.severity());
  }

  @ParameterizedTest
  @EnumSource(value = NodeKind.class, names = {"HUMAN_TASK", "APPROVAL"})
  void acceptsCandidatesOfAnyKindUpToTheLimit(NodeKind kind) {
    Node several = node("h", kind).with(NodeField.CANDIDATES,
        List.of(BUYERS, new Candidate("person", "p-1"),
            new Candidate("group", "g-1"), new Candidate("position", "c-1"),
            new Candidate("unit", "u-1"), CARD));

    assertEquals(List.of(), FieldRules.formatIssues(several));
    assertEquals(List.of(), FieldRules
        .formatIssues(several.with(NodeField.CANDIDATES, groups(20))));
  }

  @Test
  void asksForAtLeastOneCandidate() {
    assertProblem("empty-candidates", "indique ao menos um candidato.",
        human(List.of()));
  }

  @Test
  void flagsOnceTheCandidatesOutOfTheKnownShapes() {
    assertProblem("invalid-candidates", "há um candidato inválido.",
        human(List.of(BUYERS, new Candidate("team", "t-1"),
            new Candidate("group", " "))));
  }

  @Test
  void flagsTheRepeatedCandidateEvenWithSpacesAround() {
    assertProblem("duplicate-candidates", "há um candidato repetido.",
        human(List.of(BUYERS, CARD, new Candidate("role", " r-1 "))));
  }

  @Test
  void theSameIdInAnotherKindIsNotARepetition() {
    assertEquals(List.of(), FieldRules.formatIssues(
        human(List.of(BUYERS, new Candidate("person", "r-1")))));
  }

  @Test
  void flagsMoreCandidatesThanATaskTakes() {
    assertProblem("too-many-candidates",
        "a tarefa aceita até 20 candidatos.", human(groups(21)));
  }

  @Test
  void refusesTheCandidatesAndTheAssigneeOnTheSameStep() {
    assertProblem("candidates-with-assignee",
        "use os candidatos ou o responsável, e não os dois.",
        human(List.of(BUYERS)).with(NodeField.ASSIGNEE,
            new Assignee("role", "r-1")));
  }

  @Test
  void ignoresTheCandidatesOfAStepThatDoesNotTakeThem() {
    Node plain = node("h", NodeKind.TASK).with(NodeField.CANDIDATES,
        List.of(new Candidate("team", "t-1")));

    assertEquals(List.of(), FieldRules.formatIssues(plain));
    assertEquals(List.of(),
        FieldRules.formatIssues(node("h", NodeKind.HUMAN_TASK)));
  }
}
