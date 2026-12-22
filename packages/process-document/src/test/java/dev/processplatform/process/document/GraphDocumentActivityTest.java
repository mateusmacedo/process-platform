package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * A atividade, a conexão e a entrada da atividade da tarefa automatizada e
 * do envio de mensagem (catálogo de nós versão 5, ADR 0044), no formato que
 * o editor grava.
 */
class GraphDocumentActivityTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "graph":{"nodes":[
        {"id":"registrar","type":"automated-task",
         "position":{"x":480,"y":120},
         "data":{"label":"Registrar pedido","key":"registrar",
          "activityType":"http.request.v1","connectionId":"c-erp",
          "inputMappings":[
           {"id":"i1","key":"method","expression":"\\"POST\\""},
           {"id":"i2","key":"path","expression":"\\"/pedidos/\\" + entrada.id",
            "hint":"fica"}],
          "system":"ERP"}},
        {"id":"avisar","type":"send-message","position":{"x":700,"y":120},
         "data":{"label":"Avisar","activityType":"email.send.v1",
          "connectionId":"c-mail"}}],
       "edges":[]}}
      """;

  @Test
  void readsTheActivityTheConnectionAndTheInputOfTheBlock() throws Exception {
    Graph graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Node request = graph.node("registrar").orElseThrow();
    assertEquals("http.request.v1",
        request.data().text(NodeField.ACTIVITY_TYPE));
    assertEquals("c-erp", request.data().text(NodeField.CONNECTION_ID));
    assertEquals(List.of(new DataMapping("i1", "method", "\"POST\""),
        new DataMapping("i2", "path", "\"/pedidos/\" + entrada.id")),
        request.data().inputMappings());
    Node message = graph.node("avisar").orElseThrow();
    assertEquals("email.send.v1",
        message.data().text(NodeField.ACTIVITY_TYPE));
    assertEquals(List.of(), message.data().inputMappings());
  }

  @Test
  void writesTheSameBlocksBackWithoutLosingTheDrawing() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    ObjectNode written = document.toJson(document.graph());

    assertEquals(original, written);
  }

  @Test
  void writesTheChangedActivityConnectionAndInput() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Node request = document.graph().node("registrar").orElseThrow();
    List<DataMapping> inputs = List.of(
        new DataMapping("i2", "path", "\"/novo\""),
        new DataMapping("i3", "body", "entrada.corpo"));
    Node changed = request.withData(request.data()
        .with(NodeField.ACTIVITY_TYPE, "http.request.v2")
        .with(NodeField.INPUT_MAPPINGS, inputs)
        .without(NodeField.CONNECTION_ID));

    JsonNode written = document.toJson(new Graph(List.of(changed),
        List.of(), List.of()));

    JsonNode data = written.at("/graph/nodes/0/data");
    assertEquals("http.request.v2", data.get("activityType").textValue());
    assertFalse(data.has("connectionId"));
    JsonNode mappings = data.get("inputMappings");
    assertEquals(2, mappings.size());
    assertEquals("\"/novo\"", mappings.get(0).get("expression").textValue());
    assertEquals("fica", mappings.get(0).get("hint").textValue());
    assertEquals("body", mappings.get(1).get("key").textValue());
    assertEquals("ERP", data.get("system").textValue());
  }

  @Test
  void writesTheBlockOfANewDocument() {
    Node request = Node.of("r", NodeKind.AUTOMATED_TASK, "Registrar")
        .with(NodeField.ACTIVITY_TYPE, "http.request.v1")
        .with(NodeField.CONNECTION_ID, "c-erp")
        .with(NodeField.INPUT_MAPPINGS,
            List.of(new DataMapping("i1", "method", "\"GET\"")));

    ObjectNode written = GraphDocument
        .newDocument(new Graph(List.of(request), List.of(), List.of()));

    JsonNode data = written.at("/graph/nodes/0/data");
    assertEquals("c-erp", data.get("connectionId").textValue());
    assertEquals("method",
        data.at("/inputMappings/0/key").textValue());
  }

  static Stream<Arguments> blocksOutOfShape() {
    return Stream.of(
        Arguments.of("""
            {"activityType":1}""", "activityType"),
        Arguments.of("""
            {"connectionId":{"id":"c"}}""", "connectionId"),
        Arguments.of("""
            {"inputMappings":{"method":"1"}}""", "inputMappings"),
        Arguments.of("""
            {"inputMappings":[{"id":"i1","key":"method"}]}""",
            "inputMappings[0].expression"));
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("blocksOutOfShape")
  void refusesABlockWithAFieldOfTheWrongType(String data, String path)
      throws Exception {
    ObjectNode values = (ObjectNode) JSON.readTree(data);
    values.put("label", "R");
    JsonNode json = JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[{"id":"r",
         "type":"automated-task","data":%s}],"edges":[]}}"""
        .formatted(values));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(json));

    assertEquals("O documento do processo não tem o formato esperado em "
        + "graph.nodes[0].data." + path + ".", error.getMessage());
  }
}
