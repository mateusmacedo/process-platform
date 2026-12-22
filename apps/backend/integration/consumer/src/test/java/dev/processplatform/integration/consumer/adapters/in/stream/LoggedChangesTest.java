package dev.processplatform.integration.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class LoggedChangesTest {

  @Test
  void acceptsEveryRecord() {
    ChangeRecord change = new ChangeRecord("1", "INSERT",
        new ObjectMapper().createObjectNode());

    assertNull(new LoggedChanges().apply(change).await()
        .atMost(Duration.ofSeconds(1)));
  }
}
