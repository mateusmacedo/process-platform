package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Os valores dos nós que voltam iguais ao documento: o último dia do mês no
 * agendamento, os números do prazo, inteiros pequenos, grandes e decimais, e
 * o responsável, nas três formas e fora delas.
 */
class DocumentValuesTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode documentWith(String node) throws Exception {
    return JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[%s],"edges":[]}}"""
        .formatted(node));
  }

  private static JsonNode dataOf(JsonNode document) {
    return dataOf(document, 0);
  }

  private static JsonNode dataOf(JsonNode document, int node) {
    return document.get("graph").get("nodes").get(node).get("data");
  }

  @Test
  void keepsTheLastDayOfTheMonthAndRefusesAnotherWordForTheDay()
      throws Exception {
    JsonNode last = documentWith("""
        {"id":"s","type":"start","data":{"label":"Início",
         "trigger":"schedule","schedule":{"recurrence":"monthly",
         "monthDay":"last"}}}""");
    JsonNode word = documentWith("""
        {"id":"s","type":"start","data":{"label":"Início",
         "trigger":"schedule","schedule":{"recurrence":"monthly",
         "monthDay":"dia"}}}""");

    GraphDocument read = GraphDocument.read(last);

    assertEquals("last", dataOf(read.toJson(read.graph())).get("schedule")
        .get("monthDay").asText());
    assertThrows(InvalidDocument.class, () -> GraphDocument.read(word));
  }

  @Test
  void writesTheNumbersOfTheDeadlineInTheSmallestTypeThatHoldsThem()
      throws Exception {
    JsonNode document = documentWith("""
        {"id":"h","type":"human-task","data":{"label":"Revisar",
         "dueIn":{"amount":1.5,"unit":"hours"}}},
        {"id":"w","type":"wait-event","data":{"label":"Esperar",
         "deadline":{"amount":3000000000,"unit":"minutes"}}}""");

    GraphDocument read = GraphDocument.read(document);
    JsonNode written = read.toJson(read.graph());

    assertEquals(1.5,
        dataOf(written, 0).get("dueIn").get("amount").doubleValue());
    JsonNode large = dataOf(written, 1).get("deadline").get("amount");
    assertEquals(3_000_000_000L, large.longValue());
    assertEquals(true, large.isLong());
  }

  @Test
  void readsAndWritesBackTheAssigneeAsItCameEvenOutOfTheRule()
      throws Exception {
    JsonNode document = documentWith("""
        {"id":"a","type":"human-task","data":{"label":"A",
         "assignee":{"kind":"role","id":"r-1","hint":"fica"}}},
        {"id":"b","type":"approval","data":{"label":"B",
         "assignee":{"kind":"person","id":"p-1"}}},
        {"id":"c","type":"human-task","data":{"label":"C",
         "assignee":{"kind":"card-assignee"}}},
        {"id":"d","type":"human-task","data":{"label":"D",
         "assignee":{"kind":"group","id":"g-1"}}},
        {"id":"e","type":"human-task","data":{"label":"E",
         "assignee":{"kind":"card-assignee","id":"p-2"}}}""");

    GraphDocument read = GraphDocument.read(document);

    assertEquals(List.of(new Assignee("role", "r-1"),
        new Assignee("person", "p-1"), new Assignee("card-assignee", null),
        new Assignee("group", "g-1"), new Assignee("card-assignee", "p-2")),
        read.graph().nodes().stream().map(node -> node.data().assignee())
            .toList());
    assertEquals(document, read.toJson(read.graph()));
  }

  @Test
  void readsAndWritesBackThePolicyOfTheExpiryAndTheAssigneeOfTheReassignment()
      throws Exception {
    JsonNode document = documentWith("""
        {"id":"a","type":"human-task","data":{"label":"A",
         "dueIn":{"amount":8,"unit":"hours"},"onExpiry":"reassign",
         "expiryAssignee":{"kind":"role","id":"r-2"}}}""");

    GraphDocument read = GraphDocument.read(document);

    Node human = read.graph().nodes().get(0);
    assertEquals("reassign", human.data().text(NodeField.ON_EXPIRY));
    assertEquals(new Assignee("role", "r-2"),
        human.data().get(NodeField.EXPIRY_ASSIGNEE));
    assertEquals(document, read.toJson(read.graph()));
  }

  @Test
  void readsAndWritesBackWhatToUndoAndWhoUndoesIt() throws Exception {
    JsonNode document = documentWith("""
        {"id":"a","type":"send-message","data":{"label":"A",
         "compensation":"Avisar o cliente do cancelamento",
         "compensationAssignee":{"kind":"person","id":"p-2"}}}""");

    GraphDocument read = GraphDocument.read(document);

    Node message = read.graph().nodes().get(0);
    assertEquals("Avisar o cliente do cancelamento",
        message.data().text(NodeField.COMPENSATION));
    assertEquals(new Assignee("person", "p-2"),
        message.data().get(NodeField.COMPENSATION_ASSIGNEE));
    assertEquals(document, read.toJson(read.graph()));
  }

  @Test
  void readsAndWritesBackTheCancelPropagationOfACalledSubprocess()
      throws Exception {
    JsonNode document = documentWith("""
        {"id":"a","type":"subprocess","data":{"label":"A",
         "called":{"definitionId":"p-2","name":"Compra","version":3},
         "cancelPropagation":"let-finish"}}""");

    GraphDocument read = GraphDocument.read(document);

    Node subprocess = read.graph().nodes().get(0);
    assertEquals("let-finish",
        subprocess.data().text(NodeField.CANCEL_PROPAGATION));
    assertEquals(document, read.toJson(read.graph()));
  }

  @Test
  void writesTheChangedAssigneeOverTheOriginalOne() throws Exception {
    JsonNode document = documentWith("""
        {"id":"a","type":"human-task","data":{"label":"A",
         "assignee":{"kind":"role","id":"r-1","hint":"fica"}}}""");
    GraphDocument read = GraphDocument.read(document);
    Node changed = read.graph().nodes().get(0).with(NodeField.ASSIGNEE,
        new Assignee("card-assignee", null));
    Node fresh = Node.of("n", NodeKind.APPROVAL, "N").with(NodeField.ASSIGNEE,
        new Assignee("person", "p-1"));

    JsonNode written = read.toJson(new Graph(List.of(changed, fresh),
        List.of(), List.of()));

    assertEquals(JSON.readTree("""
        {"kind":"card-assignee","hint":"fica"}"""),
        dataOf(written, 0).get("assignee"));
    assertEquals(JSON.readTree("""
        {"kind":"person","id":"p-1"}"""), dataOf(written, 1).get("assignee"));
  }
}
