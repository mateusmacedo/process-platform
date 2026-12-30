package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.CardId;
import io.smallrye.mutiny.Uni;

class InboxCommandsAutomationTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final CloseCardRun close = mock(CloseCardRun.class);
  private final ReleaseDelegatedSteps release = mock(
      ReleaseDelegatedSteps.class);
  private final FinishDelegatedCard finish = mock(FinishDelegatedCard.class);
  private final RunAutomations runs = mock(RunAutomations.class);
  private final InboxCommands inbox = new InboxCommands(
      mock(ApplyMilestone.class), close, release, finish, runs, null, null,
      ShutDownStub.none());

  @BeforeEach
  void answerTheCommands() {
    when(close.execute(any())).thenReturn(Uni.createFrom().item(
        new Handling(Handling.Kind.APPLIED, "owner")));
    when(release.execute(any())).thenReturn(Uni.createFrom().item(
        new Handling(Handling.Kind.IGNORED, "children")));
    when(finish.execute(any())).thenReturn(Uni.createFrom().item(
        new Handling(Handling.Kind.APPLIED, "finished")));
    when(runs.execute(any(), any())).thenReturn(
        Uni.createFrom().item(List.<AutomationExecution>of()));
  }

  @Test
  void aClosedRunRunsTheAutomationsOfItsCard() {
    inbox.apply(message("run.closed.v1", 3, Optional.of("auto-9"),
        JSON.createObjectNode().put("runId", "run-1").put("cardId", "card-7")
            .put("cause", "cancelled")))
        .await().indefinitely();

    RunAutomations.Trigger trigger = captured().trigger();
    assertEquals("run.closed", trigger.type());
    assertEquals(3, trigger.depth());
    assertEquals(Optional.of("auto-9"), trigger.automationId());
    assertEquals(Optional.of(new CardId("card-7")), trigger.card());
  }

  @Test
  void aCompletedRunReleasesTheCardBeforeItsAutomationsRun() {
    inbox.apply(message("run.closed.v1", 0, Optional.empty(),
        JSON.createObjectNode().put("runId", "run-1").put("cardId", "card-7")
            .put("cause", "completed")))
        .await().indefinitely();

    InOrder order = inOrder(close, release, runs);
    order.verify(close).execute(any());
    order.verify(release).execute(any());
    order.verify(runs).execute(any(), any());
    assertEquals(Optional.of("completed"), captured().trigger().cause());
  }

  @Test
  void aDecidedTaskRunsTheAutomationsOfTheCardThatDelegatedIt() {
    when(runs.delegatedCard(any(), any())).thenReturn(
        Uni.createFrom().item(Optional.of(new CardId("card-4"))));

    inbox.apply(message("task.decided.v1", 0, Optional.empty(),
        JSON.createObjectNode().put("taskId", "run-1.token-3")
            .put("action", "choose")))
        .await().indefinitely();

    RunAutomations.Trigger trigger = captured().trigger();
    assertEquals("task.decided", trigger.type());
    assertEquals(Optional.of(new CardId("card-4")), trigger.card());
  }

  @Test
  void aDecidedTaskWithoutADelegationRunsNothing() {
    when(runs.delegatedCard(any(), any())).thenReturn(
        Uni.createFrom().item(Optional.empty()));

    inbox.apply(message("task.decided.v1", 0, Optional.empty(),
        JSON.createObjectNode().put("taskId", "run-1.token-3")
            .put("action", "choose")))
        .await().indefinitely();

    verify(runs, never()).execute(any());
  }

  private RunAutomations.Command captured() {
    ArgumentCaptor<RunAutomations.Command> captor = ArgumentCaptor
        .forClass(RunAutomations.Command.class);
    verify(runs).execute(captor.capture(), any());
    return captor.getValue();
  }

  private static InboxMessage message(String type, int depth,
      Optional<String> automation, ObjectNode body) {
    return new InboxMessage("msg-1", type, "evt-1", "w-legal", "corr-1", 0,
        Optional.of(Instant.parse("2026-12-17T10:00:00Z")), body, depth,
        automation);
  }
}
