package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.ProcessStart.Kind;

class DocumentStartsTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode document(String nodes, String declarations)
      throws JsonProcessingException {
    return JSON.readTree("{\"graph\":{\"nodes\":[" + nodes
        + "],\"edges\":[]},\"declarations\":" + declarations + "}");
  }

  @Test
  void readsEachStartWithTheEventThatFiresIt() throws Exception {
    JsonNode document = document("""
        {"id":"hand","type":"start","data":{"label":" Pedido "}},
        {"id":"month","type":"start","data":{"label":"Todo mês",
          "eventDefinitions":[{"id":"def-month","type":"timer"}]}},
        {"id":"order","type":"start","data":{"label":"Chegou",
          "eventDefinitions":[{"id":"def-order","type":"message",
            "messageRef":"msg-1"}]}},
        {"id":"open","type":"start","data":{"label":"Abriu",
          "eventDefinitionRefs":["gone","def-open"]}},
        {"id":"review","type":"userTask","data":{"label":"Revisar"}}
        """, """
        {"eventDefinitions":[{"id":"def-open","type":"signal",
            "signalRef":"sig-1"}],
          "messages":[{"id":"msg-0","name":"outra"},
            {"id":"msg-1","name":"pedido-recebido"}],
          "signals":[{"id":"sig-1","name":"mercado-aberto"}]}
        """);

    assertEquals(
        List.of(ProcessStart.plain("hand", "Pedido"),
            new ProcessStart("month", "Todo mês", Kind.TIMER,
                Optional.of("def-month"), Optional.empty()),
            new ProcessStart("order", "Chegou", Kind.MESSAGE,
                Optional.of("def-order"), Optional.of("pedido-recebido")),
            new ProcessStart("open", "Abriu", Kind.SIGNAL,
                Optional.of("def-open"), Optional.of("mercado-aberto"))),
        DocumentStarts.of(document));
  }

  @Test
  void leavesOutTheStartOfASubProcess() throws Exception {
    JsonNode document = document("""
        {"id":"hand","type":"start","data":{}},
        {"id":"sub","type":"subProcess","data":{"process":{"nodes":[
          {"id":"inner","type":"start","data":{"label":"Dentro"}}]}}}
        """, "{}");

    assertEquals(List.of(ProcessStart.plain("hand", "")),
        DocumentStarts.of(document));
  }

  @Test
  void readsTheTriggerWrittenAsTextAsAStartWithoutAnEvent() throws Exception {
    JsonNode document = document("""
        {"id":"old","type":"start","data":{"label":"Início",
          "trigger":"schedule","schedule":"todo dia 1"}}
        """, "null");

    assertEquals(List.of(ProcessStart.plain("old", "Início")),
        DocumentStarts.of(document));
  }

  @Test
  void leavesOutTheStartOfAnUnknownEvent() throws Exception {
    JsonNode document = document("""
        {"id":"rule","type":"start","data":{
          "eventDefinitions":[{"id":"def-1","type":"conditional"}]}}
        """, "{}");

    assertEquals(List.of(), DocumentStarts.of(document));
  }

  @Test
  void readsTheMessageStartWithoutADeclaredName() throws Exception {
    JsonNode document = document("""
        {"id":"order","type":"start","data":{
          "eventDefinitions":[{"id":"def-1","type":"message",
            "messageRef":"msg-1"}]}}
        """, "{\"messages\":[{\"id\":\"msg-1\",\"name\":\" \"}]}");

    assertEquals(Optional.empty(),
        DocumentStarts.of(document).get(0).eventName());
  }

  @Test
  void readsNothingWithoutADocument() {
    assertEquals(List.of(), DocumentStarts.of(null));
  }
}
