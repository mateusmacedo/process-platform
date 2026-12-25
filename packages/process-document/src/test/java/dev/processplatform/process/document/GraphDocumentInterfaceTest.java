package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;

class GraphDocumentInterfaceTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String DECLARATIONS = "declarations";

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[{"id":"recusa","name":"Recusa"}],
        "eventDefinitions":[
         {"id":"geral","type":"message","messageRef":"pago",
          "operationRef":"consultar"}],
        "messages":[
         {"id":"pedido","name":"pedido.recebido"},
         {"id":"pago","name":"pedido.pago"}],
        "interfaces":[
         {"id":"pedidos","name":"Pedidos","operations":[
          {"id":"consultar","name":"Consultar","inMessageRef":"pedido",
           "outMessageRef":"pago","errorRefs":["recusa"],
           "documentation":[{"text":"Lê o pedido."}],
           "extensionElements":{"a":1}},
          {"id":"avisar","name":"Avisar","inMessageRef":"",
           "errorRefs":[]}],
          "documentation":[{"text":"Do ERP."}],
          "extensionElements":{"b":2}}],
        "supportedInterfaceRefs":["pedidos"]},
       "graph":{"nodes":[
        {"id":"a","type":"automated-task","position":{"x":1,"y":2},
         "data":{"label":"Consultar","operationRef":"http.request.v1",
          "activityType":"http.request.v1","operation":"texto livre"}},
        {"id":"r","type":"receive-task","position":{"x":1,"y":2},
         "data":{"label":"Receber","messageRef":"pago",
          "operationRef":"consultar"}}],
       "edges":[]}}
      """;

  @Test
  void readsTheInterfacesTheirOperationsAndWhoRefersThem() throws Exception {
    Graph graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Declarations declarations = graph.declarations();
    OperationDeclaration lookup = declarations.operation("consultar")
        .orElseThrow();
    OperationDeclaration notify = declarations.operation("avisar")
        .orElseThrow();
    assertEquals("Pedidos",
        declarations.declaredInterface("pedidos").orElseThrow().name());
    assertEquals("pedido", lookup.inMessageRef());
    assertEquals("pago", lookup.outMessageRef());
    assertEquals(List.of("recusa"), lookup.errorRefs());
    assertEquals("", notify.inMessageRef());
    assertNull(notify.outMessageRef());
    assertEquals(List.of("pedidos"), declarations.supportedInterfaceRefs());
    assertEquals(
        new EventDefinition.MessageDefinition("geral", "pago", "consultar",
            List.of(), Map.of()),
        declarations.eventDefinitions().get(0));
    assertEquals("http.request.v1",
        graph.nodes().get(0).data().text(NodeField.OPERATION_REF));
    assertEquals("texto livre",
        graph.nodes().get(0).data().text(NodeField.OPERATION));
    assertEquals("consultar",
        graph.nodes().get(1).data().text(NodeField.OPERATION_REF));
  }

  @Test
  void writesTheSameInterfacesBack() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesNoMemberForAProcessWithoutInterfaces() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get(DECLARATIONS))
        .remove(List.of("interfaces", "supportedInterfaceRefs"));
    GraphDocument without = GraphDocument.read(source);

    JsonNode written = without.toJson(without.graph());

    assertEquals(source, written);
    assertFalse(written.get(DECLARATIONS).has("interfaces"));
  }

  @Test
  void emptiesTheMembersTheDocumentAlreadyHad() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations onlyErrors = new Declarations(List.of(),
        document.graph().declarations().errors(), List.of());

    JsonNode written = document
        .toJson(document.graph().withDeclarations(onlyErrors))
        .get(DECLARATIONS);

    assertEquals(JSON.readTree("[]"), written.get("interfaces"));
    assertEquals(JSON.readTree("[]"), written.get("supportedInterfaceRefs"));
  }

  @Test
  void anInterfaceWithoutOperationsMayBeSavedAsADraft() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    source.set(DECLARATIONS,
        JSON.readTree("{\"interfaces\":[{\"id\":\"a\",\"name\":\"\"}]}"));

    Declarations declarations = GraphDocument.read(source).graph()
        .declarations();

    assertEquals(List.of(new InterfaceDeclaration("a", "", List.of(),
        List.of(), Map.of())), declarations.interfaces());
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(delimiter = '|', value = {
      "{\"interfaces\":{}} | declarations.interfaces",
      "{\"interfaces\":[{\"id\":\"a\"}]} | declarations.interfaces[0].name",
      "{\"interfaces\":[{\"id\":\"a\",\"name\":\"b\","
          + "\"implementationRef\":\"c\"}]} | "
          + "declarations.interfaces[0].implementationRef",
      "{\"interfaces\":[{\"id\":\"a\",\"name\":\"b\",\"operations\":["
          + "{\"id\":\"o\",\"name\":\"c\"}]}]} | "
          + "declarations.interfaces[0].operations[0].inMessageRef",
      "{\"supportedInterfaceRefs\":[1]} | "
          + "declarations.supportedInterfaceRefs[0]"})
  void refusesInterfacesOutOfShapeNamingWhereTheyAre(String declarations,
      String path) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    document.set(DECLARATIONS, JSON.readTree(declarations));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + path + ".", error.getMessage());
  }
}
