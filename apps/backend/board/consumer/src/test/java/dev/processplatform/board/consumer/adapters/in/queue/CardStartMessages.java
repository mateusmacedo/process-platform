package dev.processplatform.board.consumer.adapters.in.queue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O {@code card.start-requested.v1} como o barramento o entrega: a ocorrência
 * "1" do Início por mensagem do vínculo "purchases", no quadro "b-1".
 */
final class CardStartMessages {

  static final String TITLE = "Compras: Pedido chegou";
  static final String SECRET = "valor-que-ninguem-ve";
  static final String OCCURRENCE = "b-1/purchases/order/1";

  private static final ObjectMapper JSON = new ObjectMapper();

  private CardStartMessages() {
  }

  /** O evento do barramento, com o envelope no {@code detail}. */
  static ObjectNode event(String eventId) {
    ObjectNode event = JSON.createObjectNode();
    event.put("detail-type", InboxCommands.CARD_START_REQUESTED);
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("type", InboxCommands.CARD_START_REQUESTED);
    detail.put("workspaceId", "w-legal").put("aggregateId", "run-1");
    detail.put("aggregateVersion", 1).put("actor", "system");
    detail.put("correlationId", "correlation-1");
    detail.put("causationId", OCCURRENCE).put("origin", "run");
    detail.put("occurredAt", "2026-12-26T14:05:31Z");
    detail.set("body", body());
    detail.put("chainDepth", 1);
    return event;
  }

  static ObjectNode body() {
    ObjectNode body = JSON.createObjectNode();
    body.put("occurrenceId", OCCURRENCE).put("runId", "run-1");
    body.put("boardId", "b-1").put("bindingKey", "purchases");
    body.put("bindingVersion", 2).put("processId", "proc-contratos");
    body.put("processVersion", 5).put("title", TITLE);
    ObjectNode start = body.putObject("start");
    start.put("nodeId", "order").put("kind", "message");
    start.put("definitionId", "def-order");
    ObjectNode values = start.putObject("values");
    values.put("cliente", SECRET).put("total", 1890.5).put("urgente", true);
    values.putNull("cupom").putArray("itens").addObject()
        .put("quantidade", 3);
    return body;
  }

  static ObjectNode bodyOf(ObjectNode event) {
    return (ObjectNode) event.path("detail").path("body");
  }
}
