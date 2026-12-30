package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Logger;

import org.jboss.logging.MDC;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.CapturedLines;
import dev.processplatform.board.consumer.WaitingOccurrencesStub;
import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AdmitWaitingOccurrences;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.StreamRecord;
import io.smallrye.mutiny.Uni;

/** As linhas de resultado do stream levam as chaves do fato que as causou. */
class OutboxFactsLogContextTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String EVENT = "8f8c1a52-7c1e-4a6e-9a51-1c2f6c1f0a01";
  private static final Duration TIMEOUT = Duration.ofSeconds(1);
  private static final Logger LOGGER = Logger
      .getLogger(OutboxFacts.class.getName());

  private final AdmitCapacityWaits admit = mock(AdmitCapacityWaits.class);
  private final AdmitWaitingOccurrences waiting = WaitingOccurrencesStub
      .none();
  private final RunAutomations runs = mock(RunAutomations.class);
  private final OutboxFacts facts = new OutboxFacts(admit,
      waiting, runs, JSON);
  private final List<ExtLogRecord> lines = new ArrayList<>();
  private final Handler capture = new CapturedLines(lines);

  @BeforeEach
  void captureTheLines() {
    LOGGER.addHandler(capture);
    when(runs.execute(any(), any())).thenReturn(
        Uni.createFrom().item(List.<AutomationExecution>of()));
  }

  @AfterEach
  void stopCapturing() {
    LOGGER.removeHandler(capture);
  }

  @Test
  void keepsTheKeysInTheAutomationsThatRan() {
    apply("card.created.v1", "{\"runId\":\"r-1\"}");

    assertCorrelated("Automations ran ");
    assertEquals("r-1", lines.getFirst().getMdc(LogContext.RUN_ID));
  }

  @Test
  void keepsTheKeysInTheAdmittedWaits() {
    when(admit.execute(any())).thenReturn(Uni.createFrom()
        .item(new Handling(Handling.Kind.APPLIED, "admitted=1")));

    openASlot();

    assertCorrelated("Capacity waits admitted ");
  }

  @Test
  void keepsTheKeysInTheDisputedAdmission() {
    when(admit.execute(any())).thenReturn(
        Uni.createFrom().failure(BoardError.conflict("ocupado")));

    openASlot();

    assertCorrelated("Capacity admission disputed");
  }

  @Test
  void writesTheAdmittedOccurrenceWithItsOwnKeys() {
    when(admit.execute(any())).thenReturn(Uni.createFrom()
        .item(new Handling(Handling.Kind.IGNORED, "none")));
    when(waiting.execute(any())).thenReturn(Uni.createFrom()
        .item(List.of(OccurrenceLinesTest.outcome(
            new Handling(Handling.Kind.APPLIED,
                "card created cardId=card-9")))));
    Logger written = Logger.getLogger(OccurrenceLines.class.getName());
    written.addHandler(capture);

    openASlot();
    written.removeHandler(capture);

    ExtLogRecord line = lines.getFirst();
    assertTrue(line.getFormattedMessage()
        .startsWith("Waiting occurrence handled "));
    assertEquals(OccurrenceLinesTest.CORRELATION,
        line.getMdc(LogContext.OPERATION_ID));
  }

  private void openASlot() {
    apply(OutboxFacts.MOVED, "{\"boardId\":\"b-1\","
        + "\"fromColumnId\":\"c-doing\",\"toColumnId\":\"c-done\"}");
  }

  private void apply(String type, String body) {
    ObjectNode image = JSON.createObjectNode();
    text(image, "pk", "WS#w-1#OUTBOX#" + EVENT);
    text(image, "sk", "EVENT");
    text(image, "eventId", EVENT);
    text(image, "type", type);
    text(image, "workspaceId", "w-1");
    text(image, "aggregateId", "card-c");
    text(image, "correlationId", "correlation-9");
    text(image, "body", body);
    image.putObject("aggregateVersion").put("N", "4");
    facts.apply(new StreamRecord("1", "INSERT", image)).await()
        .atMost(TIMEOUT);
  }

  private static void text(ObjectNode image, String name, String value) {
    image.putObject(name).put("S", value);
  }

  private void assertCorrelated(String start) {
    ExtLogRecord line = lines.getFirst();
    assertTrue(line.getFormattedMessage().startsWith(start),
        line.getFormattedMessage());
    assertEquals("w-1", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("correlation-9", line.getMdc(LogContext.OPERATION_ID));
    assertNull(MDC.get(LogContext.OPERATION_ID));
  }
}
