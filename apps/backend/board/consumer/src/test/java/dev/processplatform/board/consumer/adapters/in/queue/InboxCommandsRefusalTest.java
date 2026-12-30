package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.WorkspaceStatusUnanswered;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.smallrye.mutiny.Uni;

class InboxCommandsRefusalTest {

  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final InboxMessage REQUEST = new InboxMessage("msg-1",
      "card.create-requested.v1", "evt-1", "w-1", "corr-1",
      new ObjectMapper().createObjectNode());

  private final CardCreations cardCreations = mock(CardCreations.class);
  private final InboxCommands inbox = new InboxCommands(
      mock(ApplyMilestone.class), mock(CloseCardRun.class),
      mock(ReleaseDelegatedSteps.class), mock(FinishDelegatedCard.class),
      AutomationRunsStub.none(), cardCreations, null, ShutDownStub.none());

  @Test
  void measuresTheCardRefusedInADeletedWorkspace() {
    when(cardCreations.fromIntegration(any())).thenReturn(Uni.createFrom()
        .item(new Handling(Handling.Kind.REFUSED,
            Handling.WORKSPACE_DELETED)));

    try (MeasureLines measures = MeasureLines.capture()) {
      inbox.apply(REQUEST).await().atMost(PATIENCE);

      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
      assertTrue(measures.of("DeletedWorkspaceRefusals").getFirst()
          .contains("\"card\""));
    }
  }

  @Test
  void failsAndMeasuresTheCardWhenTheSituationIsUnknown() {
    when(cardCreations.fromIntegration(any())).thenReturn(Uni.createFrom()
        .failure(new WorkspaceStatusUnanswered(new WorkspaceId("w-1"),
            new IllegalStateException("access fora"))));

    try (MeasureLines measures = MeasureLines.capture()) {
      Uni<Handling> handled = inbox.apply(REQUEST);

      assertThrows(WorkspaceStatusUnanswered.class,
          () -> await(handled));
      assertEquals(1, measures.of("WorkspaceStatusUnavailable").size());
      assertTrue(measures.of("WorkspaceStatusUnavailable").getFirst()
          .contains("\"card\""));
    }
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }
}
