package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;

class TaskPresentationDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode documentWith(String data) throws Exception {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"t","type":"human-task","data":{"label":"Conferir"%s}}],
        "edges":[]}}""".formatted(data));
  }

  private static NodeData dataOf(GraphDocument document) {
    return document.graph().nodes().get(0).data();
  }

  private static JsonNode writtenData(GraphDocument document) {
    return document.toJson(document.graph()).get("graph").get("nodes").get(0)
        .get("data");
  }

  @Test
  void readsAndWritesTheSubjectAndThePriorityAsText() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        ,"subject":"'Pedido ' + etapas.p.item","priority":"3\""""));

    assertEquals("'Pedido ' + etapas.p.item",
        dataOf(read).text(NodeField.SUBJECT));
    assertEquals("3", dataOf(read).text(NodeField.PRIORITY));
    assertEquals("'Pedido ' + etapas.p.item",
        writtenData(read).get("subject").textValue());
    assertEquals("3", writtenData(read).get("priority").textValue());
  }

  @Test
  void aDocumentWithoutThemIsWrittenAsBefore() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith(""));

    assertFalse(dataOf(read).has(NodeField.SUBJECT));
    assertFalse(writtenData(read).has("subject"));
    assertFalse(writtenData(read).has("priority"));
  }

  @Test
  void refusesAPriorityWrittenAsANumberAtItsPath() throws Exception {
    JsonNode document = documentWith(",\"priority\":3");

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains("priority"),
        refusal.getMessage());
  }
}
