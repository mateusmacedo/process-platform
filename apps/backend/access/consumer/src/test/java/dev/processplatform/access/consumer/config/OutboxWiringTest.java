package dev.processplatform.access.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.OutboxSettings;
import dev.processplatform.outbox.PublisherHandler;
import dev.processplatform.outbox.SweepHandler;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A aplicação acha os handlers da lib {@code outbox} pelo índice e os monta
 * sobre a tabela e o barramento da própria configuração.
 */
@QuarkusTest
class OutboxWiringTest {

  @Inject
  @Named("publisher")
  PublisherHandler publisher;

  @Inject
  @Named("sweep")
  SweepHandler sweep;

  @Inject
  OutboxSettings settings;

  @Inject
  Clock clock;

  @Test
  void answersTheBatchThroughThePublisherOfTheLib() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    publisher.handleRequest(new ByteArrayInputStream(
        "{\"Records\":[]}".getBytes(StandardCharsets.UTF_8)), output, null);

    assertEquals("{\"batchItemFailures\":[]}",
        output.toString(StandardCharsets.UTF_8));
  }

  @Test
  void wiresTheSweepOverTheTableAndTheBusOfTheConsumer() {
    assertNotNull(sweep);
    assertEquals(new OutboxSettings("access-test",
        "arn:aws:events:us-east-1:000000000000:event-bus/test"), settings);
  }

  @Test
  void providesTheUtcClockToThePublisherAndTheSweep() {
    assertEquals(ZoneOffset.UTC, clock.getZone());
  }
}
