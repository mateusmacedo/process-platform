package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;

class GraphDocumentCorrelationTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[],
        "messages":[
         {"id":"pedido","name":"pedido.recebido","itemRef":"item",
          "retention":"PT24H"}],
        "correlationProperties":[
         {"id":"prop","name":"Número","type":"number",
          "retrievalExpressions":[
           {"id":"x1","messageRef":"pedido","messagePath":"mensagem.numero",
            "language":"urn:process-platform:expression:cel",
            "documentation":[{"text":"O número do pedido."}],
            "extensionElements":{"a":1}},
           {"messageRef":"pago","messagePath":"mensagem.codigo"}],
          "documentation":[{"text":"Do pedido."}],
          "extensionElements":{"b":2}},
         {"id":"livre","retrievalExpressions":[]}],
        "correlationKeys":[
         {"id":"chave","name":"Pedido","correlationPropertyRefs":["prop"],
          "documentation":[{"text":"A conversa."}],
          "extensionElements":{"c":3}},
         {"id":"vazia","correlationPropertyRefs":[]}]},
       "graph":{"nodes":[],"edges":[]}}
      """;

  private static Declarations declarationsOf(String document)
      throws Exception {
    return GraphDocument.read(JSON.readTree(document)).graph()
        .declarations();
  }

  @Test
  void readsThePropertiesTheKeysAndTheRetention() throws Exception {
    Declarations declarations = declarationsOf(DOCUMENT);

    CorrelationProperty property = declarations.correlationProperties()
        .getFirst();
    CorrelationKey key = declarations.correlationKeys().getFirst();
    assertEquals("PT24H", declarations.messages().getFirst().retention());
    assertEquals("Número", property.name());
    assertEquals("number", property.type());
    assertEquals(RetrievalExpression.of("pago", "mensagem.codigo"),
        property.expressionFor("pago").orElseThrow());
    assertEquals("x1", property.expressionFor("pedido").orElseThrow().id());
    assertEquals(List.of("prop"), key.correlationPropertyRefs());
    assertEquals("A conversa.", key.documentation().getFirst().text());
  }

  @Test
  void whatMayBeMissingIsReadAsAbsent() throws Exception {
    Declarations declarations = declarationsOf("""
        {"version":2,"lanes":[],"declarations":{
          "correlationProperties":[{"id":"p"}],
          "correlationKeys":[{"id":"k"}]},
         "graph":{"nodes":[],"edges":[]}}
        """);

    CorrelationProperty property = declarations.correlationProperties()
        .getFirst();
    CorrelationKey key = declarations.correlationKeys().getFirst();
    assertNull(property.name());
    assertNull(property.type());
    assertEquals(List.of(), property.retrievalExpressions());
    assertNull(key.name());
    assertEquals(List.of(), key.correlationPropertyRefs());
  }

  @Test
  void writesTheSameDocumentBack() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesTheShortNameOfTheLanguageAsItsUri() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT
        .replace("urn:process-platform:expression:cel", "cel")));

    assertEquals("urn:process-platform:expression:cel",
        document.toJson(document.graph()).at("/declarations/"
            + "correlationProperties/0/retrievalExpressions/0/language")
            .asText());
  }

  @Test
  void writesNoMemberForAProcessWithoutCorrelation() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get("declarations")).remove("correlationKeys");
    ((ObjectNode) source.get("declarations"))
        .remove("correlationProperties");
    GraphDocument without = GraphDocument.read(source);

    JsonNode written = without.toJson(without.graph()).get("declarations");

    assertFalse(written.has("correlationKeys"));
    assertFalse(written.has("correlationProperties"));
  }

  @Test
  void emptiesTheMembersOfADocumentThatLostItsCorrelation()
      throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations declared = document.graph().declarations();
    Declarations without = new Declarations(declared.itemDefinitions(),
        declared.errors(), declared.eventDefinitions(),
        declared.escalations(), declared.signals(), declared.messages());

    JsonNode written = document
        .toJson(document.graph().withDeclarations(without))
        .get("declarations");

    assertEquals(JSON.readTree("[]"), written.get("correlationKeys"));
    assertEquals(JSON.readTree("[]"), written.get("correlationProperties"));
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(delimiter = '|', value = {
      "{\"correlationProperties\":[{\"name\":\"a\"}]} | "
          + "declarations.correlationProperties[0].id",
      "{\"correlationProperties\":[{\"id\":\"a\",\"x\":1}]} | "
          + "declarations.correlationProperties[0].x",
      "{\"correlationProperties\":[{\"id\":\"a\","
          + "\"retrievalExpressions\":[{\"messageRef\":\"m\"}]}]} | "
          + "declarations.correlationProperties[0]"
          + ".retrievalExpressions[0].messagePath",
      "{\"correlationProperties\":[{\"id\":\"a\","
          + "\"retrievalExpressions\":[{\"messagePath\":\"m\"}]}]} | "
          + "declarations.correlationProperties[0]"
          + ".retrievalExpressions[0].messageRef",
      "{\"correlationKeys\":[{\"id\":\"a\","
          + "\"correlationPropertyRefs\":[1]}]} | "
          + "declarations.correlationKeys[0].correlationPropertyRefs[0]",
      "{\"correlationKeys\":[{\"id\":\"a\",\"type\":\"text\"}]} | "
          + "declarations.correlationKeys[0].type",
      "{\"messages\":[{\"id\":\"a\",\"name\":\"b\","
          + "\"retention\":24}]} | declarations.messages[0].retention"})
  void refusesWhatIsOutOfShapeNamingWhereItIs(String declarations,
      String path) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    document.set("declarations", JSON.readTree(declarations));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + path + ".", error.getMessage());
  }
}
