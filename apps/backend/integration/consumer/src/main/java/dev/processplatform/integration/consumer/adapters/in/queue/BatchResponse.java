package dev.processplatform.integration.consumer.adapters.in.queue;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * A resposta do lote do SQS com {@code ReportBatchItemFailures}: lista só as
 * mensagens que falharam, e o SQS entrega de novo a partir delas.
 */
final class BatchResponse {

  private BatchResponse() {
  }

  static ObjectNode of(ObjectMapper json, List<String> failedMessageIds) {
    ObjectNode response = json.createObjectNode();
    ArrayNode failures = response.putArray("batchItemFailures");
    for (String messageId : failedMessageIds) {
      failures.addObject().put("itemIdentifier", messageId);
    }
    return response;
  }
}
