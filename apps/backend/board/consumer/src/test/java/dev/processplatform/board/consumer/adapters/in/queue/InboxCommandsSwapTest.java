package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.Delivery;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.SwapCardRun;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class InboxCommandsSwapTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final Delivery DELIVERY = new Delivery(
      new WorkspaceId("w-legal"), new IdempotencyKey("evt-1"),
      "correlation-1");

  private final SwapCardRun swapCardRun = mock(SwapCardRun.class);
  private final InboxCommands inbox = new InboxCommands(
      mock(ApplyMilestone.class), mock(CloseCardRun.class),
      mock(ReleaseDelegatedSteps.class), mock(FinishDelegatedCard.class),
      AutomationRunsStub.none(), null, swapCardRun, ShutDownStub.none());

  private static InboxMessage swapRequest(String toVersion) {
    ObjectNode body = JSON.createObjectNode().put("cardId", "card-7")
        .put("fromRunId", "run-1").put("toRunId", "run-2")
        .put("processId", "p-contrato").put("toVersion", toVersion)
        .put("migrationId", "mig-1");
    body.putArray("milestoneKeys").add("review").add("approve");
    return new InboxMessage("msg-1", "card.run-swap-requested.v1", "evt-1",
        "w-legal", "correlation-1", body);
  }

  @Test
  void swapsTheReservationWithTheRequestedVersionAndMilestones() {
    when(swapCardRun.execute(any())).thenReturn(Uni.createFrom()
        .item(new Handling(Handling.Kind.APPLIED, "swapped")));

    Handling handling = inbox.apply(swapRequest("3")).await()
        .atMost(PATIENCE);

    assertEquals(Handling.Kind.APPLIED, handling.kind());
    verify(swapCardRun).execute(new SwapCardRun.Command(DELIVERY,
        new CardRunning.Swap(new CardId("card-7"), new RunId("run-1"),
            new RunId("run-2"), new ProcessVersionRef("p-contrato", 3),
            "mig-1"),
        List.of("review", "approve")));
  }

  @Test
  void failsAVersionThatIsNotANumber() {
    assertThrows(InboxCommands.MalformedMessage.class,
        () -> inbox.apply(swapRequest("três")).await().atMost(PATIENCE));
  }
}
