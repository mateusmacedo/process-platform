package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Logger;

import org.jboss.logging.MDC;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.consumer.CapturedLines;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.OccurrenceOutcome;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;

class OccurrenceLinesTest {

  static final String CORRELATION = "correlation-of-the-event";
  private static final String TITLE = "Compras: Pedido chegou";
  private static final String SECRET = "valor-que-ninguem-ve";
  private static final Logger LOGGER = Logger
      .getLogger(OccurrenceLines.class.getName());

  private final List<ExtLogRecord> lines = new ArrayList<>();
  private final Handler capture = new CapturedLines(lines);

  @BeforeEach
  void captureTheLines() {
    LOGGER.addHandler(capture);
  }

  @AfterEach
  void stopCapturing() {
    LOGGER.removeHandler(capture);
  }

  /** O desfecho de uma ocorrência que esperava vaga desde as 9 horas. */
  static OccurrenceOutcome outcome(Handling handling) {
    RunStartPoint start = RunStartPoint.byEvent("order",
        ProcessStart.Kind.MESSAGE, "def-order", Map.of("cliente", SECRET));
    EventStartRequest request = new EventStartRequest(new BoardId("b-1"),
        new BindingKey("purchases"), 2, new RunId("run-9"), TITLE,
        new EventOccurrence("b-1/purchases/order/1", start));
    return new OccurrenceOutcome(new WorkspaceId("w-9"),
        new OccurrenceWait(request, new ColumnId("c-doing"),
            Instant.parse("2026-12-26T09:00:00Z"),
            new Causation("evt-9", CORRELATION), ChainLink.person()),
        handling);
  }

  @Test
  void writesOneLinePerOccurrenceWithTheResult() {
    OccurrenceLines.handled(
        List.of(
            outcome(new Handling(Handling.Kind.APPLIED,
                "card created cardId=card-9")),
            outcome(new Handling(Handling.Kind.REFUSED, "column_removed"))));

    assertEquals(List.of(
        "Waiting occurrence handled occurrenceId=b-1/purchases/order/1"
            + " bindingKey=purchases result=APPLIED"
            + " detail=card created cardId=card-9"
            + " waitingSince=2026-12-26T09:00:00Z",
        "Waiting occurrence handled occurrenceId=b-1/purchases/order/1"
            + " bindingKey=purchases result=REFUSED detail=column_removed"
            + " waitingSince=2026-12-26T09:00:00Z"),
        lines.stream().map(ExtLogRecord::getFormattedMessage).toList());
  }

  @Test
  void carriesTheKeysOfTheOccurrence() {
    OccurrenceLines
        .handled(List.of(outcome(new Handling(Handling.Kind.IGNORED, "none"))));

    ExtLogRecord line = lines.getFirst();
    assertEquals("w-9", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("run-9", line.getMdc(LogContext.RUN_ID));
    assertEquals("b-1", line.getMdc(LogContext.BOARD_ID));
    assertEquals(CORRELATION, line.getMdc(LogContext.OPERATION_ID));
    assertNull(MDC.get(LogContext.RUN_ID));
  }

  @Test
  void neverWritesTheTitleOrTheValuesOfTheEvent() {
    OccurrenceLines
        .handled(List.of(outcome(new Handling(Handling.Kind.IGNORED, "none"))));

    String line = lines.getFirst().getFormattedMessage();
    assertFalse(line.contains(TITLE));
    assertFalse(line.contains(SECRET));
  }

  @Test
  void writesNothingWithoutOccurrences() {
    OccurrenceLines.handled(List.of());

    assertEquals(List.of(), lines);
  }
}
