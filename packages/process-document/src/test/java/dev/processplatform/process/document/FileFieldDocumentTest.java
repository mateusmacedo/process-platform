package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.StepField;

class FileFieldDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode documentWith(String field) throws Exception {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"t","type":"task","data":{"label":"Cadastro",
        "fields":[%s]}}],"edges":[]}}""".formatted(field));
  }

  private static FileRules rulesOf(GraphDocument document) {
    List<?> fields = (List<?>) document.graph().nodes().get(0).data()
        .get(NodeField.FIELDS);
    return ((StepField) fields.get(0)).file();
  }

  private static JsonNode writtenFile(GraphDocument document) {
    return document.toJson(document.graph()).get("graph").get("nodes").get(0)
        .get("data").get("fields").get(0).get("file");
  }

  @Test
  void readsAndWritesWhatAFileFieldAccepts() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        {"id":"f","label":"Contrato","type":"file","file":{
        "types":["pdf","image"],"maxBytes":2000,"extra":1}}"""));

    assertEquals(new FileRules(List.of("pdf", "image"), 2000), rulesOf(read));
    assertEquals(JSON.readTree("""
        {"types":["pdf","image"],"maxBytes":2000,"extra":1}"""),
        writtenFile(read));
  }

  @Test
  void ignoresTheRulesOfAnotherTypeAndOfAFileWithoutThem() throws Exception {
    GraphDocument text = GraphDocument.read(documentWith("""
        {"id":"f","label":"F","type":"text","file":1}"""));
    GraphDocument bare = GraphDocument.read(documentWith("""
        {"id":"f","label":"F","type":"file"}"""));

    assertNull(rulesOf(text));
    assertNull(writtenFile(text));
    assertNull(rulesOf(bare));
    assertNull(writtenFile(bare));
  }

  @Test
  void refusesARuleThatIsNotAnObjectAtItsPath() throws Exception {
    JsonNode document = documentWith("""
        {"id":"f","label":"F","type":"file","file":1}""");

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains("fields[0].file"),
        refusal.getMessage());
  }
}
