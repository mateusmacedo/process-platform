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

/** O tempo e o término nos eventos do próprio fluxo. */
class GraphDocumentFlowEventTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"espera","type":"timer","position":{"x":0,"y":0},
         "data":{"label":"Aguardar",
          "eventDefinitions":[
           {"id":"tempo","type":"timer","timeDuration":"PT2H"}]}},
        {"id":"antiga","type":"timer","position":{"x":0,"y":80},
         "data":{"label":"Aguardar","timerMode":"duration",
          "duration":{"amount":2,"unit":"hours"}}},
        {"id":"evento","type":"wait-event","position":{"x":0,"y":160},
         "data":{"label":"Até a data",
          "eventDefinitions":[
           {"id":"data","type":"timer","timeDate":"2026-12-25T10:00Z"}]}},
        {"id":"marco","type":"throw-event","position":{"x":0,"y":240},
         "data":{"label":"Pedido separado","milestone":"Separação"}},
        {"id":"fim","type":"end","position":{"x":0,"y":320},
         "data":{"label":"Encerrar tudo","outcome":"cancelled",
          "eventDefinitions":[{"id":"tudo","type":"terminate"}]}}],
       "edges":[]}}
      """;

  private static JsonNode document() throws JsonProcessingException {
    return JSON.readTree(DOCUMENT);
  }

  private static List<EventDefinition> definitionsOf(Graph graph, String id) {
    return graph.node(id).orElseThrow().data().eventDefinitions();
  }

  @Test
  void readsTheTimeAndTheTerminationOfTheFlow() throws Exception {
    Graph graph = GraphDocument.read(document()).graph();

    assertEquals(
        List.of(EventDefinition.TimerDefinition.after("tempo", "PT2H")),
        definitionsOf(graph, "espera"));
    assertEquals(
        List.of(
            EventDefinition.TimerDefinition.at("data", "2026-12-25T10:00Z")),
        definitionsOf(graph, "evento"));
    assertEquals(List.of(EventDefinition.TerminateDefinition.of("tudo")),
        definitionsOf(graph, "fim"));
    assertEquals(List.of(), definitionsOf(graph, "antiga"));
    assertEquals(List.of(), definitionsOf(graph, "marco"));
  }

  @Test
  void writesTheSameDocumentBack() throws Exception {
    JsonNode original = document();
    GraphDocument read = GraphDocument.read(original);

    assertEquals(original, read.toJson(read.graph()));
  }

  @ParameterizedTest
  @CsvSource({"timeDuration, '\"PT1H\"'", "errorRef, '\"estoque\"'",
      "scope, '\"process\"'"})
  void refusesAMemberTheTerminationDoesNotHave(String member, String value)
      throws Exception {
    JsonNode document = document();
    ObjectNode definition = (ObjectNode) document
        .at("/graph/nodes/4/data/eventDefinitions/0");
    definition.set(member, JSON.readTree(value));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + "graph.nodes[4].data.eventDefinitions[0]." + member + ".",
        error.getMessage());
  }
}
