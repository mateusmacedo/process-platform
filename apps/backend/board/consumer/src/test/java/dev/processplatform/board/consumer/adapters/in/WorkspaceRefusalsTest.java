package dev.processplatform.board.consumer.adapters.in;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.consumer.CapturedLines;
import dev.processplatform.board.core.application.service.WorkspaceStatusUnanswered;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;

class WorkspaceRefusalsTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
  private final CapturedLines captured = new CapturedLines(lines);
  private final Logger logger = Logger
      .getLogger(WorkspaceRefusals.class.getName());
  private MeasureLines measures;

  @BeforeEach
  void capture() {
    logger.addHandler(captured);
    measures = MeasureLines.capture();
  }

  @AfterEach
  void release() {
    logger.removeHandler(captured);
    measures.close();
  }

  private JsonNode onlyMeasure(String metric) throws Exception {
    List<String> found = measures.of(metric);
    assertEquals(1, found.size());
    return JSON.readTree(found.getFirst());
  }

  @Test
  void logsAndMeasuresTheRefusalOfEachEffect() throws Exception {
    WorkspaceRefusals.refused(WorkspaceRefusals.SCHEDULE, "w-1");

    assertEquals("Effect refused: workspace deleted effect=schedule"
        + " workspaceId=w-1", lines.getFirst().getFormattedMessage());
    assertEquals("schedule", onlyMeasure("DeletedWorkspaceRefusals")
        .path("effect").asText());
  }

  @Test
  void logsAndMeasuresTheQuestionThatHadNoAnswer() throws Exception {
    WorkspaceRefusals.unanswered(WorkspaceRefusals.CARD,
        new WorkspaceStatusUnanswered(new WorkspaceId("w-1"),
            new IllegalStateException("access fora")));

    assertEquals("Workspace status unavailable effect=card workspaceId=w-1",
        lines.getFirst().getFormattedMessage());
    assertTrue(lines.getFirst().getThrown() instanceof IllegalStateException);
    assertEquals("card", onlyMeasure("WorkspaceStatusUnavailable")
        .path("effect").asText());
  }
}
