package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.application.service.CompareRevisions;
import dev.processplatform.process.core.domain.model.RevisionDiff;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;

class ComparisonResponseTest {

  private static Node node(String id, String title) {
    return Node.of(id, NodeKind.TASK, title);
  }

  private static Edge edge(String id, String source, String target) {
    return new Edge(id, source, Ports.SINGLE_OUTPUT, target, Ports.INPUT,
        null);
  }

  private static Declarations declaring(String id, String name) {
    ErrorDeclaration error = new ErrorDeclaration(id, name, name, null,
        List.of(), Map.of());
    return new Declarations(List.of(), List.of(error), List.of());
  }

  private static ComparisonResponse compare(Graph before, Graph after) {
    return ComparisonResponse.of(new CompareRevisions.Result("1", "draft",
        RevisionDiff.between(before, after)));
  }

  @Test
  void groupsTheNodesTheEdgesAndTheLanesByWhatHappenedToThem() {
    Graph before = Graph
        .of(List.of(node("a", "A"), node("b", "B"), node("c", "C")),
            List.of(edge("e1", "a", "b"), edge("e2", "b", "c"),
                edge("e3", "a", "c")))
        .withLanes(List.of(new Lane("l1", "Jurídico"),
            new Lane("l2", "Financeiro")));
    Graph after = Graph
        .of(List.of(node("a", "A"), node("b", "Triagem"), node("d", "D")),
            List.of(edge("e1", "a", "d"), edge("e2", "b", "d"),
                edge("e4", "a", "b")))
        .withLanes(List.of(new Lane("l1", "Jurídico novo"),
            new Lane("l3", "Compras")));

    ComparisonResponse response = compare(before, after);

    assertEquals("1", response.from());
    assertEquals("draft", response.to());
    assertEquals(List.of("d"), ids(response.nodes().added()));
    assertEquals(List.of("c"), ids(response.nodes().removed()));
    assertEquals("b", response.nodes().changed().get(0).nodeId());
    assertEquals(1, response.nodes().changed().get(0).fields().size());
    assertEquals("e4", response.edges().added().get(0).edgeId());
    assertEquals("e3", response.edges().removed().get(0).edgeId());
    assertEquals(2, response.edges().changed().size());
    assertEquals("l3", response.lanes().added().get(0).laneId());
    assertEquals("l2", response.lanes().removed().get(0).laneId());
    assertEquals("Jurídico", response.lanes().changed().get(0).previousName());
  }

  @Test
  void groupsTheDeclarationsByWhatHappenedToThem() {
    Graph before = Graph.empty().withDeclarations(declaring("a", "A"));
    Graph after = Graph.empty().withDeclarations(declaring("b", "B"));

    ComparisonResponse response = compare(before, after);

    assertEquals(List.of(
        new ComparisonResponse.DeclarationEntry("b", "B", "Erro")),
        response.declarations().added());
    assertEquals(List.of(
        new ComparisonResponse.DeclarationEntry("a", "A", "Erro")),
        response.declarations().removed());
    assertTrue(response.declarations().changed().isEmpty());
  }

  @Test
  void answersEmptyGroupsForTwoEqualDrawings() {
    ComparisonResponse response = compare(Graph.empty(), Graph.empty());

    assertTrue(response.nodes().added().isEmpty());
    assertTrue(response.edges().changed().isEmpty());
    assertTrue(response.lanes().removed().isEmpty());
  }

  private static List<String> ids(List<ComparisonResponse.NodeEntry> entries) {
    return entries.stream().map(ComparisonResponse.NodeEntry::nodeId)
        .toList();
  }
}
