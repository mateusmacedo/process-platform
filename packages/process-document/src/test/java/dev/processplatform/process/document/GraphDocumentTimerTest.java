package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

class GraphDocumentTimerTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[
         {"id":"prazo","type":"timer","timeDuration":"P2D"}]},
       "graph":{"nodes":[
        {"id":"borda","type":"exception","parentId":"t",
         "position":{"x":3,"y":4},
         "data":{"label":"Prazo",
          "eventDefinitions":[
           {"id":"data","type":"timer","timeDate":"2026-12-25T10:00Z"},
           {"id":"ciclo","type":"timer","timeCycle":"R3/PT10M"},
           {"id":"calculada","type":"timer",
            "timeCycle":"etapas.contrato.repeticao"},
           {"id":"vazia","type":"timer"}],
          "eventDefinitionRefs":["prazo"]}}],
       "edges":[]}}
      """;

  private static JsonNode document() throws JsonProcessingException {
    return JSON.readTree(DOCUMENT);
  }

  @Test
  void readsEachTimeAsItIsWritten() throws Exception {
    Graph graph = GraphDocument.read(document()).graph();

    assertEquals(
        List.of(
            EventDefinition.TimerDefinition.at("data", "2026-12-25T10:00Z"),
            EventDefinition.TimerDefinition.every("ciclo", "R3/PT10M"),
            EventDefinition.TimerDefinition.every("calculada",
                "etapas.contrato.repeticao"),
            EventDefinition.TimerDefinition.after("vazia", null)),
        graph.node("borda").orElseThrow().data().eventDefinitions());
    assertEquals(EventDefinition.TimerDefinition.after("prazo", "P2D"),
        graph.declarations().eventDefinition("prazo").orElseThrow());
  }

  @Test
  void writesTheSameTimesBack() throws Exception {
    JsonNode original = document();
    GraphDocument read = GraphDocument.read(original);

    assertEquals(original, read.toJson(read.graph()));
  }

  @Test
  void keepsTheZoneOfTheTime() throws Exception {
    JsonNode original = document();
    ((ObjectNode) original.at("/declarations/eventDefinitions/0"))
        .put("timeZone", "America/Sao_Paulo");
    GraphDocument read = GraphDocument.read(original);

    assertEquals(
        EventDefinition.TimerDefinition.after("prazo", "P2D")
            .in("America/Sao_Paulo"),
        read.graph().declarations().eventDefinition("prazo").orElseThrow());
    assertEquals(original, read.toJson(read.graph()));
  }

  @Test
  void writesNoMemberForATimeTheDefinitionDoesNotHave() throws Exception {
    GraphDocument read = GraphDocument.read(document());
    Graph graph = read.graph();
    Node changed = graph.node("borda").orElseThrow().with(
        NodeField.EVENT_DEFINITIONS,
        List.of(EventDefinition.TimerDefinition.after("data", "PT1H")));

    JsonNode written = read
        .toJson(Graph.of(List.of(changed), List.of())
            .withDeclarations(graph.declarations()))
        .at("/graph/nodes/0/data/eventDefinitions/0");

    assertEquals(JSON.readTree("""
        {"id":"data","type":"timer","timeDuration":"PT1H"}
        """), written);
  }

  @ParameterizedTest
  @CsvSource({"timeDate, 5", "timeDuration, true", "timeCycle, []",
      "timeZone, -3", "timeOffset, '\"-03:00\"'"})
  void refusesATimeOutOfShapeNamingWhereItIs(String member, String value)
      throws Exception {
    JsonNode document = document();
    ObjectNode definition = (ObjectNode) document
        .at("/declarations/eventDefinitions/0");
    definition.set(member, JSON.readTree(value));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + "declarations.eventDefinitions[0]." + member + ".",
        error.getMessage());
  }
}
