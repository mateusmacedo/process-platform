package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.domain.model.CollaborationReferences;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.WorkspaceConnections;
import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.VersionRef;

/**
 * A Table 7.4 do BPMN no serviço, com a lista de exemplos que o painel também
 * confere ({@code message-flow-table.json}): cada célula, com a linha na origem
 * e a coluna no destino, e os lados de cada tipo de bloco e da raia.
 */
class MessageFlowTableTest {

  private static final String POOL = "pool";
  private static final String LANE = "lane";
  private static final String STORE = "p-loja";
  private static final String SELLER = "p-vendas";
  private static final VersionRef SELLING = new VersionRef("process-7", 2);
  private static final Graph EVERY_KIND = everyKind();

  private final GraphValidator validator = new GraphValidator(
      new CelExpressionEngine());

  private static Graph everyKind() {
    List<Node> nodes = new ArrayList<>();
    for (NodeKind kind : NodeKind.values()) {
      nodes.add(Node.of(kind.value(), kind, kind.label()));
    }
    return Graph.of(nodes, List.of())
        .withLanes(List.of(new Lane(LANE, "Compras")));
  }

  private static JsonNode table() throws IOException {
    try (InputStream file = MessageFlowTableTest.class
        .getResourceAsStream("/conformance/message-flow-table.json")) {
      return new ObjectMapper().readTree(file);
    }
  }

  static Stream<Arguments> cells() throws IOException {
    List<Arguments> cells = new ArrayList<>();
    for (JsonNode cell : table().get("cells")) {
      cells.add(Arguments.of(cell.get("from").asText(),
          cell.get("to").asText(), cell.get("allowed").asBoolean()));
    }
    return cells.stream();
  }

  static Stream<Arguments> kinds() throws IOException {
    List<Arguments> kinds = new ArrayList<>();
    for (JsonNode kind : table().get("kinds")) {
      kinds.add(Arguments.of(kind.get("kind").asText(),
          kind.get("source").asBoolean(), kind.get("target").asBoolean()));
    }
    return kinds.stream();
  }

  private static MessageFlow.End end(String participant, String element) {
    return POOL.equals(element)
        ? MessageFlow.End.ofPool(participant)
        : new MessageFlow.End(participant, element);
  }

  /** Se o serviço aceita o fluxo da loja, que é o processo, para as vendas. */
  private boolean accepts(String from, String to) {
    Collaboration collaboration = Collaboration.of("col",
        List.of(
            Participant.of(STORE, "Loja", new ParticipantProcess.Self()),
            Participant.of(SELLER, "Vendas",
                new ParticipantProcess.PublishedVersion(
                    SELLING.definitionId(), "Vender", SELLING.version()))),
        List.of(
            MessageFlow.of("mf", null, end(STORE, from), end(SELLER, to))));
    CollaborationReferences references = CollaborationReferences.of(List.of(),
        PublishedGraphs.of(Map.of(SELLING, EVERY_KIND)));
    return validator
        .validate(
            EVERY_KIND.withDeclarations(
                Declarations.empty().withCollaboration(collaboration)),
            PublishedGraphs.none(), WorkspaceConnections.none(), references)
        .stream()
        .noneMatch(issue -> issue.code().startsWith("message-flow-"));
  }

  @ParameterizedTest
  @MethodSource("cells")
  void followsEachCellOfTheTable(String from, String to, boolean allowed) {
    assertEquals(allowed, accepts(from, to));
  }

  @ParameterizedTest
  @MethodSource("kinds")
  void followsTheSidesOfEachKind(String kind, boolean source,
      boolean target) {
    assertEquals(source, accepts(kind, POOL));
    assertEquals(target, accepts(POOL, kind));
  }

  @Test
  void theTableHasEveryCellAndEveryKind() throws IOException {
    Set<String> covered = new HashSet<>();
    for (JsonNode kind : table().get("kinds")) {
      covered.add(kind.get("kind").asText());
    }

    assertEquals(36, cells().count());
    assertTrue(covered.remove(LANE));
    assertEquals(NodeKind.values().length, covered.size());
  }
}
