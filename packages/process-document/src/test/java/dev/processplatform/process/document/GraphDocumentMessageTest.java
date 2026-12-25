package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class GraphDocumentMessageTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[
         {"id":"geral","type":"message","messageRef":"pedido",
          "documentation":[{"text":"Do cliente."}],
          "extensionElements":{"a":1}}],
        "messages":[
         {"id":"pedido","name":"pedido.recebido","itemRef":"item",
          "documentation":[{"text":"Chega do cliente."}],
          "extensionElements":{"a":1}},
         {"id":"cancelado","name":"pedido.cancelado"}]},
       "graph":{"nodes":[
        {"id":"w","type":"wait-event","position":{"x":1,"y":2},
         "data":{"label":"Esperar",
          "eventDefinitions":[{"id":"d1","type":"message"}],
          "eventDefinitionRefs":["geral"]}},
        {"id":"r","type":"receive-task","position":{"x":1,"y":2},
         "data":{"label":"Receber","messageRef":"pedido",
          "outputKey":"pedido"}},
        {"id":"m","type":"send-message","position":{"x":1,"y":2},
         "data":{"label":"Enviar","messageRef":"cancelado"}}],
       "edges":[]}}
      """;

  @Test
  void readsTheMessagesTheirDefinitionsAndTheTasksThatReferThem()
      throws Exception {
    Graph graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Declarations declarations = graph.declarations();
    NodeData receive = graph.nodes().get(1).data();
    assertEquals("pedido.recebido",
        declarations.message("pedido").orElseThrow().name());
    assertEquals("item",
        declarations.message("pedido").orElseThrow().itemRef());
    assertEquals(List.of(EventDefinition.MessageDefinition.of("d1", null)),
        graph.nodes().get(0).data().eventDefinitions());
    assertEquals(NodeKind.RECEIVE_TASK, graph.nodes().get(1).kind());
    assertEquals("pedido", receive.text(NodeField.MESSAGE_REF));
    assertEquals("pedido", receive.text(NodeField.OUTPUT_KEY));
  }

  @Test
  void writesTheSameMessagesBack() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesNoMessagesMemberForAProcessWithoutThem() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get("declarations")).remove("messages");
    GraphDocument without = GraphDocument.read(source);

    JsonNode written = without.toJson(without.graph());

    assertFalse(written.get("declarations").has("messages"));
  }

  @Test
  void keepsAMessageWithoutExtras() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(new MessageDeclaration(
            "pedido", "pedido.novo", null, List.of(), Map.of())));

    JsonNode written = document
        .toJson(document.graph().withDeclarations(declarations))
        .at("/declarations/messages");

    assertEquals(
        JSON.readTree("[{\"id\":\"pedido\",\"name\":\"pedido.novo\"}]"),
        written);
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(delimiter = '|', value = {
      "{\"messages\":[{\"id\":\"a\"}]} | declarations.messages[0].name",
      "{\"messages\":[{\"id\":\"a\",\"name\":\"b\",\"x\":1}]} | "
          + "declarations.messages[0].x",
      "{\"eventDefinitions\":[{\"id\":\"a\",\"type\":\"message\","
          + "\"signalRef\":\"b\"}]} | "
          + "declarations.eventDefinitions[0].signalRef"})
  void refusesMessagesOutOfShapeNamingWhereTheyAre(String declarations,
      String path) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    document.set("declarations", JSON.readTree(declarations));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + path + ".", error.getMessage());
  }
}
