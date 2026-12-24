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
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.NodeKind;

class GraphDocumentEscalationTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[
         {"id":"geral","type":"escalation","escalationRef":"atraso"}],
        "escalations":[
         {"id":"atraso","name":"Atraso","escalationCode":"LATE",
          "documentation":[{"text":"Prazo vencido."}],
          "extensionElements":{"a":1}},
         {"id":"limite","name":"Limite","structureRef":"aviso"}]},
       "graph":{"nodes":[
        {"id":"aviso","type":"throw-event","position":{"x":1,"y":2},
         "data":{"label":"Avisar",
          "eventDefinitions":[{"id":"d1","type":"escalation"}],
          "eventDefinitionRefs":["geral"]}}],
       "edges":[]}}
      """;

  @Test
  void readsTheEscalationsAndTheirDefinitions() throws Exception {
    var graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Declarations declarations = graph.declarations();
    EscalationDeclaration late = declarations.escalation("atraso")
        .orElseThrow();
    assertEquals("LATE", late.escalationCode());
    assertEquals("aviso",
        declarations.escalation("limite").orElseThrow().structureRef());
    assertEquals(NodeKind.THROW_EVENT, graph.nodes().get(0).kind());
    assertEquals(
        List.of(EventDefinition.EscalationDefinition.of("d1", null)),
        graph.nodes().get(0).data().eventDefinitions());
  }

  @Test
  void writesTheSameEscalationsBack() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesNoEscalationsMemberForAProcessWithoutThem() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(EventDefinition.EscalationDefinition.of("geral", null)));
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get("declarations")).remove("escalations");

    GraphDocument without = GraphDocument.read(source);
    JsonNode written = without
        .toJson(without.graph().withDeclarations(declarations));

    assertFalse(written.get("declarations").has("escalations"));
    assertEquals(0, document
        .toJson(document.graph().withDeclarations(declarations))
        .at("/declarations/escalations").size());
  }

  @Test
  void keepsAnEscalationWithoutExtras() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(), List.of(new EscalationDeclaration("atraso", "Atraso", null,
            null, List.of(), Map.of())));

    JsonNode written = document
        .toJson(document.graph().withDeclarations(declarations))
        .at("/declarations/escalations/0");

    assertEquals(JSON.readTree("{\"id\":\"atraso\",\"name\":\"Atraso\"}"),
        written);
  }
}
