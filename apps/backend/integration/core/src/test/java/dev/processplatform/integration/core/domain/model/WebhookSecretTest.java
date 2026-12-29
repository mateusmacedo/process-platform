package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class WebhookSecretTest {

  @Test
  void generatesThePrefixAndThirtyTwoStandardBase64Bytes() {
    WebhookSecret secret = WebhookSecret.generate(new SecureRandom());

    String value = secret.reveal();
    assertTrue(value.startsWith("whsec_"));
    byte[] key = Base64.getDecoder().decode(value.substring("whsec_".length()));
    assertEquals(32, key.length);
  }

  @Test
  void twoGeneratedSecretsDiffer() {
    SecureRandom random = new SecureRandom();

    assertNotEquals(WebhookSecret.generate(random).reveal(),
        WebhookSecret.generate(random).reveal());
  }

  @Test
  void theValueDoesNotShowInText() {
    WebhookSecret secret = WebhookSecret.generate(new SecureRandom());

    assertEquals("WebhookSecret[redacted]", secret.toString());
    assertFalse(String.valueOf(secret).contains(secret.reveal()));
  }
}
