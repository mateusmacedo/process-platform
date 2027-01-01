package dev.processplatform.inference.langchain4j;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import dev.langchain4j.http.client.sse.HttpStreamingEvent;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import java.util.Set;

/** O que uma transmissão da Responses API já mostrou, até falhar. */
final class StreamWatch {

  private static final Set<String> FAILURES = Set.of("response.failed",
      "response.error", "error");

  private static final Set<String> BEFORE_OUTPUT = Set.of("response.created",
      "response.queued", "response.in_progress");

  private boolean generated;

  /**
   * @throws StreamFailure
   *           quando o evento é de falha
   */
  void check(HttpStreamingEvent event) {
    if (!(event instanceof ServerSentEvent sent)) {
      return;
    }
    String type = typeOf(sent);
    if (FAILURES.contains(type)) {
      JsonNode failure = Json.tree(sent.data())
          .orElseGet(MissingNode::getInstance);
      throw new StreamFailure(FailureReason.of(failure),
          generated || hasOutput(failure.path("response")));
    }
    generated = generated || !BEFORE_OUTPUT.contains(type);
  }

  private static String typeOf(ServerSentEvent sent) {
    if (sent.event() != null && !sent.event().isBlank()) {
      return sent.event();
    }
    return Json.tree(sent.data())
        .map(data -> data.path("type").asText())
        .orElse("");
  }

  // WHY: consumo sem total legível conta como gerado, para a reserva ficar.
  private static boolean hasOutput(JsonNode response) {
    JsonNode usage = response.path("usage");
    boolean consumed = usage.isObject()
        && usage.path("total_tokens").asLong(1) != 0;
    return consumed || !response.path("output").isEmpty();
  }
}
