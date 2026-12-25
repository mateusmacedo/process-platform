package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

/** O caminho da borda que não interrompe e o do fluxo da atividade. */
class BoundaryPathRuleTest {

  private static final Node REMINDER = nonInterrupting(
      after("b", "t", "PT1H"));

  /** O fluxo "t", "depois" e "e", o caminho da borda e as conexões dele. */
  private static Graph level(Node boundary, Edge... edges) {
    List<Edge> flow = List.of(link("s", "t"), link("t", "depois"),
        link("depois", "e"));
    return graph(
        List.of(node("s", NodeKind.START), task("t"), boundary,
            task("lembrar"), task("depois"), end("e"), end("proprio")),
        Stream.concat(flow.stream(), Stream.of(edges)).toList());
  }

  private static List<ValidationIssue> of(Node boundary, Edge... edges) {
    return BoundaryPathRule.of(level(boundary, edges), boundary);
  }

  @Test
  void warnsWhenThePathReturnsToTheMainFlow() {
    List<ValidationIssue> issues = of(REMINDER, link("b", "lembrar"),
        link("lembrar", "depois"));

    assertEquals(List.of("boundary-path-rejoins:b"), keys(issues));
    ValidationIssue rejoins = issues.get(0);
    assertEquals(Severity.WARNING, rejoins.severity());
    assertEquals("interrupting", rejoins.field());
    assertEquals("b: o caminho deste evento volta ao fluxo principal em "
        + "\"depois\" sem interromper a atividade, e o que vem depois pode "
        + "executar mais de uma vez; termine o caminho num Fim próprio.",
        rejoins.message());
  }

  @Test
  void warnsWhenThePathReturnsToTheActivityOrToItsEnd() {
    assertEquals(List.of("boundary-path-rejoins:b"),
        keys(of(REMINDER, link("b", "t"))));
    assertEquals(List.of("boundary-path-rejoins:b"),
        keys(of(REMINDER, link("b", "e"))));
  }

  static Stream<Graph> pathsOfTheirOwn() {
    Node interrupting = after("b", "t", "PT1H");
    return Stream.of(
        level(REMINDER, link("b", "lembrar"), link("lembrar", "proprio")),
        level(REMINDER),
        level(interrupting, link("b", "depois")),
        level(REMINDER.attachedTo(null), link("b", "depois")),
        level(REMINDER.attachedTo("ghost"), link("b", "depois")));
  }

  @ParameterizedTest
  @MethodSource("pathsOfTheirOwn")
  void acceptsAPathOfItsOwnAndOneThatInterrupts(Graph level) {
    assertEquals(List.of(),
        BoundaryPathRule.of(level, level.node("b").orElseThrow()));
  }

  @Test
  void thePathsOfTwoBoundariesMayMeetOutsideTheMainFlow() {
    Node other = nonInterrupting(after("c", "t", "PT2H"));
    Graph base = level(REMINDER, link("b", "lembrar"), link("c", "lembrar"),
        link("lembrar", "proprio"));
    Graph both = graph(
        Stream.concat(base.nodes().stream(), Stream.of(other)).toList(),
        base.edges());

    assertEquals(List.of(), BoundaryPathRule.of(both, REMINDER));
    assertEquals(List.of(), BoundaryPathRule.of(both, other));
  }

  @Test
  void thePathOfAnInterruptingBoundaryIsPartOfTheMainFlow() {
    Node closing = after("c", "t", "PT2H");
    Graph base = level(REMINDER, link("b", "lembrar"), link("c", "lembrar"),
        link("lembrar", "proprio"));
    Graph both = graph(
        Stream.concat(base.nodes().stream(), Stream.of(closing)).toList(),
        base.edges());

    assertEquals(List.of("boundary-path-rejoins:b"),
        keys(BoundaryPathRule.of(both, REMINDER)));
  }
}
