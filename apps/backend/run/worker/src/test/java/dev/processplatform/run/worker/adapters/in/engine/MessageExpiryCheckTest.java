package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.ExpireRetainedMessages;
import dev.processplatform.run.core.application.service.InMemoryRetainedMessages;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;

/** O registro da mensagem guardada que venceu sem ninguém a esperar. */
class MessageExpiryCheckTest {

  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final String SECRET = "Ana Confidencial";

  private final List<String> measures = new ArrayList<>();
  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private final MessageExpiryCheck check = new MessageExpiryCheck(
      new ExpireRetainedMessages(retained, CLOCK),
      new MetricLines("run-worker", CLOCK, measures::add));

  private void hold(String id, Optional<RunId> source, String expiry) {
    retained.put(new RetainedMessage(new WorkspaceId("w-1"), "pagamento", id,
        "evt-" + id, source, Map.of("cliente", SECRET),
        Instant.parse("2026-12-09T12:00:00Z"), Instant.parse(expiry)));
  }

  @Test
  void theExpiredMessageLeavesAWarningAndAMeasureWithoutTheValues()
      throws JsonProcessingException {
    hold("m-1", Optional.of(new RunId("r-9")), "2026-12-10T11:59:00Z");
    hold("m-2", Optional.empty(), "2026-12-10T12:01:00Z");

    try (CapturedLog log = CapturedLog.of(MessageExpiryCheck.class)) {
      assertEquals(new MessageExpiryRound(1), check.expireRetained());

      ExtLogRecord line = log.lineStartingWith("Mensagem guardada venceu");
      assertEquals(Level.WARN, line.getLevel());
      assertEquals("w-1", line.getMdc(LogContext.WORKSPACE_ID));
      assertEquals("r-9", line.getMdc(LogContext.RUN_ID));
      assertEquals(List.of("Mensagem guardada venceu sem ninguém a esperar;"
          + " ela foi apagada: workspace=w-1 mensagem=pagamento messageId=m-1"
          + " desde=2026-12-09T12:00:00Z venceu=2026-12-10T11:59:00Z"
          + " remetente=r-9 eventId=evt-m-1"), log.messages());
    }
    assertEquals(1, measures.size());
    JsonNode measure = new ObjectMapper().readTree(measures.getFirst());
    assertEquals(1, measure.path("MessageExpired").asInt());
    assertEquals("pagamento", measure.path("messageName").asText());
    assertEquals("w-1", measure.path("workspaceId").asText());
    assertTrue(measures.stream().noneMatch(line -> line.contains(SECRET)));
    assertEquals(1, retained.all().size());
  }

  @Test
  void theRoundWithNothingExpiredRegistersNothing() {
    try (CapturedLog log = CapturedLog.of(MessageExpiryCheck.class)) {
      assertEquals(new MessageExpiryRound(0), check.expireRetained());

      assertEquals(List.of(), log.messages());
    }
    assertEquals(List.of(), measures);
  }

  @Test
  void theCheckOfTheApplicationMeasuresThroughTheSharedLines() {
    assertEquals(new MessageExpiryRound(0), new MessageExpiryCheck(
        new ExpireRetainedMessages(retained, CLOCK)).expireRetained());
  }
}
