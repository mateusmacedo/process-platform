package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O que toda definição de evento herda do {@code BaseElement}, a documentação
 * e as extensões: na contida num bloco e na reutilizável, em cada tipo.
 */
class GraphDocumentEventDefinitionTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String REUSABLE = "/declarations/eventDefinitions/0";
  private static final String CONTAINED = "/graph/nodes/0/data/eventDefinitions/0";

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[
         {"id":"geral","type":"%1$s",
          "documentation":[{"text":"Vale para o processo inteiro."}],
          "extensionElements":{"origem":{"lista":[1,"z",true]}}}]},
       "graph":{"nodes":[
        {"id":"borda","type":"exception","parentId":"t",
         "position":{"x":3,"y":4},
         "data":{"label":"Captura",
          "eventDefinitions":[
           {"id":"d1","type":"%1$s",
            "documentation":[{"text":"Só neste bloco."},
             {"text":"<b>x</b>","textFormat":"text/html"}],
            "extensionElements":{"cor":"azul"}}],
          "eventDefinitionRefs":["geral"]}}],
       "edges":[]}}
      """;

  private static JsonNode documentWith(EventDefinition.Type type)
      throws JsonProcessingException {
    return JSON.readTree(DOCUMENT.formatted(type.value()));
  }

  @ParameterizedTest
  @EnumSource
  void readsTheDocumentationAndTheExtensionsOfTheContainedDefinition(
      EventDefinition.Type type) throws Exception {
    Graph graph = GraphDocument.read(documentWith(type)).graph();

    EventDefinition contained = graph.node("borda").orElseThrow().data()
        .eventDefinitions().get(0);
    assertEquals(type, contained.type());
    assertEquals(
        List.of(new Documentation("Só neste bloco.", "text/plain"),
            new Documentation("<b>x</b>", "text/html")),
        contained.documentation());
    assertEquals(Map.of("cor", "azul"), contained.extensionElements());
  }

  @ParameterizedTest
  @EnumSource
  void readsTheDocumentationAndTheExtensionsOfTheReusableDefinition(
      EventDefinition.Type type) throws Exception {
    Graph graph = GraphDocument.read(documentWith(type)).graph();

    EventDefinition reusable = graph.declarations().eventDefinition("geral")
        .orElseThrow();
    assertEquals(type, reusable.type());
    assertEquals(
        List.of(
            new Documentation("Vale para o processo inteiro.", "text/plain")),
        reusable.documentation());
    assertEquals(Map.of("origem", Map.of("lista", List.of(1, "z", true))),
        reusable.extensionElements());
  }

  @ParameterizedTest
  @EnumSource
  void writesTheSameDefinitionsBack(EventDefinition.Type type)
      throws Exception {
    JsonNode original = documentWith(type);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  /** NOTE: sem o documento de origem, o que sai só pode vir do modelo. */
  @ParameterizedTest
  @EnumSource
  void writesTheDocumentationAndTheExtensionsInANewDocument(
      EventDefinition.Type type) throws Exception {
    JsonNode original = documentWith(type);

    ObjectNode written = GraphDocument
        .newDocument(GraphDocument.read(original).graph());

    assertEquals(original.at(REUSABLE), written.at(REUSABLE));
    assertEquals(original.at(CONTAINED), written.at(CONTAINED));
  }
}
