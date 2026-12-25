package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages;
import dev.processplatform.run.core.application.service.InMemoryMessageDestinations;
import dev.processplatform.run.core.application.service.InMemoryRetainedMessages;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.CorrelationSamples;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import io.smallrye.mutiny.Uni;

/** A linha e a medida da mensagem guardada que uma espera recebeu. */
class RetainedDeliveriesTest {

  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final Duration WAIT = Duration.ofSeconds(5);
  /** O valor da chave de correlação, que não aparece em lugar nenhum. */
  private static final String SECRET = "PEDIDO-SIGILOSO-77";

  private final List<String> measures = new ArrayList<>();
  private final List<AddressedMessage> delivered = new ArrayList<>();
  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private final RetainedDeliveries deliveries = new RetainedDeliveries(
      new DeliverRetainedMessages(retained, new InMemoryMessageDestinations(),
          this::accept, new CelExpressionEngine(), CLOCK),
      new MetricLines("run-worker", CLOCK, measures::add));

  private Uni<MessageVerdict> accept(RunId run, AddressedMessage message) {
    return Uni.createFrom().item(() -> {
      delivered.add(message);
      return new MessageVerdict.Accepted(List.of());
    });
  }

  private void hold(String number) {
    retained.put(new RetainedMessage(new WorkspaceId("w-1"), "pagamento",
        "m-1", "evt-m-1", Optional.of(new RunId("r-9")),
        Map.of("numero", number), CLOCK.instant().minusSeconds(90),
        CLOCK.instant().plusSeconds(60)));
  }

  private static RetainedLookup lookup() {
    return new RetainedLookup("w-1", "r-1", "corr-1",
        List.of(new RetainedWait("token-1", "pagamento",
            List.of(CorrelationSamples.filled(CorrelationSamples.ORDER,
                SECRET)),
            null, false)));
  }

  @Test
  void theDeliveryIsLoggedAndMeasuredWithTheTimeAndWithoutTheKeyValue()
      throws JsonProcessingException {
    hold(SECRET);

    try (CapturedLog log = CapturedLog.of(RetainedDeliveries.class)) {
      deliveries.deliver(lookup()).await().atMost(WAIT);

      log.assertCorrelated("Mensagem guardada entregue", "w-1", "corr-1");
      assertEquals("r-1", log.lineStartingWith("Mensagem guardada entregue")
          .getMdc(LogContext.RUN_ID));
      assertEquals(List.of("Mensagem guardada entregue à espera que abriu:"
          + " run=r-1 ativação=token-1 mensagem=pagamento messageId=m-1"
          + " guardada=PT1M30S operação=corr-1"), log.messages());
    }
    assertEquals("token-1", delivered.getFirst().activationId());
    assertEquals(1, measures.size());
    JsonNode measure = new ObjectMapper().readTree(measures.getFirst());
    assertEquals(90_000, measure.path("MessageRetentionTime").asLong());
    assertEquals("pagamento", measure.path("messageName").asText());
    assertEquals("w-1", measure.path("workspaceId").asText());
    assertFalse(measures.getFirst().contains(SECRET));
  }

  @Test
  void theMessageOfAnotherRunLeavesNoLineAndNoMeasure() {
    hold("outro");

    try (CapturedLog log = CapturedLog.of(RetainedDeliveries.class)) {
      deliveries.deliver(lookup()).await().atMost(WAIT);

      assertEquals(List.of(), log.messages());
    }
    assertEquals(List.of(), delivered);
    assertEquals(List.of(), measures);
    assertEquals(1, retained.all().size());
  }
}
