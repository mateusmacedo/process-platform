package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class WebhookSecretParseTest {

  private static final String STORED = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";

  @Test
  void parsesTheStoredValueAndDecodesTheSigningKey() {
    WebhookSecret secret = WebhookSecret.parse(STORED);

    assertEquals(STORED, secret.reveal());
    assertEquals(24, secret.signingKey().length);
  }

  @Test
  void keepsTheValueOutOfTheDescription() {
    assertFalse(WebhookSecret.parse(STORED).toString().contains("MfKQ9r8"));
  }

  @Test
  void rejectsAValueWithoutThePrefix() {
    assertThrows(IllegalArgumentException.class,
        () -> WebhookSecret.parse("MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw"));
  }

  @Test
  void rejectsAMissingValue() {
    assertThrows(IllegalArgumentException.class,
        () -> WebhookSecret.parse(null));
  }

  @Test
  void rejectsAPrefixWithoutAKey() {
    assertThrows(IllegalArgumentException.class,
        () -> WebhookSecret.parse("whsec_"));
  }

  @Test
  void rejectsAKeyThatIsNotBase64() {
    assertThrows(IllegalArgumentException.class,
        () -> WebhookSecret.parse("whsec_%%%"));
  }
}
