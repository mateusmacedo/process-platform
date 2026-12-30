package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.processplatform.process.core.domain.model.SampleData;

/**
 * NOTE: o conjunto só é guardado se a simulação conseguir lê-lo; o que se
 * guarda é o Início, os dados e as respostas, sem outros campos do corpo.
 */
final class SampleSetReader {

  private SampleSetReader() {
  }

  static SampleData data(SampleSetRequest request) {
    SimulationReader.input(request.input());
    SimulationReader.start(request.start());
    int answers = SimulationReader.answers(request.answers()).size();
    return new SampleData(request.name(), content(request), answers);
  }

  private static String content(SampleSetRequest request) {
    ObjectNode content = JsonNodeFactory.instance.objectNode();
    if (isPresent(request.start())) {
      content.set("start", request.start());
    }
    content.set("input", isPresent(request.input())
        ? request.input()
        : JsonNodeFactory.instance.objectNode());
    content.set("answers", isPresent(request.answers())
        ? request.answers()
        : JsonNodeFactory.instance.arrayNode());
    return content.toString();
  }

  private static boolean isPresent(JsonNode node) {
    return node != null && !node.isNull();
  }
}
