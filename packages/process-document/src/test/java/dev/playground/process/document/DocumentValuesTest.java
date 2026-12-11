package dev.playground.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/**
 * Os valores dos nós que voltam iguais ao documento: o último dia do mês no
 * agendamento e os números do prazo, inteiros pequenos, grandes e decimais.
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
}
