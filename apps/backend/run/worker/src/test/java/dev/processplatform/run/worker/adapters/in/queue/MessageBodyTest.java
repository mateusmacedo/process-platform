package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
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
  void readsTheRowsOfAGroupByTheIdOfTheSubfield()
      throws JsonProcessingException {
    JsonNode node = JSON.readTree("{\"values\":{\"socios\":["
        + "{\"nome\":\"Ana\",\"cota\":60.5,\"assina\":true},"
        + "{\"nome\":\"Beto\"}]}}");

    assertEquals(Map.of("socios",
        List.of(Map.of("nome", "Ana", "cota", 60.5, "assina", true),
            Map.of("nome", "Beto"))),
        new MessageBody(node).values("values"));
  }

  @Test
  void refusesARowWithAnotherShape() throws JsonProcessingException {
    for (String rows : List.of("[{\"nome\":\"Ana\"},\"Beto\"]",
        "[\"Beto\",{\"nome\":\"Ana\"}]", "[{\"nomes\":[\"Ana\"]}]",
        "[{\"nome\":null}]", "{\"nome\":\"Ana\"}")) {
      MessageBody body = new MessageBody(
          JSON.readTree("{\"values\":{\"socios\":" + rows + "}}"));

      assertThrows(MalformedMessage.class, () -> body.values("values"));
    }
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

  @Test
  void readsTheReferenceOfAFile() throws JsonProcessingException {
    JsonNode node = JSON.readTree("{\"values\":{\"contrato\":{"
        + "\"fileId\":\"f-1\",\"taskId\":\"t-1\",\"name\":\"contrato.pdf\","
        + "\"mediaType\":\"application/pdf\",\"size\":1500}}}");

    assertEquals(Map.of("contrato",
        Map.of("fileId", "f-1", "taskId", "t-1", "name", "contrato.pdf",
            "mediaType", "application/pdf", "size", 1500)),
        new MessageBody(node).values("values"));
  }
}
