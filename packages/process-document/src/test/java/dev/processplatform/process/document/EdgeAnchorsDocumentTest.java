package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O lugar da borda em que a pessoa prende cada ponta da ligação
 * ({@code data.anchors}): apresentação que o serviço guarda sem ler.
 */
class EdgeAnchorsDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String BOTH_ENDS = """
      ,"data":{"label":"Pedido recebido","anchors":{
       "source":{"side":"right","at":0.5},
       "target":{"side":"left","at":0.25}}}""";

  private static final String ONE_END = """
      ,"data":{"anchors":{"target":{"side":"top","at":0.25}}}""";

  private static final String ONLY_THE_NAME = """
      ,"data":{"label":"Pedido recebido"}""";

  /** Início, Valor alto? e um subprocesso, com a mesma ligação nos dois. */
  private static JsonNode documentWith(String data) throws Exception {
    String flow = """
        {"id":"%s","source":"%s","target":"%s","sourceHandle":"out",
         "targetHandle":"in"%s}""";
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
         {"id":"s","type":"start","position":{"x":0,"y":0},
          "data":{"label":"Início"}},
         {"id":"p","type":"subprocess","position":{"x":300,"y":0},
          "data":{"label":"Conferir","process":{"nodes":[
           {"id":"is","type":"start","position":{"x":0,"y":0},
            "data":{"label":"Começo"}},
           {"id":"ie","type":"end","position":{"x":300,"y":0},
            "data":{"label":"Fim"}}],
           "edges":[%s]}}}],
         "edges":[%s]}}""".formatted(
        flow.formatted("inner", "is", "ie", data),
        flow.formatted("outer", "s", "p", data)));
  }

  private static ObjectNode rewritten(JsonNode json) {
    GraphDocument document = GraphDocument.read(json);
    return document.toJson(document.graph());
  }

  @Test
  void keepsThePlaceOfEachEndInTheRoundTrip() throws Exception {
    JsonNode original = documentWith(BOTH_ENDS);

    ObjectNode written = rewritten(original);

    assertEquals(original, written);
    assertEquals(original, rewritten(written));
  }

  @Test
  void keepsThePlaceOfASingleEndOfAFlowWithoutAName() throws Exception {
    JsonNode original = documentWith(ONE_END);

    assertEquals(original, rewritten(original));
  }

  @Test
  void keepsThePlacesWhenTheFlowIsRenamed() throws Exception {
    JsonNode original = documentWith(BOTH_ENDS);
    GraphDocument document = GraphDocument.read(original);
    Edge flow = document.graph().edges().get(0);
    Edge renamed = new Edge(flow.id(), flow.source(), flow.sourcePort(),
        flow.target(), flow.targetPort(), "Pedido conferido");

    ObjectNode written = document.toJson(Graph.of(document.graph().nodes(),
        List.of(renamed)));

    JsonNode data = written.at("/graph/edges/0/data");
    assertEquals("Pedido conferido", data.get("label").textValue());
    assertEquals(original.at("/graph/edges/0/data/anchors"),
        data.get("anchors"));
  }

  @Test
  void readsTheSameGraphWithAndWithoutThePlaces() throws Exception {
    Graph anchored = GraphDocument.read(documentWith(BOTH_ENDS)).graph();
    Graph plain = GraphDocument.read(documentWith(ONLY_THE_NAME)).graph();

    assertEquals(plain, anchored);
  }

  @Test
  void doesNotInventPlacesForAFlowThatHasNone() throws Exception {
    JsonNode original = documentWith("");

    ObjectNode written = rewritten(original);

    assertEquals(original, written);
    assertFalse(written.at("/graph/edges/0").has("data"));
  }
}
