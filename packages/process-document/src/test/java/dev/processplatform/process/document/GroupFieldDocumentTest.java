package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.StepField;

class GroupFieldDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode documentWith(String field) throws Exception {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"t","type":"task","data":{"label":"Cadastro",
        "fields":[%s]}}],"edges":[]}}""".formatted(field));
  }

  private static StepField firstField(GraphDocument document) {
    List<?> fields = (List<?>) document.graph().nodes().get(0).data()
        .get(NodeField.FIELDS);
    return (StepField) fields.get(0);
  }

  private static JsonNode writtenField(GraphDocument document) {
    return document.toJson(document.graph()).get("graph").get("nodes").get(0)
        .get("data").get("fields").get(0);
  }

  @Test
  void readsAndWritesTheSubfieldsOfAGroup() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        {"id":"g","label":"Sócios","type":"group","fields":[
        {"id":"s1","label":"Nome","type":"text","extra":1}]}"""));

    assertEquals(List.of(StepField.of("s1", "Nome", "text")),
        firstField(read).fields());
    JsonNode written = writtenField(read).get("fields").get(0);
    assertEquals("Nome", written.get("label").asText());
    assertEquals(1, written.get("extra").asInt());
  }

  @Test
  void ignoresTheSubfieldsOfAnotherTypeAndOfAGroupWithoutThem()
      throws Exception {
    GraphDocument text = GraphDocument.read(documentWith("""
        {"id":"f","label":"F","type":"text","fields":[1]}"""));
    GraphDocument bare = GraphDocument.read(documentWith("""
        {"id":"g","label":"G","type":"group"}"""));

    assertNull(firstField(text).fields());
    assertNull(writtenField(text).get("fields"));
    assertNull(firstField(bare).fields());
    assertNull(writtenField(bare).get("fields"));
  }

  @Test
  void refusesASubfieldThatIsNotAnObjectAtItsPath() throws Exception {
    JsonNode document = documentWith("""
        {"id":"g","label":"G","type":"group","fields":[1]}""");

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains("fields[0].fields[0]"),
        refusal.getMessage());
  }
}
