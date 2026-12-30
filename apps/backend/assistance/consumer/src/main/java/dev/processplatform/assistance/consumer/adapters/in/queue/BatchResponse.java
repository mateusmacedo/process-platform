package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** A resposta de falha parcial de um lote do SQS. */
final class BatchResponse {

  private BatchResponse() {
  }

  static ObjectNode of(ObjectMapper json, List<String> failed) {
    ObjectNode response = json.createObjectNode();
    ArrayNode failures = response.putArray("batchItemFailures");
    for (String messageId : failed) {
      failures.addObject().put("itemIdentifier", messageId);
    }
    return response;
  }
}
