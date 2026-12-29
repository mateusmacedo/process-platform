package dev.processplatform.process.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class ProcessCursorsTest {

  private static final String LISTING = "WS#w-1#PROCESSES#ACTIVE";

  static String cursorFor(String listing) {
    return ProcessCursors.encode(Map.of("pk", AttributeValue.fromS("a"), "sk",
        AttributeValue.fromS("b"), "gsi1pk", AttributeValue.fromS(listing),
        "gsi1sk", AttributeValue.fromS("c")));
  }

  @Test
  void returnsTheKeyThatTheCursorEncoded() {
    Map<String, AttributeValue> key = ProcessCursors
        .decode(cursorFor(LISTING), LISTING);

    assertEquals("a", key.get("pk").s());
    assertEquals("b", key.get("sk").s());
    assertEquals(LISTING, key.get("gsi1pk").s());
    assertEquals("c", key.get("gsi1sk").s());
  }

  @Test
  void refusesACursorThatIsNotBase64() {
    assertEquals(ProcessError.Code.INVALID_INPUT, assertThrows(
        ProcessError.class, () -> ProcessCursors.decode("***", LISTING))
        .code());
  }

  @Test
  void refusesACursorWithTheWrongNumberOfParts() {
    String broken = java.util.Base64.getUrlEncoder().withoutPadding()
        .encodeToString("only\ntwo".getBytes());

    assertEquals(ProcessError.Code.INVALID_INPUT, assertThrows(
        ProcessError.class, () -> ProcessCursors.decode(broken, LISTING))
        .code());
  }

  @Test
  void refusesACursorOfAnotherList() {
    String ofAnotherList = cursorFor("WS#w-2#PROCESSES#ACTIVE");
    assertEquals(ProcessError.Code.INVALID_INPUT,
        assertThrows(ProcessError.class,
            () -> ProcessCursors.decode(ofAnotherList, LISTING)).code());
  }
}
