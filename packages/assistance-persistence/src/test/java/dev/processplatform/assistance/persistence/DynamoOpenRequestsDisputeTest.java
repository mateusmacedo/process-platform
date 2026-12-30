package dev.processplatform.assistance.persistence;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.ExtHandler;
import java.util.logging.Logger;
import java.util.logging.Handler;
import java.util.List;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.support.MovingClock;
import dev.processplatform.outbox.WriteDisputeLines;

class DynamoOpenRequestsDisputeTest {

  private final WriteDisputeLines disputes = mock(WriteDisputeLines.class);
  private final DynamoOpenRequests store = new DynamoOpenRequests(
      new MockedDynamo().client, new TableName("assistance"),
      new MovingClock(Scenario.NOW), disputes);

  @Test
  void writesTheDisputeLineOfTheSlotThatGaveUp() {
    store.gaveUp(Scenario.WORKSPACE, new SuggestionId("s-1"), 5);

    verify(disputes).ended(
        Map.of("workspaceId", "w-1", "suggestionId", "s-1"), 5, true);
  }

  @Test
  void warnsOfTheSlotThatStaysUntilItsDeadline() {
    List<ExtLogRecord> lines = new ArrayList<>();
    Handler capture = new ExtHandler() {
      @Override
      protected void doPublish(ExtLogRecord line) {
        lines.add(line);
      }
    };
    IllegalStateException cause = new IllegalStateException("fora do ar");
    Logger logger = Logger.getLogger(DynamoOpenRequests.class.getName());
    logger.addHandler(capture);

    store.keptUntilDeadline(Scenario.WORKSPACE, new SuggestionId("s-1"),
        cause);

    logger.removeHandler(capture);
    assertEquals(1, lines.size());
    ExtLogRecord line = lines.getFirst();
    assertEquals("suggestion_slot_kept workspaceId=w-1 suggestionId=s-1",
        line.getFormattedMessage());
    assertEquals("WARN", line.getLevel().getName());
    assertSame(cause, line.getThrown());
  }
}
