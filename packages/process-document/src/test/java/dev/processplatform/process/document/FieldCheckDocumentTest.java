package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.StepField;

class FieldCheckDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode documentWith(String field) throws Exception {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"t","type":"task","data":{"label":"Cadastro",
        "fields":[%s]}}],"edges":[]}}""".formatted(field));
  }

  private static FieldCheck checkOf(GraphDocument document) {
    List<?> fields = (List<?>) document.graph().nodes().get(0).data()
        .get(NodeField.FIELDS);
    return ((StepField) fields.get(0)).check();
  }

  private static JsonNode writtenField(GraphDocument document) {
    return document.toJson(document.graph()).get("graph").get("nodes").get(0)
        .get("data").get("fields").get(0);
  }

  @Test
  void readsAndWritesTheCheckOfAField() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        {"id":"f","label":"CNPJ","type":"text","check":{
        "connectionId":"c-1","path":"/cnpj/{valor}",
        "message":"Recusado","whenUnavailable":"block","extra":1}}"""));

    assertEquals(new FieldCheck("c-1", "/cnpj/{valor}", "Recusado", "block"),
        checkOf(read));
    assertEquals(JSON.readTree("""
        {"connectionId":"c-1","path":"/cnpj/{valor}","message":"Recusado",
        "whenUnavailable":"block","extra":1}"""),
        writtenField(read).get("check"));
  }

  @Test
  void keepsAnUnfinishedCheckForTheValidationToRefuse() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        {"id":"f","label":"N","type":"number","check":{}}"""));

    assertEquals(new FieldCheck(null, null, null, "allow"), checkOf(read));
    assertEquals(JSON.readTree("""
        {"whenUnavailable":"allow"}"""), writtenField(read).get("check"));
  }

  @Test
  void aFieldWithoutACheckIsWrittenAsBefore() throws Exception {
    GraphDocument read = GraphDocument.read(documentWith("""
        {"id":"f","label":"F","type":"text","required":false}"""));

    assertNull(checkOf(read));
    assertNull(writtenField(read).get("check"));
  }

  @Test
  void refusesACheckThatIsNotAnObjectAtItsPath() throws Exception {
    JsonNode document = documentWith("""
        {"id":"f","label":"F","type":"text","check":1}""");

    InvalidDocument refusal = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertTrue(refusal.getMessage().contains("fields[0].check"),
        refusal.getMessage());
  }
}
