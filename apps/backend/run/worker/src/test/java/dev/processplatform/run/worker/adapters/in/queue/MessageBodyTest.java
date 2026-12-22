package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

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
  void readsAListValueWithItsTextsAndNumbers() {
    ObjectNode node = JSON.createObjectNode();
    node.putObject("values").putArray("itens").add("a").add(2);

    assertEquals(Map.of("itens", List.of("a", 2.0)),
        new MessageBody(node).values("values"));
  }

  @Test
  void refusesAListWithAMarkOrAnotherList() {
    ObjectNode marks = JSON.createObjectNode();
    marks.putObject("values").putArray("itens").add(true);
    ObjectNode nested = JSON.createObjectNode();
    nested.putObject("values").putArray("itens").addArray().add("a");

    assertThrows(MalformedMessage.class,
        () -> new MessageBody(marks).values("values"));
    assertThrows(MalformedMessage.class,
        () -> new MessageBody(nested).values("values"));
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
