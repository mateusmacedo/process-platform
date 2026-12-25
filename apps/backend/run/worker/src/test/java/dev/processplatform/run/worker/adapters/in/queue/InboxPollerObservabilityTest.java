package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.MAPPER;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.START;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.envelope;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.event;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.message;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.worker.CapturedLog;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Uni;

/** As chaves de correlação no log e a idade da mensagem da run-inbox. */
class InboxPollerObservabilityTest {

  private static final long WAIT_SECONDS = 5;
  private static final Instant NOW = Instant.parse("2026-12-10T12:00:02Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final FakeSqs sqs = new FakeSqs();
  private final List<String> lines = new CopyOnWriteArrayList<>();
  private final CompletableFuture<Map<String, String>> seen = new CompletableFuture<>();
  private InboxPoller poller;
  private String left = "delivered=true";

  /** A rota que guarda as chaves de correlação do MDC na entrega. */
  private final InboxRoute route = new InboxRoute() {

    @Override
    public String type() {
      return START;
    }

    @Override
    public Uni<String> deliver(InboxMessage message) {
      seen.complete(Map.of(
          LogContext.WORKSPACE_ID, valueOf(LogContext.WORKSPACE_ID),
          LogContext.RUN_ID, valueOf(LogContext.RUN_ID),
          LogContext.OPERATION_ID, valueOf(LogContext.OPERATION_ID)));
      return Uni.createFrom().item(left);
    }
  };

  private static String valueOf(String key) {
    Object value = MDC.get(key);
    return value == null ? "" : value.toString();
  }

  private void start() {
    poller = new InboxPoller(sqs, new InboxRoutes(List.of(route)),
        InboxSamples.reading(), MAPPER,
        new MetricLines("run-worker", CLOCK, lines::add), CLOCK);
    poller.start(new StartupEvent());
  }

  @AfterEach
  void stopPoller() {
    if (poller != null) {
      poller.stop(new ShutdownEvent());
    }
  }

  @Test
  void deliversWithTheCorrelationKeysAndMeasuresTheAgeOfTheFact()
      throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));

    start();

    assertEquals(Map.of(LogContext.WORKSPACE_ID, "ws-1", LogContext.RUN_ID,
        "run-1", LogContext.OPERATION_ID, "corr-1"),
        seen.get(WAIT_SECONDS, TimeUnit.SECONDS));
    JsonNode age = MAPPER.readTree(lines.get(0));
    assertEquals(2000, age.path("MessageAge").asLong());
    assertEquals(START, age.path("messageType").asText());
    assertEquals("run", age.path("Service").asText());
  }

  @Test
  void leavesOneLinePerMessageWithWhatItLeftAndItsKeys() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));

    try (CapturedLog log = CapturedLog.of(InboxPoller.class)) {
      start();
      sqs.awaitReceives(2);

      String line = "Inbox message handled";
      assertEquals(1, log.messagesStartingWith(line).size());
      assertTrue(log.messagesStartingWith(line).getFirst()
          .endsWith(" eventId=evt-1 type=" + START + " delivered=true"));
      log.assertCorrelated(line, "ws-1", "corr-1");
      assertEquals("run-1",
          log.lineStartingWith(line).getMdc(LogContext.RUN_ID));
    }
  }

  @Test
  void writesNoSecondLineForTheRouteThatHasItsOwn() throws Exception {
    left = InboxRoute.OWN_LINE;
    sqs.willReceive(message("r-1", event(START, "evt-1")));

    try (CapturedLog log = CapturedLog.of(InboxPoller.class)) {
      start();
      sqs.awaitReceives(2);

      assertEquals(List.of(),
          log.messagesStartingWith("Inbox message handled"));
    }
  }

  @Test
  void measuresNothingWhenTheEnvelopeHasNoInstant() throws Exception {
    ObjectNode detail = envelope(START, "evt-2", "person-1");
    detail.put("occurredAt", "soon");
    sqs.willReceive(message("r-2", event(START, detail)));

    start();
    seen.get(WAIT_SECONDS, TimeUnit.SECONDS);

    assertEquals(List.of(), lines);
  }
}
