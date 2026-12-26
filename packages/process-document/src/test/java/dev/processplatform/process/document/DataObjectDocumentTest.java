package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class DataObjectDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode documentWith(String data) throws Exception {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"o","type":"data-object","data":{"label":"Pedido"%s}}],
        "edges":[]}}""".formatted(data));
  }

  @Test
  void readsAndWritesTheDataObject() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        ,"description":"O pedido do cliente","collection":true,\
        "itemRef":"pedido\""""));

    Node object = read.graph().nodes().get(0);
    assertEquals(NodeKind.DATA_OBJECT, object.kind());
    assertEquals(true, object.data().flag(NodeField.COLLECTION));
    assertEquals("pedido", object.data().text(NodeField.ITEM_REF));
    JsonNode written = read.toJson(read.graph()).get("graph").get("nodes")
        .get(0);
    assertEquals("data-object", written.get("type").textValue());
    assertEquals(JSON.readTree("""
        {"label":"Pedido","description":"O pedido do cliente",
        "collection":true,"itemRef":"pedido"}"""), written.get("data"));
  }

  @Test
  void refusesAListMarkThatIsNotAFlagAtItsPath() throws Exception {
    JsonNode document = documentWith(",\"collection\":\"sim\"");

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains("collection"),
        refusal.getMessage());
  }
}
