package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.ProcessError;

class ConnectionSecretTest {

  private static final String VALUE = "Bearer s3cr3t-value";

  @Test
  void neverShowsTheValueInItsText() {
    ConnectionSecret secret = ConnectionSecret.of(VALUE);

    assertFalse(secret.toString().contains(VALUE));
    assertEquals("ConnectionSecret[redacted]", secret.toString());
  }

  @Test
  void hidesTheValueInTheRecordsThatCarryIt() {
    ConnectionSecret secret = ConnectionSecret.of(VALUE);

    ConnectionChanges changes = new ConnectionChanges(null, null, null, null,
        null, null, null, secret, false);

    assertFalse(changes.toString().contains(VALUE));
  }

  @Test
  void revealsTheValueOnlyOnRequest() {
    assertEquals(VALUE, ConnectionSecret.of(VALUE).reveal());
  }

  @Test
  void refusesAnEmptyOrTooLongValueWithoutQuotingIt() {
    String tooLong = "x".repeat(ConnectionSecret.MAX_LENGTH + 1);

    ProcessError blank = assertThrows(ProcessError.class,
        () -> ConnectionSecret.of(" "));
    ProcessError longer = assertThrows(ProcessError.class,
        () -> ConnectionSecret.of(tooLong));

    assertEquals(ProcessError.Code.INVALID_INPUT, blank.code());
    assertEquals(ProcessError.Code.INVALID_INPUT, longer.code());
    assertFalse(longer.getMessage().contains(tooLong));
    assertThrows(ProcessError.class, () -> ConnectionSecret.of(null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Bearer abc\r\nX-Admin: 1", "Bearer abc\n",
      "Bearer \u0000abc", "Bearer \u0001abc", "Bearer abc\u007f"})
  void refusesAValueWithALineBreakOrAControlCharacter(String value) {
    ProcessError refused = assertThrows(ProcessError.class,
        () -> ConnectionSecret.of(value));

    assertEquals(ProcessError.Code.INVALID_INPUT, refused.code());
    assertFalse(refused.getMessage().contains("abc"));
  }

  @Test
  void acceptsATabInsideTheValue() {
    assertEquals("Bearer\tabc", ConnectionSecret.of("Bearer\tabc").reveal());
  }

  @Test
  void pointsEveryRefusalAtTheSecretField() {
    ProcessError blank = assertThrows(ProcessError.class,
        () -> ConnectionSecret.of(" "));
    ProcessError broken = assertThrows(ProcessError.class,
        () -> ConnectionSecret.of("a\rb"));

    assertEquals(List.of("secret"),
        blank.fields().stream().map(ProcessError.FieldRefusal::name).toList());
    assertEquals(List.of("secret"),
        broken.fields().stream().map(ProcessError.FieldRefusal::name).toList());
    assertEquals(broken.getMessage(), broken.fields().get(0).message());
  }
}
