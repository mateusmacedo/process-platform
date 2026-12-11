package dev.playground.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MessageBodyTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void readsTheOptionalAndTheAbsentFieldsOfTheBody() {
    ObjectNode node = JSON.createObjectNode().put("note", "ok").putNull("gone");
    MessageBody body = new MessageBody(node);

    assertEquals(Optional.of("ok"), body.optionalText("note"));
    assertEquals(Optional.empty(), body.optionalText("gone"));
    assertEquals(Optional.empty(), body.optionalText("missing"));
    assertEquals(List.of(), body.texts("missing"));
    assertEquals(Map.of(), body.values("missing"));
  }

  @Test
  void refusesTheBlankTextAndTheFieldOfAnotherType() {
    ObjectNode node = JSON.createObjectNode().put("blank", " ")
        .put("number", 2).put("text", "x");
    MessageBody body = new MessageBody(node);

    assertThrows(MalformedMessage.class, () -> body.text("blank"));
    assertThrows(MalformedMessage.class, () -> body.optionalText("number"));
    assertThrows(MalformedMessage.class, () -> body.integer("text"));
  }
}
