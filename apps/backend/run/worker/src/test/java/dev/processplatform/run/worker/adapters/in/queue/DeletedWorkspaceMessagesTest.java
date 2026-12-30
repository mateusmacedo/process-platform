package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.smallrye.mutiny.Uni;

class DeletedWorkspaceMessagesTest {

  private static final Duration WAIT = Duration.ofSeconds(5);

  private final InboxMessage message = InboxMessage.parse(new ObjectMapper(),
      InboxSamples.event("workspace.deleted.v1", "evt-1"));

  @Test
  void acknowledgesLogsAndMeasuresTheRefusedMessage() {
    try (CapturedLog log = CapturedLog.of(DeletedWorkspaceMessages.class);
        MeasureLines measures = MeasureLines.capture()) {
      String answer = DeletedWorkspaceMessages.confirmed(
          Uni.createFrom().failure(RunError.workspaceDeleted()), message)
          .await().atMost(WAIT);

      assertEquals("refused=workspace-deleted", answer);
      assertEquals(List.of("Effect refused: workspace deleted effect=run"
          + " workspaceId=" + message.workspaceId()), log.messages());
      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
      assertTrue(measures.of("DeletedWorkspaceRefusals").getFirst()
          .contains("\"run\""));
    }
  }

  @Test
  void keepsTheOtherFailuresForTheNextDelivery() {
    Uni<String> handled = DeletedWorkspaceMessages.confirmed(
        Uni.createFrom().failure(new IllegalStateException("tabela")),
        message);

    assertThrows(IllegalStateException.class,
        () -> await(handled));
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(WAIT);
  }
}
