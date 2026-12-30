package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.HashMap;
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
  void readsTheListOfObjectsAndTheInstant() throws JsonProcessingException {
    MessageBody body = new MessageBody(JSON.readTree("{\"candidates\":["
        + "{\"id\":\"p-ana\"},{\"id\":\"p-bia\"}],"
        + "\"dueAt\":\"2026-12-28T12:00:00Z\"}"));

    assertEquals(List.of("p-ana", "p-bia"), body.objects("candidates")
        .stream().map(item -> item.text("id")).toList());
    assertEquals(Optional.of(Instant.parse("2026-12-28T12:00:00Z")),
        body.optionalInstant("dueAt"));
    assertEquals(Optional.empty(), body.optionalInstant("missing"));
  }

  @Test
  void refusesAListWithoutObjectsAndATextThatIsNotAnInstant()
      throws JsonProcessingException {
    MessageBody body = new MessageBody(JSON.readTree(
        "{\"candidates\":[\"p-ana\"],\"dueAt\":\"amanhã\"}"));

    assertThrows(MalformedMessage.class, () -> body.objects("candidates"));
    assertThrows(MalformedMessage.class, () -> body.objects("missing"));
    assertThrows(MalformedMessage.class, () -> body.optionalInstant("dueAt"));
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
        "[\"Beto\",{\"nome\":\"Ana\"}]", "[{\"nomes\":[true]}]",
        "[{\"nomes\":[[\"Ana\"]]}]", "[{\"nome\":{\"first\":\"Ana\"}}]",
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

    MessageBody withAMark = new MessageBody(marks);
    assertThrows(MalformedMessage.class, () -> withAMark.values("values"));
    MessageBody withAList = new MessageBody(nested);
    assertThrows(MalformedMessage.class, () -> withAList.values("values"));
  }

  @Test
  void readsTheLoadOfAnEventWithObjectsAndListsAtAnyLevel()
      throws JsonProcessingException {
    MessageBody body = new MessageBody(JSON.readTree("{\"values\":{"
        + "\"cliente\":{\"nome\":\"Ana\",\"endereco\":{\"numero\":7}},"
        + "\"itens\":[{\"sku\":\"a\",\"tags\":[\"x\",true]}],"
        + "\"ok\":false}}"));

    assertEquals(Map.of("cliente",
        Map.of("nome", "Ana", "endereco", Map.of("numero", 7.0)), "itens",
        List.of(Map.of("sku", "a", "tags", List.of("x", true))), "ok",
        false), body.payload("values"));
  }

  @Test
  void keepsTheEmptyFieldOfTheLoadAndAcceptsTheMissingLoad()
      throws JsonProcessingException {
    MessageBody body = new MessageBody(
        JSON.readTree("{\"values\":{\"nota\":null},\"text\":\"x\"}"));

    Map<String, Object> empty = new HashMap<>();
    empty.put("nota", null);
    assertEquals(empty, body.payload("values"));
    assertEquals(Map.of(), body.payload("missing"));
    assertThrows(MalformedMessage.class, () -> body.payload("text"));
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

  @Test
  void readsTheListAndTheFileOfACellWithoutLosingThem()
      throws JsonProcessingException {
    JsonNode node = JSON.readTree("{\"values\":{\"socios\":[{"
        + "\"apelidos\":[\"Ana\",2],\"contrato\":{\"fileId\":\"f-1\","
        + "\"taskId\":\"t-1\",\"name\":\"contrato.pdf\","
        + "\"mediaType\":\"application/pdf\",\"size\":1500}}]}}");

    assertEquals(Map.of("socios", List.of(Map.of("apelidos",
        List.of("Ana", 2.0), "contrato",
        Map.of("fileId", "f-1", "taskId", "t-1", "name", "contrato.pdf",
            "mediaType", "application/pdf", "size", 1500)))),
        new MessageBody(node).values("values"));
  }
}
