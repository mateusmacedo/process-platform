package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jboss.logging.MDC;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** A linha e a medida de cada gravação que se repetiu pela disputa. */
class WriteDisputeLinesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Logger LOGGER = Logger
      .getLogger(WriteDisputeLines.class.getName());
  private static final Map<String, String> CARD = Map.of(
      LogContext.WORKSPACE_ID, "w-1", LogContext.CARD_ID, "c-1",
      LogContext.OPERATION_ID, "req-1");

  private final List<String> measures = new ArrayList<>();
  private final List<ExtLogRecord> lines = new ArrayList<>();
  private final Handler capture = new CapturedLines(lines);
  private final Level before = LOGGER.getLevel();
  private final WriteDisputeLines disputes = new WriteDisputeLines(
      new MetricLines("board-consumer", Clock.systemUTC(), measures::add));

  /** WHY: fora do Quarkus a categoria não tem nível, e o INFO não chegaria. */
  @BeforeEach
  void captureTheLines() {
    LOGGER.setLevel(Level.INFO);
    LOGGER.addHandler(capture);
  }

  @AfterEach
  void stopCapturing() {
    LOGGER.removeHandler(capture);
    LOGGER.setLevel(before);
    LogContext.clear();
  }

  @Test
  void tellsOnceTheRepeatedWriteWithItsKeys() {
    disputes.ended(CARD, 2, false);

    assertEquals(1, lines.size());
    ExtLogRecord line = lines.getFirst();
    assertEquals("Write disputed by another request attempts=2 gaveUp=false",
        line.getFormattedMessage());
    assertEquals("INFO", line.getLevel().getName());
    assertEquals("w-1", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("c-1", line.getMdc(LogContext.CARD_ID));
    assertEquals("req-1", line.getMdc(LogContext.OPERATION_ID));
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
  }

  @Test
  void warnsWhenTheWriterGaveUp() {
    disputes.ended(CARD, 3, true);

    ExtLogRecord line = lines.getFirst();
    assertEquals("Write disputed by another request attempts=3 gaveUp=true",
        line.getFormattedMessage());
    assertEquals("WARN", line.getLevel().getName());
  }

  @Test
  void tellsNothingWhenTheFirstWriteWasAccepted() {
    disputes.ended(CARD, 1, false);

    assertEquals(List.of(), lines);
    assertEquals(List.of(), measures);
  }

  @Test
  void writesInTheTextTheIdsThatAreNotKeysOfTheLog() {
    disputes.ended(Map.of(LogContext.WORKSPACE_ID, "w-1", LogContext.TASK_ID,
        "t-1", "noteId", "n-1", "fileId", "f-1"), 2, false);

    ExtLogRecord line = lines.getFirst();
    assertEquals("Write disputed by another request attempts=2 gaveUp=false"
        + " fileId=f-1 noteId=n-1", line.getFormattedMessage());
    assertEquals("w-1", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("t-1", line.getMdc(LogContext.TASK_ID));
    assertNull(line.getMdc(LogContext.OPERATION_ID));
  }

  @Test
  void givesBackTheKeysThatWereInPlace() {
    LogContext.fill(Map.of(LogContext.CARD_ID, "card-of-the-message",
        LogContext.RUN_ID, "r-1"));

    disputes.ended(CARD, 2, false);

    assertEquals("c-1", lines.getFirst().getMdc(LogContext.CARD_ID));
    assertEquals("card-of-the-message", MDC.get(LogContext.CARD_ID));
    assertEquals("r-1", MDC.get(LogContext.RUN_ID));
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
  }

  @Test
  void countsEachDisputeWithTheAttemptsAndTheOutcome() throws Exception {
    disputes.ended(CARD, 3, true);

    assertEquals(1, measures.size());
    JsonNode measure = JSON.readTree(measures.getFirst());
    JsonNode metric = measure.path("_aws").path("CloudWatchMetrics").get(0);
    assertEquals("WriteDisputes",
        metric.path("Metrics").get(0).path("Name").asText());
    assertEquals("Count", metric.path("Metrics").get(0).path("Unit").asText());
    assertEquals(1, measure.path("WriteDisputes").asInt());
    assertEquals("3", measure.path("attempts").asText());
    assertEquals("true", measure.path("gaveUp").asText());
    assertEquals("board", measure.path("Service").asText());
  }

  @Test
  void needsTheMeasuresAndTakesTheOnesOfTheApplication() {
    assertThrows(NullPointerException.class,
        () -> new WriteDisputeLines(null));
    assertDoesNotThrow(
        () -> WriteDisputeLines.ofThisApplication().ended(CARD, 2, false));
  }

  private static final class CapturedLines extends ExtHandler {

    private final List<ExtLogRecord> lines;

    CapturedLines(List<ExtLogRecord> lines) {
      this.lines = lines;
    }

    @Override
    protected void doPublish(ExtLogRecord line) {
      line.copyMdc();
      lines.add(line);
    }
  }
}
