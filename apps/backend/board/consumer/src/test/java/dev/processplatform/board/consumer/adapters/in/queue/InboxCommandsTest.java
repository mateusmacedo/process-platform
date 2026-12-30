package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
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
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.RunCause;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.TaskAction;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class InboxCommandsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final Handling DONE = new Handling(Handling.Kind.APPLIED,
      "ok");
  private static final Delivery DELIVERY = new Delivery(
      new WorkspaceId("w-legal"), new IdempotencyKey("evt-1"),
      "correlation-1");

  private final ApplyMilestone applyMilestone = mock(ApplyMilestone.class);
  private final CloseCardRun closeCardRun = mock(CloseCardRun.class);
  private final ReleaseDelegatedSteps releaseDelegatedSteps = mock(
      ReleaseDelegatedSteps.class);
  private final FinishDelegatedCard finishDelegatedCard = mock(
      FinishDelegatedCard.class);
  private final InboxCommands inbox = new InboxCommands(applyMilestone,
      closeCardRun, releaseDelegatedSteps, finishDelegatedCard,
      AutomationRunsStub.none(), null, null, ShutDownStub.none());

  @BeforeEach
  void answerEveryCommand() {
    Uni<Handling> done = Uni.createFrom().item(DONE);
    when(applyMilestone.execute(any())).thenReturn(done);
    when(closeCardRun.execute(any())).thenReturn(done);
    when(releaseDelegatedSteps.execute(any())).thenReturn(done);
    when(finishDelegatedCard.execute(any())).thenReturn(done);
  }

  private static InboxMessage message(String type, ObjectNode body) {
    return new InboxMessage("msg-1", type, "evt-1", "w-legal",
        "correlation-1", body);
  }

  private Handling apply(InboxMessage message) {
    return inbox.apply(message).await().atMost(PATIENCE);
  }

  @Test
  void appliesTheMilestoneRequestedByTheRun() {
    apply(message("card.milestone-requested.v1", JSON.createObjectNode()
        .put("runId", "run-1").put("cardId", "card-7")
        .put("milestone", "Aprovado")));

    verify(applyMilestone).execute(new ApplyMilestone.Command(DELIVERY,
        new RunId("run-1"), new CardId("card-7"), "Aprovado"));
  }

  private Handling closeRun() {
    return apply(message("run.closed.v1", JSON.createObjectNode()
        .put("runId", "run-1").put("cardId", "card-7")
        .put("cause", "cancelled")));
  }

  @Test
  void closesTheRunOnTheCardAndOnTheDelegatedChildren() {
    assertEquals(new Handling(Handling.Kind.APPLIED,
        "owner: ok; children: ok"), closeRun());

    verify(closeCardRun).execute(new CloseCardRun.Command(DELIVERY,
        new RunId("run-1"), new CardId("card-7"), RunCause.CANCELLED));
    verify(releaseDelegatedSteps).execute(new ReleaseDelegatedSteps.Command(
        DELIVERY, new RunId("run-1"), new CardId("card-7"),
        RunCause.CANCELLED));
  }

  @Test
  void reportsTheClosingAsAppliedWhenOnlyTheChildrenChanged() {
    when(closeCardRun.execute(any())).thenReturn(Uni.createFrom()
        .item(new Handling(Handling.Kind.IGNORED, "no run")));

    assertEquals(Handling.Kind.APPLIED, closeRun().kind());
  }

  @Test
  void reportsTheClosingAsTheOwnerWhenNoChildChanged() {
    Handling none = new Handling(Handling.Kind.IGNORED, "none");
    when(closeCardRun.execute(any())).thenReturn(Uni.createFrom().item(none));
    when(releaseDelegatedSteps.execute(any()))
        .thenReturn(Uni.createFrom().item(none));

    assertEquals(Handling.Kind.IGNORED, closeRun().kind());
  }

  @Test
  void finishesTheChildOfADecidedTask() {
    apply(message("task.decided.v1", JSON.createObjectNode()
        .put("taskId", "run-1.token-3").put("action", "choose")));

    verify(finishDelegatedCard).execute(new FinishDelegatedCard.Command(
        DELIVERY, new TaskId("run-1.token-3"), TaskAction.CHOOSE));
  }

  @Test
  void tellsWhetherTheRaisedExceptionEndsTheStep() {
    apply(message("task.decided.v1", JSON.createObjectNode()
        .put("taskId", "run-1.token-3").put("action", "raise")
        .put("interrupting", false)));

    verify(finishDelegatedCard).execute(new FinishDelegatedCard.Command(
        DELIVERY, new TaskId("run-1.token-3"), TaskAction.RAISE, false));
  }

  @Test
  void failsAMessageOfATypeTheBoardDoesNotConsume() {
    assertThrows(InboxCommands.MalformedMessage.class,
        () -> apply(message("card.moved.v1", JSON.createObjectNode())));
  }

  @Test
  void failsABodyWithoutTheValuesTheSchemaRequires() {
    InboxMessage closedWithoutRun = message("run.closed.v1",
        JSON.createObjectNode().put("cause", "completed"));

    assertThrows(InboxCommands.MalformedMessage.class,
        () -> apply(message("card.milestone-requested.v1", JSON
            .createObjectNode().put("runId", "run-1").put("cardId", "c"))));
    assertThrows(InboxCommands.MalformedMessage.class,
        () -> apply(message("run.closed.v1", JSON.createObjectNode()
            .put("runId", "run-1").put("cardId", "c").put("cause", "x"))));
    assertThrows(InboxCommands.MalformedMessage.class,
        () -> apply(message("task.decided.v1", JSON.createObjectNode()
            .put("taskId", "run-1.token-3").put("action", "skip"))));
    assertThrows(IllegalArgumentException.class,
        () -> apply(closedWithoutRun));
  }
}
