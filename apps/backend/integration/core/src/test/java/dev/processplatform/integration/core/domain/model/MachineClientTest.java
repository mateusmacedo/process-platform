package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class MachineClientTest {

  @Test
  void theToStringDoesNotShowTheSecret() {
    MachineClient client = new MachineClient("client-1", "s3cret-value");

    String text = client.toString();

    assertEquals("MachineClient[clientId=client-1, clientSecret=redacted]",
        text);
    assertFalse(text.contains("s3cret-value"));
  }
}
