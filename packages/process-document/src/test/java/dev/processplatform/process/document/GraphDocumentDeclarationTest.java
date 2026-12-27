package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.Node;

/**
 * As declarações do processo (estruturas de dados, erros e definições de
 * evento) e a definição de evento no nó, no formato que o editor grava.
 */
class GraphDocumentDeclarationTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[
         {"id":"falha","kind":"physical","collection":true,
          "structure":{"type":"object","properties":{
            "motivo":{"type":"string","title":"Motivo"},
            "quando":{"type":"string","format":"date"},
            "canal":{"type":"string","enum":["web","loja"]},
            "valor":{"type":"number","default":0},
            "urgente":{"type":"boolean"}},
           "required":["motivo"]},
          "documentation":[{"text":"Falha do pedido."},
           {"text":"<b>x</b>","textFormat":"text/html"}],
          "extensionElements":{"a":{"b":[1,"z",true,null]}}},
         {"id":"vazio","kind":"information","collection":false}],
        "errors":[
         {"id":"estoque","name":"SemEstoque","errorCode":"NO_STOCK",
          "structureRef":"falha"},
         {"id":"outro","name":"Outro"}],
        "eventDefinitions":[
         {"id":"geral","type":"error","errorRef":"estoque"}]},
       "graph":{"nodes":[
        {"id":"fim","type":"end","position":{"x":1,"y":2},
         "data":{"label":"Falhou",
          "eventDefinitions":[{"id":"d1","type":"error","errorRef":"outro"}],
          "eventDefinitionRefs":["geral"],
          "eventInputs":[{"definitionId":"d1","mappings":[
            {"id":"m1","key":"motivo","expression":"entrada.motivo"}]}]}},
        {"id":"borda","type":"exception","parentId":"t",
         "position":{"x":3,"y":4},
         "data":{"label":"Erro",
          "eventDefinitions":[{"id":"c1","type":"error"}],
          "eventOutputs":[{"definitionId":"c1","key":"falha"}]}}],
       "edges":[]}}
      """;

  @Test
  void readsTheDeclarationsOfTheProcess() throws Exception {
    Declarations declarations = GraphDocument
        .read(JSON.readTree(DOCUMENT)).graph().declarations();

    ItemDeclaration item = declarations.item("falha").orElseThrow();
    assertEquals(ItemDeclaration.Kind.PHYSICAL, item.kind());
    assertTrue(item.collection());
    assertEquals(List.of(
        ActivityField.of("motivo", "Motivo", ActivityField.Type.TEXT, true),
        ActivityField.of("quando", "", ActivityField.Type.DATE, false),
        ActivityField.choice("canal", "", false, List.of("web", "loja")),
        ActivityField.of("valor", "", ActivityField.Type.NUMBER, false),
        ActivityField.of("urgente", "", ActivityField.Type.BOOLEAN, false)),
        item.properties());
    assertEquals(new Documentation("Falha do pedido.", "text/plain"),
        item.documentation().get(0));
    assertEquals("text/html", item.documentation().get(1).textFormat());
    assertEquals(Map.of("b", Arrays.asList(1, "z", true, null)),
        item.extensionElements().get("a"));
    assertEquals(List.of(),
        declarations.item("vazio").orElseThrow().properties());
    assertEquals(new ErrorDeclaration("estoque", "SemEstoque", "NO_STOCK",
        "falha", List.of(), Map.of()),
        declarations.error("estoque").orElseThrow());
    assertEquals(EventDefinition.ErrorDefinition.of("geral", "estoque"),
        declarations.eventDefinition("geral").orElseThrow());
  }

  @Test
  void theItemThatSaysNothingIsOneOfInformationAndNotACollection()
      throws Exception {
    ItemDeclaration item = GraphDocument.read(JSON.readTree("""
        {"version":2,"lanes":[],
         "declarations":{"itemDefinitions":[{"id":"calado"}]},
         "graph":{"nodes":[],"edges":[]}}
        """)).graph().declarations().item("calado").orElseThrow();

    assertEquals(ItemDeclaration.Kind.INFORMATION, item.kind());
    assertFalse(item.collection());
  }

  @Test
  void readsTheEventDefinitionsAndTheDataOfTheNodes() throws Exception {
    Graph graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Node end = graph.node("fim").orElseThrow();
    assertEquals(List.of(EventDefinition.ErrorDefinition.of("d1", "outro")),
        end.data().eventDefinitions());
    assertEquals(List.of("geral"), end.data().eventDefinitionRefs());
    assertEquals(
        List.of(new EventInput("d1",
            List.of(new DataMapping("m1", "motivo", "entrada.motivo")))),
        end.data().eventInputs());
    Node boundary = graph.node("borda").orElseThrow();
    assertEquals(List.of(EventDefinition.ErrorDefinition.of("c1", null)),
        boundary.data().eventDefinitions());
    assertEquals(List.of(new EventOutput("c1", "falha")),
        boundary.data().eventOutputs());
  }

  @Test
  void writesTheSameDeclarationsBackWithoutLosingAnything() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    ObjectNode written = document.toJson(document.graph());

    assertEquals(original, written);
  }

  @Test
  void writesTheChangedDeclarations() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations changed = new Declarations(
        List.of(new ItemDeclaration("falha",
            ItemDeclaration.Kind.INFORMATION, false,
            new ItemDeclaration.Structure(List.of(ActivityField.of("canal",
                "Canal", ActivityField.Type.TEXT, false))),
            List.of(), Map.of())),
        List.of(new ErrorDeclaration("estoque", "SemEstoque", null, null,
            List.of(), Map.of())),
        List.of());

    JsonNode written = document
        .toJson(document.graph().withDeclarations(changed))
        .get("declarations");

    JsonNode item = written.at("/itemDefinitions/0");
    assertFalse(item.has("documentation"));
    assertFalse(item.has("extensionElements"));
    assertFalse(item.at("/structure").has("required"));
    assertEquals(JSON.readTree("{\"type\":\"string\",\"title\":\"Canal\"}"),
        item.at("/structure/properties/canal"));
    assertFalse(written.at("/errors/0").has("errorCode"));
    assertEquals(0, written.get("eventDefinitions").size());
  }

  @Test
  void removesTheDeclarationsOfAProcessThatDeclaresNothing()
      throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));

    ObjectNode written = document
        .toJson(document.graph().withDeclarations(Declarations.empty()));

    assertFalse(written.has("declarations"));
  }

  static Stream<Arguments> declarationsOutOfShape() {
    return Stream.of(
        Arguments.of("{\"other\":1}", "declarations.other"),
        Arguments.of("{\"typeLanguage\":\"xsd\"}",
            "declarations.typeLanguage"),
        Arguments.of("{\"itemDefinitions\":[{\"id\":\"a\",\"kind\":\"x\"}]}",
            "declarations.itemDefinitions[0].kind"),
        structureOutOfShape("{\"type\":\"array\"}", "type"),
        structureOutOfShape(
            "{\"type\":\"object\",\"additionalProperties\":true}",
            "additionalProperties"),
        structureOutOfShape("{\"type\":\"object\",\"required\":[\"a\"]}",
            "required"),
        structureOutOfShape(
            "{\"type\":\"object\",\"properties\":{\"a\":"
                + "{\"type\":\"integer\"}}}",
            "properties.a"),
        structureOutOfShape(
            "{\"type\":\"object\",\"properties\":{\"a\":"
                + "{\"type\":\"string\",\"enum\":[]}}}",
            "properties.a"),
        structureOutOfShape(
            "{\"type\":\"object\",\"properties\":{\"a\":"
                + "{\"type\":\"number\",\"format\":\"date\"}}}",
            "properties.a"),
        Arguments.of("{\"errors\":[{\"id\":\"a\"}]}",
            "declarations.errors[0].name"),
        Arguments.of("{\"eventDefinitions\":[{\"id\":\"a\",\"type\":\"x\"}]}",
            "declarations.eventDefinitions[0].type"));
  }

  private static Arguments structureOutOfShape(String schema, String member) {
    return Arguments.of(
        "{\"itemDefinitions\":[{\"id\":\"a\",\"structure\":" + schema + "}]}",
        "declarations.itemDefinitions[0].structure." + member);
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("declarationsOutOfShape")
  void refusesDeclarationsOutOfShapeNamingWhereTheyAre(String declarations,
      String path) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    document.set("declarations", JSON.readTree(declarations));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + path + ".", error.getMessage());
  }
}
