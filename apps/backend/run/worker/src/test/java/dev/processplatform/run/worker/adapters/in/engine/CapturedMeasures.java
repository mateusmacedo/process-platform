package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.worker.CapturedLog;

/** As linhas de medida que o workflow escreve durante o teste. */
final class CapturedMeasures implements AutoCloseable {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final CapturedLog log = CapturedLog.of(MetricLines.CATEGORY);

  /** O motivo de cada descarte da medida dada, na ordem. */
  List<String> reasonsOf(String metric) {
    return linesOf(metric).stream().map(line -> line.path("reason").asText())
        .toList();
  }

  List<JsonNode> linesOf(String metric) {
    return log.messages().stream().map(CapturedMeasures::parsed)
        .filter(line -> line.has(metric)).toList();
  }

  /** O texto de cada linha de medida, na ordem. */
  List<String> lines() {
    return log.messages();
  }

  private static JsonNode parsed(String line) {
    try {
      return JSON.readTree(line);
    } catch (JsonProcessingException malformed) {
      throw new AssertionError("medida que não é JSON: " + line, malformed);
    }
  }

  @Override
  public void close() {
    log.close();
  }
}
