package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.consumer.CapturedLines;
import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.application.service.DeletedWorkspaces;
import dev.processplatform.board.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.board.core.application.service.OccurrencePorts;
import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.board.core.application.service.ReconcileWaitingOccurrences;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.RunScheduledAutomations;
import dev.processplatform.board.core.application.service.StubWorkspaceStatus;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import dev.processplatform.board.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.smallrye.mutiny.Uni;

/**
 * O workspace recusado, pelo relatório, e o sem resposta, pelo aviso, chegam do
 * núcleo ao log e à medida, sem relatório montado à mão.
 */
class DeletedWorkspaceReportTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");

  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final DeletedWorkspaces deleted = new DeletedWorkspaces(
      new InMemoryWorkspaceClosures(), status);

  private ReconcilerHandler reconciler() {
    CapacityWaits waits = mock(CapacityWaits.class);
    CapacityWait wait = new CapacityWait(new ColumnId("c-doing"),
        new RunId("r-1"), new CardId("card-1"),
        List.of(mock(CardMilestones.Request.class)),
        NOW.minus(Duration.ofHours(25)), NOW.minus(Duration.ofHours(1)),
        CapacityWait.State.WAITING);
    when(waits.all()).thenReturn(Uni.createFrom()
        .item(List.of(new CapacityWaits.Queued(WORKSPACE, BOARD, wait))));
    ReconcileWaitingOccurrences occurrences = mock(
        ReconcileWaitingOccurrences.class);
    when(occurrences.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileWaitingOccurrences.Report(0, List.of(), 0, 0)));
    return new ReconcilerHandler(JSON,
        new ReconcileCapacityWaits(mock(Boards.class), mock(Columns.class),
            mock(Cards.class), waits, CLOCK, deleted,
            WorkspaceRefusals.noticesOf(WorkspaceRefusals.CAPACITY)),
        occurrences);
  }

  private ScheduleSweepHandler sweeper() {
    return sweeper(WORKSPACE);
  }

  private ScheduleSweepHandler sweeper(WorkspaceId... workspaces) {
    return sweeper(deleted, workspaces);
  }

  private ScheduleSweepHandler sweeper(DeletedWorkspaces situation,
      WorkspaceId... workspaces) {
    List<ScheduledAutomation> due = new ArrayList<>();
    for (WorkspaceId workspace : workspaces) {
      due.add(new ScheduledAutomation(workspace, BOARD,
          new AutomationId("a-" + due.size()), NOW));
    }
    Automations automations = mock(Automations.class);
    when(automations.dueSchedules(any(), anyInt()))
        .thenReturn(Uni.createFrom().item(due));
    return new ScheduleSweepHandler(JSON,
        new RunScheduledAutomations(mock(Boards.class), mock(Cards.class),
            automations, mock(RunAutomations.class), CLOCK, situation,
            WorkspaceRefusals.noticesOf(WorkspaceRefusals.SCHEDULE)));
  }

  private interface Invocation {
    void run() throws IOException;
  }

  private static List<String> linesDuring(Invocation invocation)
      throws IOException {
    List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
    CapturedLines captured = new CapturedLines(lines);
    Logger logger = Logger.getLogger(WorkspaceRefusals.class.getName());
    logger.addHandler(captured);
    try {
      invocation.run();
    } finally {
      logger.removeHandler(captured);
    }
    return lines.stream().map(ExtLogRecord::getFormattedMessage).toList();
  }

  private static ByteArrayInputStream scheduled() {
    return new ByteArrayInputStream(
        "{\"source\":\"aws.events\"}".getBytes(StandardCharsets.UTF_8));
  }

  private static void assertMeasured(MeasureLines measures, String name,
      String effect) {
    assertEquals(1, measures.of(name).size());
    assertTrue(measures.of(name).getFirst().contains("\"" + effect + "\""));
  }

  private static void assertRefusalLine(List<String> lines, String effect) {
    assertTrue(lines.contains("Effect refused: workspace deleted effect="
        + effect + " workspaceId=w-1"));
  }

  private static void assertUnansweredLine(List<String> lines, String effect) {
    assertTrue(lines.contains(
        "Workspace status unavailable effect=" + effect + " workspaceId=w-1"));
  }

  @Test
  void theReconcilerLogsAndMeasuresTheDeletedWorkspace() throws IOException {
    status.deleted();

    try (MeasureLines measures = MeasureLines.capture()) {
      List<String> lines = linesDuring(() -> reconciler()
          .handleRequest(scheduled(), new ByteArrayOutputStream(), null));

      assertRefusalLine(lines, "capacity");
      assertMeasured(measures, "DeletedWorkspaceRefusals", "capacity");
    }
  }

  @Test
  void theReconcilerLogsAndMeasuresTheUnansweredStatus() throws IOException {
    status.unavailable();

    try (MeasureLines measures = MeasureLines.capture()) {
      List<String> lines = linesDuring(() -> reconciler()
          .handleRequest(scheduled(), new ByteArrayOutputStream(), null));

      assertUnansweredLine(lines, "capacity");
      assertMeasured(measures, "WorkspaceStatusUnavailable", "capacity");
    }
  }

  @Test
  void theSweepLogsAndMeasuresTheDeletedWorkspace() throws IOException {
    status.deleted();

    try (MeasureLines measures = MeasureLines.capture()) {
      List<String> lines = linesDuring(() -> sweeper()
          .handleRequest(scheduled(), new ByteArrayOutputStream(), null));

      assertRefusalLine(lines, "schedule");
      assertMeasured(measures, "DeletedWorkspaceRefusals", "schedule");
    }
  }

  @Test
  void theSweepLogsAndMeasuresTheUnansweredStatus() throws IOException {
    status.unavailable();

    try (MeasureLines measures = MeasureLines.capture()) {
      List<String> lines = linesDuring(() -> sweeper()
          .handleRequest(scheduled(), new ByteArrayOutputStream(), null));

      assertUnansweredLine(lines, "schedule");
      assertMeasured(measures, "WorkspaceStatusUnavailable", "schedule");
    }
  }

  @Test
  void theSweepAsksTheStatusOnceForEachWorkspaceOfEachRound()
      throws IOException {
    status.deleted();
    ScheduleSweepHandler sweeper = sweeper(WORKSPACE, WORKSPACE);

    sweeper.handleRequest(scheduled(), new ByteArrayOutputStream(), null);

    assertEquals(1, status.questions());

    sweeper.handleRequest(scheduled(), new ByteArrayOutputStream(), null);

    assertEquals(2, status.questions());
  }

  /**
   * WHY: a rodada lenta pode estourar o prazo, e o aviso de quem já não
   * respondeu não pode esperar o fim dela.
   */
  @Test
  void theSweepWarnsAboutTheUnansweredStatusBeforeAskingTheNextWorkspace()
      throws IOException {
    WorkspaceId slow = new WorkspaceId("w-2");
    List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
    List<String> seenByTheNextQuestion = new ArrayList<>();
    DeletedWorkspaces partly = new DeletedWorkspaces(
        new InMemoryWorkspaceClosures(), workspace -> {
          if (WORKSPACE.equals(workspace)) {
            return Uni.createFrom()
                .failure(new IllegalStateException("access fora"));
          }
          lines.forEach(
              line -> seenByTheNextQuestion.add(line.getFormattedMessage()));
          return Uni.createFrom().item(true);
        });
    CapturedLines captured = new CapturedLines(lines);
    Logger logger = Logger.getLogger(WorkspaceRefusals.class.getName());
    logger.addHandler(captured);
    try {
      sweeper(partly, WORKSPACE, slow).handleRequest(scheduled(),
          new ByteArrayOutputStream(), null);
    } finally {
      logger.removeHandler(captured);
    }

    assertUnansweredLine(seenByTheNextQuestion, "schedule");
  }

  @Test
  void theReconcilerCountsLogsAndMeasuresAMarkThatCannotBeRead()
      throws IOException {
    WorkspaceClosures closures = mock(WorkspaceClosures.class);
    when(closures.isClosed(any())).thenReturn(Uni.createFrom()
        .failure(new IllegalStateException("tabela fora")));
    StartOccurrences occurrences = mock(StartOccurrences.class);
    EventStartRequest request = mock(EventStartRequest.class);
    when(request.board()).thenReturn(BOARD);
    OccurrenceWait wait = mock(OccurrenceWait.class);
    when(wait.request()).thenReturn(request);
    when(wait.column()).thenReturn(new ColumnId("c-doing"));
    when(occurrences.all()).thenReturn(Uni.createFrom()
        .item(List.of(new StartOccurrences.Queued(WORKSPACE, wait))));
    when(occurrences.oldest(any(), any(), any()))
        .thenReturn(Uni.createFrom().item(wait));
    CapacityWaits waits = mock(CapacityWaits.class);
    when(waits.all()).thenReturn(Uni.createFrom().item(List.of()));
    DeletedWorkspaces unreadable = new DeletedWorkspaces(closures, status);
    ReconcilerHandler handler = new ReconcilerHandler(JSON,
        new ReconcileCapacityWaits(mock(Boards.class), mock(Columns.class),
            mock(Cards.class), waits, CLOCK, unreadable,
            WorkspaceRefusals.noticesOf(WorkspaceRefusals.CAPACITY)),
        new ReconcileWaitingOccurrences(
            new OccurrencePorts(mock(Boards.class), mock(Columns.class),
                mock(Cards.class), mock(Bindings.class), waits, occurrences,
                unreadable),
            () -> new CardId("card-9"), CLOCK,
            WorkspaceRefusals.noticesOf(WorkspaceRefusals.CARD)));
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    try (MeasureLines measures = MeasureLines.capture()) {
      List<String> lines = linesDuring(
          () -> handler.handleRequest(scheduled(), output, null));

      assertEquals(1, JSON.readTree(output.toByteArray()).path("occurrences")
          .path("failed").asInt());
      assertUnansweredLine(lines, "card");
      assertMeasured(measures, "WorkspaceStatusUnavailable", "card");
    }
    verify(occurrences, never()).drop(any(), any());
    verify(occurrences, never()).create(any(), any(), any());
  }
}
