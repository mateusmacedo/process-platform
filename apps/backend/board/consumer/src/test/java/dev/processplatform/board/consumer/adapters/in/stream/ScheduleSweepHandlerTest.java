package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.application.service.RunScheduledAutomations;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Outcome;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Report;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.ScheduleRun;
import dev.processplatform.board.core.domain.model.AutomationId;
import io.smallrye.mutiny.Uni;

class ScheduleSweepHandlerTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final RunScheduledAutomations sweep = mock(
      RunScheduledAutomations.class);
  private final ScheduleSweepHandler handler = new ScheduleSweepHandler(JSON,
      sweep);

  @Test
  void answersTheSummaryOfTheSweep() throws IOException {
    when(sweep.execute(ScheduleSweepHandler.SCHEDULES_PER_RUN)).thenReturn(
        Uni.createFrom().item(new Report(List.of(
            run(Outcome.RAN, true), run(Outcome.LOST_RACE, false),
            run(Outcome.FAILED, false)))));

    JsonNode body = handled();

    assertEquals(3, body.get("found").asInt());
    assertEquals(1, body.get("ran").asInt());
    assertEquals(1, body.get("lostRace").asInt());
    assertEquals(1, body.get("failed").asInt());
    assertEquals(1, body.get("truncated").asInt());
    assertFalse(body.get("stopped").asBoolean());
  }

  @Test
  void countsAndMeasuresTheScheduleOfADeletedWorkspace()
      throws IOException {
    WorkspaceId deleted = new WorkspaceId("w-1");
    when(sweep.execute(ScheduleSweepHandler.SCHEDULES_PER_RUN)).thenReturn(
        Uni.createFrom().item(new Report(List.of(
            new ScheduleRun(new AutomationId("a-1"),
                Instant.parse("2026-12-17T16:00:00Z"),
                Outcome.WORKSPACE_DELETED, 0, false, List.of(),
                Optional.empty(), Optional.of(deleted)),
            new ScheduleRun(new AutomationId("a-2"),
                Instant.parse("2026-12-17T16:00:00Z"), Outcome.FAILED, 0,
                false, List.of(), Optional.empty())))));

    try (MeasureLines measures = MeasureLines.capture()) {
      JsonNode body = handled();

      assertEquals(1, body.get("workspaceDeleted").asInt());
      assertEquals("schedule", JSON.readTree(measures
          .of("DeletedWorkspaceRefusals").getFirst()).path("effect").asText());
    }
  }

  @Test
  void stopsWithoutFailingTheInvocation() throws IOException {
    when(sweep.execute(ScheduleSweepHandler.SCHEDULES_PER_RUN)).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("fora do ar")));

    JsonNode body = handled();

    assertTrue(body.get("stopped").asBoolean());
  }

  @Test
  void requiresTheMapperAndTheUseCase() {
    assertThrows(NullPointerException.class,
        () -> new ScheduleSweepHandler(null, sweep));
    assertThrows(NullPointerException.class,
        () -> new ScheduleSweepHandler(JSON, null));
  }

  private JsonNode handled() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(new byte[0]), output, null);
    return JSON.readTree(output.toByteArray());
  }

  private static ScheduleRun run(Outcome outcome, boolean truncated) {
    return new ScheduleRun(new AutomationId("a-1"),
        Instant.parse("2026-12-17T16:00:00Z"), outcome, 0, truncated, List.of(),
        Optional.empty());
  }
}
