package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;

class GraphDocumentSignalTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[
         {"id":"geral","type":"signal","signalRef":"parada"}],
        "signals":[
         {"id":"parada","name":"parada.geral",
          "documentation":[{"text":"Para tudo."}],
          "extensionElements":{"a":1}},
         {"id":"fechado","name":"lote.fechado","structureRef":"aviso"}]},
       "graph":{"nodes":[
        {"id":"aviso","type":"throw-event","position":{"x":1,"y":2},
         "data":{"label":"Avisar",
          "eventDefinitions":[{"id":"d1","type":"signal"}],
          "eventDefinitionRefs":["geral"]}}],
       "edges":[]}}
      """;

  @Test
  void readsTheSignalsAndTheirDefinitions() throws Exception {
    var graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Declarations declarations = graph.declarations();
    assertEquals("parada.geral",
        declarations.signal("parada").orElseThrow().name());
    assertEquals("aviso",
        declarations.signal("fechado").orElseThrow().structureRef());
    assertEquals(List.of(EventDefinition.SignalDefinition.of("d1", null)),
        graph.nodes().get(0).data().eventDefinitions());
  }

  @Test
  void writesTheSameSignalsBack() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesNoSignalsMemberForAProcessWithoutThem() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get("declarations")).remove("signals");
    GraphDocument without = GraphDocument.read(source);
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(EventDefinition.SignalDefinition.of("geral", null)));

    JsonNode written = without
        .toJson(without.graph().withDeclarations(declarations));

    assertFalse(written.get("declarations").has("signals"));
  }

  @Test
  void keepsASignalWithoutExtras() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(), List.of(), List.of(new SignalDeclaration("parada",
            "parada.geral", null, List.of(), Map.of())));

    JsonNode written = document
        .toJson(document.graph().withDeclarations(declarations))
        .at("/declarations/signals/0");

    assertEquals(
        JSON.readTree("{\"id\":\"parada\",\"name\":\"parada.geral\"}"),
        written);
  }
}
