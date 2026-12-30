package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;

/**
 * As chaves de correlação no log, as medidas EMF e a revisão da execução que
 * a mensagem leva até o caso de uso.
 */
class CommandsHandlerObservabilityTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-15T12:00:05Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final String MILESTONE = "card.milestone-requested.v1";

  private final List<String> lines = new ArrayList<>();
  private final MetricLines metrics = new MetricLines("board-consumer", CLOCK,
      lines::add);
  private final Map<String, Object> seen = new HashMap<>();

  private CommandsHandler handlerAnswering(Handling.Kind kind) {
    return new CommandsHandler(JSON, message -> {
      for (String key : List.of(LogContext.WORKSPACE_ID, LogContext.CARD_ID,
          LogContext.RUN_ID, LogContext.OPERATION_ID)) {
        seen.put(key, MDC.get(key));
      }
      return Uni.createFrom().item(new Handling(kind, "moved"));
    }, metrics, CLOCK);
  }

  private static ObjectNode event(String type, String occurredAt) {
    ObjectNode event = JSON.createObjectNode();
    event.put("detail-type", type);
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", "evt-1");
    detail.put("workspaceId", "w-legal");
    detail.put("correlationId", "correlation-1");
    detail.put("aggregateVersion", 9);
    if (occurredAt != null) {
      detail.put("occurredAt", occurredAt);
    }
    detail.putObject("body").put("runId", "run-1").put("cardId", "card-7")
        .put("milestone", "Aprovado");
    return event;
  }

  private static void handle(CommandsHandler handler, ObjectNode event)
      throws IOException {
    ObjectNode batch = JSON.createObjectNode();
    batch.putArray("Records").addObject().put("messageId", "msg-1")
        .put("body", event.toString());
    handler.handleRequest(new ByteArrayInputStream(
        batch.toString().getBytes(StandardCharsets.UTF_8)),
        new ByteArrayOutputStream(), null);
  }

  private List<JsonNode> metricsNamed(String name) throws IOException {
    List<JsonNode> found = new ArrayList<>();
    for (String line : lines) {
      JsonNode metric = JSON.readTree(line);
      if (metric.has(name)) {
        found.add(metric);
      }
    }
    return found;
  }

  @Test
  void appliesTheMessageWithItsCorrelationKeysInTheMdc() throws IOException {
    handle(handlerAnswering(Handling.Kind.APPLIED),
        event(MILESTONE, "2026-12-15T12:00:00Z"));

    assertEquals("w-legal", seen.get(LogContext.WORKSPACE_ID));
    assertEquals("card-7", seen.get(LogContext.CARD_ID));
    assertEquals("run-1", seen.get(LogContext.RUN_ID));
    assertEquals("correlation-1", seen.get(LogContext.OPERATION_ID));
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
  }

  @Test
  void measuresTheAgeOfTheMessageAndTheDelayUntilTheCardChanged()
      throws IOException {
    handle(handlerAnswering(Handling.Kind.APPLIED),
        event(MILESTONE, "2026-12-15T12:00:00Z"));

    JsonNode age = metricsNamed("MessageAge").get(0);
    assertEquals(5000, age.path("MessageAge").asLong());
    assertEquals(MILESTONE, age.path("messageType").asText());
    assertEquals("Milliseconds", age.path("_aws").path("CloudWatchMetrics")
        .get(0).path("Metrics").get(0).path("Unit").asText());
    JsonNode delay = metricsNamed("MilestoneToCardDelay").get(0);
    assertEquals(5000, delay.path("MilestoneToCardDelay").asLong());
    assertEquals("board", delay.path("Service").asText());
  }

  @Test
  void leavesTheDelayOutWhenTheBoardRefusedTheMilestone() throws IOException {
    handle(handlerAnswering(Handling.Kind.REFUSED),
        event(MILESTONE, "2026-12-15T12:00:00Z"));
    handle(handlerAnswering(Handling.Kind.APPLIED),
        event("run.closed.v1", "2026-12-15T12:00:00Z"));

    assertEquals(List.of(), metricsNamed("MilestoneToCardDelay"));
    assertEquals(2, metricsNamed("MessageAge").size());
  }

  @Test
  void measuresNothingWithoutTheInstantOfTheFact() throws IOException {
    handle(handlerAnswering(Handling.Kind.APPLIED), event(MILESTONE, null));
    handle(handlerAnswering(Handling.Kind.APPLIED),
        event(MILESTONE, "yesterday"));

    assertEquals(List.of(), lines);
  }

  @Test
  void readsTheRevisionAndTheInstantOfTheEnvelope() {
    InboxMessage message = InboxMessage
        .of("msg-1", event(MILESTONE, "2026-12-15T12:00:00Z")).orElseThrow();

    assertEquals(9, message.aggregateVersion());
    assertEquals(Optional.of(Instant.parse("2026-12-15T12:00:00Z")),
        message.occurredAt());
  }

  @Test
  void takesTheRevisionOfTheRunToTheMilestone() {
    ApplyMilestone applyMilestone = mock(ApplyMilestone.class);
    when(applyMilestone.execute(any())).thenReturn(Uni.createFrom()
        .item(new Handling(Handling.Kind.APPLIED, "moved")));
    InboxCommands inbox = new InboxCommands(applyMilestone,
        mock(CloseCardRun.class), mock(ReleaseDelegatedSteps.class),
        mock(FinishDelegatedCard.class), AutomationRunsStub.none(), null, null,
        ShutDownStub.none());

    inbox.apply(InboxMessage.of("msg-1", event(MILESTONE, null))
        .orElseThrow()).await().indefinitely();

    ArgumentCaptor<ApplyMilestone.Command> sent = ArgumentCaptor
        .forClass(ApplyMilestone.Command.class);
    verify(applyMilestone).execute(sent.capture());
    assertEquals(9, sent.getValue().runVersion());
  }
}
