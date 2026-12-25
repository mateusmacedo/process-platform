package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.CorrelationPropertyBinding;
import dev.processplatform.process.graph.domain.model.CorrelationSubscription;
import dev.processplatform.process.graph.domain.model.Declarations;

class GraphDocumentSubscriptionTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String CEL = "urn:process-platform:expression:cel";
  private static final String MEMBER = "correlationSubscriptions";

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[],
        "correlationKeys":[
         {"id":"chave","name":"Pedido",
          "correlationPropertyRefs":["numero","loja"]}],
        "correlationSubscriptions":[
         {"id":"sub","correlationKeyRef":"chave",
          "bindings":[
           {"id":"v1","correlationPropertyRef":"numero",
            "dataPath":"etapas.pedido.numero",
            "language":"urn:process-platform:expression:cel",
            "documentation":[{"text":"O número da etapa."}],
            "extensionElements":{"a":1}},
           {"correlationPropertyRef":"loja",
            "dataPath":"etapas.pedido.loja"}],
          "documentation":[{"text":"Pelos dados do pedido."}],
          "extensionElements":{"b":2}},
         {"id":"vazia","correlationKeyRef":"outra","bindings":[]}]},
       "graph":{"nodes":[],"edges":[]}}
      """;

  private static GraphDocument documentOf(String document) throws Exception {
    return GraphDocument.read(JSON.readTree(document));
  }

  @Test
  void readsTheSubscriptionsAndTheirBindings() throws Exception {
    List<CorrelationSubscription> declared = documentOf(DOCUMENT).graph()
        .declarations().correlationSubscriptions();

    CorrelationSubscription subscription = declared.getFirst();
    CorrelationPropertyBinding first = subscription.bindings().getFirst();
    assertEquals(List.of("sub", "vazia"),
        declared.stream().map(CorrelationSubscription::id).toList());
    assertEquals("chave", subscription.correlationKeyRef());
    assertEquals("Pelos dados do pedido.",
        subscription.documentation().getFirst().text());
    assertEquals("v1", first.id());
    assertEquals(CEL, first.language());
    assertEquals(Map.of("a", 1), first.extensionElements());
    assertEquals(
        CorrelationPropertyBinding.of("loja", "etapas.pedido.loja"),
        subscription.bindingFor("loja").orElseThrow());
  }

  @Test
  void aSubscriptionMayStillLackTheBindings() throws Exception {
    Declarations declarations = documentOf("""
        {"version":2,"lanes":[],"declarations":{
          "correlationSubscriptions":[
           {"id":"s","correlationKeyRef":"k"}]},
         "graph":{"nodes":[],"edges":[]}}
        """).graph().declarations();

    assertEquals(
        List.of(new CorrelationSubscription("s", "k", List.of(), List.of(),
            Map.of())),
        declarations.correlationSubscriptions());
  }

  @Test
  void writesTheSameDocumentBack() throws Exception {
    GraphDocument document = documentOf(DOCUMENT);

    JsonNode written = document.toJson(document.graph());

    assertEquals(JSON.readTree(DOCUMENT), written);
  }

  @Test
  void writesTheShortNameOfTheLanguageAsItsUri() throws Exception {
    GraphDocument document = documentOf(DOCUMENT.replace(CEL, "cel"));

    JsonNode written = document.toJson(document.graph());

    assertEquals(CEL,
        written.at("/declarations/" + MEMBER + "/0/bindings/0/language")
            .asText());
  }

  @Test
  void writesNoMemberForAProcessWithoutSubscriptions() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get("declarations")).remove(MEMBER);
    GraphDocument without = GraphDocument.read(source);

    JsonNode written = without.toJson(without.graph()).get("declarations");

    assertFalse(written.has(MEMBER));
  }

  @Test
  void emptiesTheMemberOfADocumentThatLostItsSubscriptions()
      throws Exception {
    GraphDocument document = documentOf(DOCUMENT);
    Declarations declared = document.graph().declarations();
    Declarations without = new Declarations(declared.itemDefinitions(),
        declared.errors(), declared.eventDefinitions(),
        declared.escalations(), declared.signals(), declared.messages(),
        declared.correlationProperties(), declared.correlationKeys());

    JsonNode written = document
        .toJson(document.graph().withDeclarations(without))
        .get("declarations");

    assertEquals(JSON.readTree("[]"), written.get(MEMBER));
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(delimiter = '|', value = {
      "[{\"correlationKeyRef\":\"k\"}] | [0].id",
      "[{\"id\":\"s\"}] | [0].correlationKeyRef",
      "[{\"id\":\"s\",\"correlationKeyRef\":\"k\",\"process\":\"p\"}] | "
          + "[0].process",
      "[{\"id\":\"s\",\"correlationKeyRef\":\"k\","
          + "\"bindings\":[{\"dataPath\":\"a\"}]}] | "
          + "[0].bindings[0].correlationPropertyRef",
      "[{\"id\":\"s\",\"correlationKeyRef\":\"k\","
          + "\"bindings\":[{\"correlationPropertyRef\":\"p\"}]}] | "
          + "[0].bindings[0].dataPath",
      "[{\"id\":\"s\",\"correlationKeyRef\":\"k\","
          + "\"bindings\":[{\"correlationPropertyRef\":\"p\","
          + "\"dataPath\":\"a\",\"messagePath\":\"b\"}]}] | "
          + "[0].bindings[0].messagePath"})
  void refusesWhatIsOutOfShapeNamingWhereItIs(String subscriptions,
      String path) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) document.get("declarations")).set(MEMBER,
        JSON.readTree(subscriptions));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em "
        + "declarations." + MEMBER + path + ".", error.getMessage());
  }
}
