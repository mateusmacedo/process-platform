package dev.processplatform.task.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.StreamRecord;

class LoggedChangesTest {

  @Test
  void acceptsEveryRecord() {
    StreamRecord change = new StreamRecord("1", "INSERT",
        new ObjectMapper().createObjectNode());

    assertNull(new LoggedChanges().apply(change).await()
        .atMost(Duration.ofSeconds(1)));
  }
}
