package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.GATEWAY;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.cancelled;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.clock;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.order;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racing;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.stop;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

class EventGatewayRulesTest {

  private static List<ValidationIssue> issuesOf(Graph level) {
    return EventGatewayRules.of(level, level.node(GATEWAY).orElseThrow());
  }

  private static List<ValidationIssue> issuesOf(Node... targets) {
    return issuesOf(racing(targets));
  }

  private static Node named(String id, String eventName) {
    return node(id, NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME,
        eventName);
  }

  @Test
  void acceptsAMessageASignalAndAClock() {
    assertEquals(List.of(),
        issuesOf(order("o"), cancelled("c"), stop("p"), clock("clk")));
  }

  @Test
  void theWholeProcessWithTheGatewayPublishes() {
    List<ValidationIssue> errors = new GraphValidator(new FakeExpressions())
        .validate(racing(order("o"), stop("p"), clock("clk"))).stream()
        .filter(ValidationIssue::isError).toList();

    assertEquals(List.of(), errors);
  }

  @Test
  void theValidatorOfTheProcessAsksTheseRules() {
    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(racing(order("o")));

    assertTrue(issue(issues, "event-gateway-outputs:gw").isError());
  }

  @Test
  void acceptsReceiveTasksInPlaceOfTheEvents() {
    assertEquals(List.of(), issuesOf(receiving("r", "pedido"),
        receiving("c", "cancelado"), stop("p"), clock("clk")));
  }

  @Test
  void asksForTwoOrMoreOutputs() {
    List<ValidationIssue> issues = issuesOf(order("o"));

    assertEquals(List.of("event-gateway-outputs:gw"), keys(issues));
    assertEquals("gw: a decisão por evento precisa de duas ou mais saídas.",
        issues.getFirst().message());
  }

  @Test
  void leavesTheGatewayWithoutOutputsToTheCommonRule() {
    assertEquals(List.of(), issuesOf());
  }

  @Test
  void refusesATargetThatDoesNotWaitForAnEvent() {
    List<ValidationIssue> issues = issuesOf(order("o"), RunGraphs.task("t"));

    assertEquals(List.of("event-gateway-target:t"), keys(issues));
    assertEquals("t: depois da decisão por evento só entram Aguardar evento, "
        + "Temporizador e Receber mensagem.", issues.getFirst().message());
  }

  @Test
  void refusesTheReceiveTaskBesideTheEventOfAMessage() {
    assertEquals(List.of("event-gateway-mixed-messages:gw"),
        keys(issuesOf(receiving("r", "pedido"), cancelled("c"))));
  }

  @Test
  void refusesABoundaryOnTheReceiveTask() {
    Graph level = racing(receiving("r", "pedido"), clock("clk"));
    List<Node> nodes = new ArrayList<>(level.nodes());
    nodes.add(RunGraphs.exception("b", "r"));

    assertEquals(List.of("event-gateway-target-boundary:r"),
        keys(issuesOf(Graph.of(nodes, level.edges())
            .withDeclarations(level.declarations()))));
  }

  @Test
  void refusesTheDeadlineOfTheWait() {
    List<ValidationIssue> issues = issuesOf(
        order("o").with(NodeField.DEADLINE, RunGraphs.hours(2)), stop("p"));

    assertEquals(List.of("event-gateway-target-deadline:o"), keys(issues));
    assertEquals("deadline", issues.getFirst().field());
  }

  @Test
  void refusesTheSameMessageInTwoTargets() {
    List<ValidationIssue> byEvent = issuesOf(order("o1"), order("o2"));
    List<ValidationIssue> byTask = issuesOf(receiving("r1", "pedido"),
        receiving("r2", "pedido"));

    assertEquals(List.of("event-gateway-repeated-event:o2"), keys(byEvent));
    assertEquals(List.of("event-gateway-repeated-event:r2"), keys(byTask));
  }

  @Test
  void anySignalRepeatsASignalWithAName() {
    Node any = SignalGraphs.waiting("any", null);

    assertEquals(List.of("event-gateway-repeated-event:any"),
        keys(issuesOf(stop("p"), any)));
    assertEquals(List.of("event-gateway-repeated-event:p"),
        keys(issuesOf(any, stop("p"))));
  }

  @Test
  void theSignalThatIsNotDeclaredIsLeftToItsOwnRule() {
    assertEquals(List.of(),
        issuesOf(stop("p"), SignalGraphs.waiting("x", "sumiu")));
  }

  @Test
  void refusesTheSameNameInTwoWaitsOfTheOldFormat() {
    assertEquals(List.of("event-gateway-repeated-event:b"),
        keys(issuesOf(named("a", "pago"), named("b", " pago "))));
    assertEquals(List.of(),
        issuesOf(named("a", "pago"), named("b", "cancelado")));
  }

  @Test
  void acceptsTwoClocks() {
    assertEquals(List.of(), issuesOf(clock("c1"), clock("c2")));
  }

  @Test
  void saysNothingAboutTheOtherBlocks() {
    Node task = RunGraphs.task("t");

    assertEquals(List.of(), EventGatewayRules.of(around(task), task));
  }
}
