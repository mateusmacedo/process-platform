package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;

/** Os candidatos da tarefa no documento do painel. */
class CandidatesDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String CANDIDATES = "candidates";

  private static JsonNode documentWith(String data)
      throws JsonProcessingException {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"t","type":"human-task","data":{"label":"Conferir"%s}}],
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
  void readsAndWritesBackTheCandidatesAsTheyCameEvenOutOfTheRule()
      throws JsonProcessingException {
    JsonNode source = documentWith("""
        ,"candidates":[{"kind":"person","id":"p-1"},
        {"kind":"card-assignee"},{"kind":"team","id":"t-1"},
        {"kind":"group"}]""");

    GraphDocument read = GraphDocument.read(source);

    assertEquals(
        List.of(new Candidate("person", "p-1"),
            new Candidate("card-assignee", null), new Candidate("team", "t-1"),
            new Candidate("group", null)),
        dataOf(read).candidates());
    assertEquals(source.at("/graph/nodes/0/data/candidates"),
        writtenData(read, read.graph()).get(CANDIDATES));
  }

  @Test
  void readsAndWritesBackTheExpressionsOfTheCandidate()
      throws JsonProcessingException {
    JsonNode source = documentWith("""
        ,"candidates":[{"kind":"person","expression":"etapas.a.b"},
        {"kind":"position","id":"c-1","sameUnitAs":"execucao.iniciadaPor",
        "note":"gestor"}]""");

    GraphDocument read = GraphDocument.read(source);

    assertEquals(
        List.of(new Candidate("person", null, "etapas.a.b", null),
            new Candidate("position", "c-1", null, "execucao.iniciadaPor")),
        dataOf(read).candidates());
    assertEquals(source.at("/graph/nodes/0/data/candidates"),
        writtenData(read, read.graph()).get(CANDIDATES));
  }

  @Test
  void theEmptyListIsNotTheMissingField() throws JsonProcessingException {
    GraphDocument empty = GraphDocument
        .read(documentWith(",\"candidates\":[]"));
    GraphDocument missing = GraphDocument.read(documentWith(""));

    assertTrue(dataOf(empty).has(NodeField.CANDIDATES));
    assertEquals(JSON.createArrayNode(),
        writtenData(empty, empty.graph()).get(CANDIDATES));
    assertFalse(dataOf(missing).has(NodeField.CANDIDATES));
    assertFalse(writtenData(missing, missing.graph()).has(CANDIDATES));
  }

  @Test
  void theEmptyListIsNotTheMissingFieldInANewDocument()
      throws JsonProcessingException {
    Graph empty = GraphDocument.read(documentWith(",\"candidates\":[]"))
        .graph();
    Graph missing = GraphDocument.read(documentWith("")).graph();

    GraphDocument emptyAgain = GraphDocument
        .read(GraphDocument.newDocument(empty));
    GraphDocument missingAgain = GraphDocument
        .read(GraphDocument.newDocument(missing));

    assertTrue(dataOf(emptyAgain).has(NodeField.CANDIDATES));
    assertEquals(List.of(), dataOf(emptyAgain).candidates());
    assertFalse(dataOf(missingAgain).has(NodeField.CANDIDATES));
  }

  @Test
  void keepsWhatItDoesNotKnowOfTheCandidateThatStays()
      throws JsonProcessingException {
    GraphDocument read = GraphDocument.read(documentWith("""
        ,"candidates":[{"kind":"role","id":"x-1","note":"papel"},
        {"kind":"person","id":"x-1","note":"pessoa"}]"""));
    Graph graph = read.graph();
    Node node = graph.nodes().get(0).with(NodeField.CANDIDATES, List
        .of(new Candidate("person", "x-1"), new Candidate("unit", "u-1")));
    Graph changed = new Graph(List.of(node), graph.edges(), graph.lanes(),
        graph.declarations());

    JsonNode written = writtenData(read, changed).get(CANDIDATES);

    assertEquals(JSON.readTree("""
        [{"kind":"person","id":"x-1","note":"pessoa"},
        {"kind":"unit","id":"u-1"}]"""), written);
  }

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
      "{\"kind\":\"person\"} | candidates",
      "[\"p-1\"] | candidates[0]",
      "[{\"id\":\"p-1\"}] | candidates[0].kind"})
  void refusesAnotherShapeAtItsPath(String candidates, String path)
      throws JsonProcessingException {
    JsonNode document = documentWith(",\"candidates\":" + candidates);

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains(path), refusal.getMessage());
  }
}
