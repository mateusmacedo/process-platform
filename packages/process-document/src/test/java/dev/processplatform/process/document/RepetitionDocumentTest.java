package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.Repetition;

/** A repetição da tarefa e da aprovação no documento do painel. */
class RepetitionDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String REPETITION = "repetition";

  private static JsonNode documentWith(String data)
      throws JsonProcessingException {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"t","type":"human-task","data":{"label":"Cotar"%s}}],
        "edges":[]}}""".formatted(data));
  }

  private static NodeData dataOf(GraphDocument document) {
    return document.graph().nodes().get(0).data();
  }

  private static JsonNode writtenData(GraphDocument document, Graph graph) {
    return document.toJson(graph).get("graph").get("nodes").get(0)
        .get("data");
  }

  @Test
  void readsAndWritesBackTheWholeRepetition() throws JsonProcessingException {
    JsonNode source = documentWith("""
        ,"repetition":{"mode":"parallel","maxConcurrency":3,
        "source":{"kind":"list","expression":"etapas.pedido.itens"},
        "completionCondition":"repeticao.concluidas >= 2"}""");

    GraphDocument read = GraphDocument.read(source);

    assertEquals(new Repetition("parallel", 3.0,
        new Repetition.Source("list", "etapas.pedido.itens"),
        "repeticao.concluidas >= 2"), dataOf(read).repetition());
    assertEquals(source.at("/graph/nodes/0/data/repetition"),
        writtenData(read, read.graph()).get(REPETITION));
  }

  @Test
  void theOptionalPartsMayBeMissingAndTheValueMayBeOutOfTheRule()
      throws JsonProcessingException {
    JsonNode source = documentWith(
        ",\"repetition\":{\"mode\":\"random\",\"source\":{\"kind\":\"x\"}}");

    GraphDocument read = GraphDocument.read(source);

    assertEquals(
        new Repetition("random", null, new Repetition.Source("x", null), null),
        dataOf(read).repetition());
    assertEquals(source.at("/graph/nodes/0/data/repetition"),
        writtenData(read, read.graph()).get(REPETITION));
  }

  @Test
  void theStepWithoutTheFieldOpensOnce() throws JsonProcessingException {
    GraphDocument read = GraphDocument.read(documentWith(""));

    assertNull(dataOf(read).repetition());
    assertFalse(writtenData(read, read.graph()).has(REPETITION));
  }

  @Test
  void keepsWhatItDoesNotKnowAndTakesOutWhatLeft()
      throws JsonProcessingException {
    GraphDocument read = GraphDocument.read(documentWith("""
        ,"repetition":{"mode":"parallel","maxConcurrency":3,"note":"nova",
        "source":{"kind":"count","expression":"3","hint":"dica"},
        "completionCondition":"true"}"""));
    Graph graph = read.graph();
    Node node = graph.nodes().get(0).with(NodeField.REPETITION,
        new Repetition("sequential", null,
            new Repetition.Source("candidates", null), null));
    Graph changed = new Graph(List.of(node), graph.edges(), graph.lanes(),
        graph.declarations());

    JsonNode written = writtenData(read, changed).get(REPETITION);

    assertEquals(JSON.readTree("""
        {"mode":"sequential","note":"nova",
        "source":{"kind":"candidates","hint":"dica"}}"""), written);
  }

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
      "[] | repetition",
      "{\"source\":{\"kind\":\"count\"}} | repetition.mode",
      "{\"mode\":\"parallel\"} | repetition.source",
      "{\"mode\":\"parallel\",\"source\":{}} | repetition.source.kind",
      "{\"mode\":\"parallel\",\"maxConcurrency\":\"3\","
          + "\"source\":{\"kind\":\"count\"}} | repetition.maxConcurrency"})
  void refusesAnotherShapeAtItsPath(String repetition, String path)
      throws JsonProcessingException {
    JsonNode document = documentWith(",\"repetition\":" + repetition);

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains(path), refusal.getMessage());
  }
}
