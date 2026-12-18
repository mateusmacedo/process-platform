package dev.playground.integration.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class LoggedChangesTest {

  @Test
  void acceptsEveryRecord() {
    ChangeRecord record = new ChangeRecord("1", "INSERT",
        new ObjectMapper().createObjectNode());

    assertNull(new LoggedChanges().apply(record).await()
        .atMost(Duration.ofSeconds(1)));
  }
}
