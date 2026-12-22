package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.core.application.service.Handling;
import io.smallrye.mutiny.Uni;

class CommandsHandlerTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<InboxMessage> applied = new ArrayList<>();

  private CommandsHandler handlerAnswering(Uni<Handling> answer) {
    return new CommandsHandler(JSON, message -> {
      applied.add(message);
      return answer;
    });
  }

  private static ObjectNode event(String type, String eventId) {
    ObjectNode event = JSON.createObjectNode();
    event.put("version", "0");
    event.put("detail-type", type);
    event.put("source", "dev.processplatform.run");
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("type", type);
    detail.put("workspaceId", "w-legal");
    detail.put("correlationId", "correlation-1");
    detail.putObject("body").put("runId", "run-1").put("cardId", "card-7")
        .put("milestone", "Aprovado");
    return event;
  }

  private static ObjectNode batch(String... bodies) {
    ObjectNode batch = JSON.createObjectNode();
    ArrayNode records = batch.putArray("Records");
    for (int index = 0; index < bodies.length; index++) {
      records.addObject().put("messageId", "msg-" + index)
          .put("body", bodies[index]);
    }
    return batch;
  }

  private static JsonNode handled(CommandsHandler handler, ObjectNode batch)
      throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        batch.toString().getBytes(StandardCharsets.UTF_8)), output, null);
    return JSON.readTree(output.toString(StandardCharsets.UTF_8));
  }

  private static List<String> failures(JsonNode response) {
    List<String> ids = new ArrayList<>();
    for (JsonNode failure : response.path("batchItemFailures")) {
      ids.add(failure.path("itemIdentifier").asText());
    }
    return ids;
  }

  @Test
  void appliesEachMessageWithTheEnvelopeOfTheBusEvent() throws IOException {
    CommandsHandler handler = handlerAnswering(
        Uni.createFrom().item(new Handling(Handling.Kind.APPLIED, "moved")));

    JsonNode response = handled(handler,
        batch(event("card.milestone-requested.v1", "evt-1").toString()));

    assertEquals(List.of(), failures(response));
    InboxMessage message = applied.get(0);
    assertEquals("msg-0", message.messageId());
    assertEquals("card.milestone-requested.v1", message.type());
    assertEquals("evt-1", message.eventId());
    assertEquals("w-legal", message.workspaceId());
    assertEquals("correlation-1", message.correlationId());
    assertEquals("Aprovado", message.text("milestone"));
    assertEquals("", message.text("reason"));
  }

  @Test
  void answersOnlyTheMessagesThatFailed() throws IOException {
    CommandsHandler handler = new CommandsHandler(JSON,
        message -> "evt-2".equals(message.eventId())
            ? Uni.createFrom().failure(new IllegalStateException("tabela"))
            : Uni.createFrom().item(
                new Handling(Handling.Kind.REFUSED, "column_locked")));

    JsonNode response = handled(handler,
        batch(event("run.closed.v1", "evt-1").toString(),
            event("run.closed.v1", "evt-2").toString()));

    assertEquals(List.of("msg-1"), failures(response));
  }

  @Test
  void failsTheMessageThatDoesNotCarryTheBusEvent() throws IOException {
    ObjectNode withoutBody = event("run.closed.v1", "evt-3");
    ((ObjectNode) withoutBody.path("detail")).put("body", "texto");
    ObjectNode withoutType = event("run.closed.v1", "evt-4");
    withoutType.remove("detail-type");
    CommandsHandler handler = handlerAnswering(
        Uni.createFrom().item(new Handling(Handling.Kind.APPLIED, "moved")));

    JsonNode response = handled(handler, batch("{", withoutBody.toString(),
        withoutType.toString(), ""));

    assertEquals(List.of("msg-0", "msg-1", "msg-2", "msg-3"),
        failures(response));
    assertEquals(List.of(), applied);
  }

  @Test
  void answersAnEmptyBatch() throws IOException {
    JsonNode response = handled(handlerAnswering(Uni.createFrom().nullItem()),
        batch());

    assertEquals(List.of(), failures(response));
  }
}
