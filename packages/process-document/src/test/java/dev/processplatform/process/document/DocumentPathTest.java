package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.NullNode;

class DocumentPathTest {

  private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
  private static final DocumentPath PATH = DocumentPath.ROOT.member("graph")
      .item(2).member("data");

  @Test
  void namesThePlaceOfTheRefusal() {
    InvalidDocument refused = assertThrows(InvalidDocument.class,
        () -> PATH.text(null));

    assertEquals("O documento do processo não tem o formato esperado em "
        + "graph[2].data.", refused.getMessage());
  }

  @Test
  void refusesTheMissingValueAndTheValueOfAnotherType() {
    JsonNode text = NODES.textNode("x");
    JsonNode number = NODES.numberNode(1.5);

    for (JsonNode wrong : Arrays.asList(null, number)) {
      assertThrows(InvalidDocument.class, () -> PATH.object(wrong));
      assertThrows(InvalidDocument.class, () -> PATH.array(wrong));
      assertThrows(InvalidDocument.class, () -> PATH.text(wrong));
      assertThrows(InvalidDocument.class, () -> PATH.bool(wrong));
    }
    for (JsonNode wrong : Arrays.asList(null, text, number,
        NODES.numberNode(3_000_000_000L))) {
      assertThrows(InvalidDocument.class, () -> PATH.integer(wrong));
    }
    assertThrows(InvalidDocument.class, () -> PATH.number(null));
    assertThrows(InvalidDocument.class, () -> PATH.number(text));
  }

  @Test
  void readsTheValueOfTheExpectedType() throws Exception {
    JsonNode object = new ObjectMapper().readTree("{\"a\":[1]}");

    assertEquals(object, PATH.object(object));
    assertEquals(object.get("a"), PATH.array(object.get("a")));
    assertEquals("x", PATH.text(NODES.textNode("x")));
    assertEquals(1.5, PATH.number(NODES.numberNode(1.5)));
    assertTrue(PATH.bool(NODES.booleanNode(true)));
    assertEquals(7, PATH.integer(NODES.numberNode(7)));
  }

  @Test
  void readsAnAbsentOrNullOptionalValueAsMissing() {
    for (JsonNode absent : Arrays.asList(null, NullNode.instance,
        MissingNode.getInstance())) {
      assertTrue(DocumentPath.isAbsent(absent));
      assertNull(PATH.optionalText(absent));
      assertNull(PATH.optionalNumber(absent));
    }
    assertFalse(DocumentPath.isAbsent(NODES.textNode("")));
    assertEquals("y", PATH.optionalText(NODES.textNode("y")));
    assertEquals(2.0, PATH.optionalNumber(NODES.numberNode(2)));
  }
}
