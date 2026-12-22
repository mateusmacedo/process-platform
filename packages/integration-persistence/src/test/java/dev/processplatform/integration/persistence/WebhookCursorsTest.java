package dev.processplatform.integration.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class WebhookCursorsTest {

  private static final String PARTITION = "WS#w-1#SUB#sub-1";

  @Test
  void theCursorReadsBackTheSameKey() {
    Map<String, AttributeValue> last = IntegrationTable.key(PARTITION,
        "DLV#1-dlv");

    Map<String, AttributeValue> key = WebhookCursors.decode(
        WebhookCursors.encode(last), PARTITION);

    assertEquals(PARTITION, key.get("pk").s());
    assertEquals("DLV#1-dlv", key.get("sk").s());
  }

  /** WHY: um cursor de outra inscrição não pode começar esta leitura. */
  @Test
  void aCursorOfAnotherSubscriptionIsRefused() {
    String cursor = WebhookCursors.encode(IntegrationTable.key(
        "WS#w-1#SUB#sub-2", "DLV#1-dlv"));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> WebhookCursors.decode(cursor, PARTITION));

    assertEquals(IntegrationError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void aCursorThatIsNotADeliveryKeyIsRefused() {
    String cursor = WebhookCursors.encode(IntegrationTable.key(PARTITION,
        "SUB#sub-1"));

    assertThrows(IntegrationError.class,
        () -> WebhookCursors.decode(cursor, PARTITION));
  }

  @Test
  void aMalformedCursorIsRefused() {
    assertThrows(IntegrationError.class,
        () -> WebhookCursors.decode("%%%", PARTITION));
  }

  @Test
  void aCursorWithoutTheKeySeparatorIsRefused() {
    String cursor = Base64.getUrlEncoder().withoutPadding()
        .encodeToString("so-um-campo".getBytes(StandardCharsets.UTF_8));

    assertThrows(IntegrationError.class,
        () -> WebhookCursors.decode(cursor, PARTITION));
  }
}
