package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

final class ConformanceFixtures {

  private ConformanceFixtures() {
  }

  static Graph chain(Node... middle) {
    List<Node> nodes = new ArrayList<>();
    nodes.add(node("s", NodeKind.START));
    nodes.addAll(List.of(middle));
    nodes.add(end("e"));
    List<Edge> edges = new ArrayList<>();
    for (int index = 1; index < nodes.size(); index++) {
      edges.add(link(nodes.get(index - 1).id(), nodes.get(index).id()));
    }
    return graph(nodes, edges);
  }

  static Graph branched(Node gateway, String... branchIds) {
    List<Node> nodes = new ArrayList<>(
        List.of(node("s", NodeKind.START), gateway, end("e")));
    List<Edge> edges = new ArrayList<>(List.of(link("s", gateway.id())));
    for (String branchId : branchIds) {
      String target = "t" + branchId;
      nodes.add(task(target));
      edges.add(link(gateway.id(), branchId, target));
      edges.add(link(target, "e"));
    }
    return graph(nodes, edges);
  }

  static Graph splitAndJoin(Node opening, NodeKind join) {
    String split = opening.id();
    return graph(
        List.of(node("s", NodeKind.START), opening, task("ta"), task("tb"),
            node("j", join), task("after"), end("e")),
        List.of(link("s", split), link(split, "a", "ta"),
            link(split, "b", "tb"), link("ta", "j"), link("tb", "j"),
            link("j", "after"), link("after", "e")));
  }

  static Graph waitingForAMessage() {
    Node waiting = node("w", NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME,
        "pago");
    return graph(
        List.of(node("s", NodeKind.START), task("a"), waiting, task("after"),
            end("e")),
        List.of(link("s", "a"), link("a", "w"),
            link("w", Ports.RECEIVED, "after"), link("after", "e")));
  }

  static RunLevel planWithActivities(Graph graph) {
    return RunLevel.of(graph, PublishedGraphs.none(), Semantics.CURRENT,
        TestActivities.catalog());
  }

  static ScriptedExpressions recording(ScriptedExpressions rules,
      List<String> evaluated, String expression, Object value) {
    return rules.computing(expression, scope -> {
      evaluated.add(expression);
      return new ExpressionEngine.Evaluated(value);
    });
  }
}
