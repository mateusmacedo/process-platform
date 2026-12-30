package dev.processplatform.run.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;

class LoggedCheckReportsTest {

  private static final class Lines extends ExtHandler {

    private final List<String> messages = new CopyOnWriteArrayList<>();

    @Override
    protected void doPublish(ExtLogRecord line) {
      messages
          .add(line.getLevel().getName() + " " + line.getFormattedMessage());
    }
  }

  private final List<String> measures = new ArrayList<>();
  private final LoggedCheckReports reports = new LoggedCheckReports(
      new MetricLines("run",
          Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC),
          measures::add));
  private final Lines lines = new Lines();
  private final Logger logger = Logger
      .getLogger(LoggedCheckReports.class.getName());

  @BeforeEach
  void capture() {
    logger.addHandler(lines);
  }

  @AfterEach
  void release() {
    logger.removeHandler(lines);
  }

  @Test
  void warnsAboutTheRefusalWithoutAMeasureOfItsOwn() {
    reports.refused(new WorkspaceId("w-1"), new RunId("r-1"),
        new IncidentId("incident-1"), 2);

    assertEquals(List.of("WARN Field check refused workspaceId=w-1 runId=r-1"
        + " incidentId=incident-1 fields=2"), lines.messages);
    assertEquals(List.of(), measures);
  }

  @Test
  void warnsAboutTheExceptionAndCountsTheFieldsItPassed() {
    reports.overridden(new WorkspaceId("w-1"), new RunId("r-1"),
        new IncidentId("incident-1"), 2);

    assertEquals(List.of("WARN Field check overridden workspaceId=w-1 runId=r-1"
        + " incidentId=incident-1 fields=2"), lines.messages);
    assertEquals(1, measures.size());
    assertTrue(measures.get(0).contains("\"FieldCheckOverrides\":2"),
        measures.get(0));
    assertTrue(measures.get(0).contains("\"workspaceId\":\"w-1\""),
        measures.get(0));
  }
}
