package dev.processplatform.board.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.DeletedWorkspaces;
import dev.processplatform.board.core.application.service.Delivery;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.StubWorkspaceStatus;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;

/**
 * A ligação de produção confere o workspace: cada caso de uso montado pela raiz
 * de composição não toca as portas quando o workspace foi excluído.
 */
class DeletedWorkspaceWiringTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId COLUMN = new ColumnId("c-doing");

  private final UseCases useCases = new UseCases();
  private final Boards boards = mock(Boards.class);
  private final Columns columns = mock(Columns.class);
  private final Cards cards = mock(Cards.class);
  private final Bindings bindings = mock(Bindings.class);
  private final CapacityWaits waits = mock(CapacityWaits.class);
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final DeletedWorkspaces deleted = useCases
      .deletedWorkspaces(closures, status);

  private void mark() {
    closures.record(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", NOW)).await().atMost(WAIT);
  }

  @Test
  void theStreamAdmissionDoesNotTouchAMarkedWorkspace() {
    mark();

    useCases.admitCapacityWaits(boards, columns, cards, waits, CLOCK, deleted)
        .execute(AdmitCapacityWaits.Command.inBoard(WORKSPACE, BOARD, COLUMN))
        .await().atMost(WAIT);

    verifyNoInteractions(boards, columns, cards, waits);
  }

  @Test
  void theReconcilerSkipsAWorkspaceTheAccessSaysIsDeleted() {
    CapacityWait wait = new CapacityWait(COLUMN, new RunId("r-1"),
        new CardId("card-1"), List.of(mock(CardMilestones.Request.class)),
        NOW.minus(Duration.ofHours(25)), NOW.minus(Duration.ofHours(1)),
        CapacityWait.State.WAITING);
    when(waits.all()).thenReturn(Uni.createFrom()
        .item(List.of(new CapacityWaits.Queued(WORKSPACE, BOARD, wait))));
    status.deleted();

    ReconcileCapacityWaits.Report report = useCases
        .reconcileCapacityWaits(boards, columns, cards, waits, CLOCK, deleted)
        .execute().await().atMost(WAIT);

    assertEquals(0, report.admitted());
    assertEquals(0, report.expired());
    verifyNoInteractions(boards, columns, cards);
  }

  @Test
  void theCardFromAnIntegrationIsRefused() {
    status.deleted();
    CreateCardFromIntegration.Command command = new CreateCardFromIntegration.Command(
        WORKSPACE, BOARD, COLUMN,
        "integration-1", "sender-1", "Pedido", null, "correlation-1");

    Handling handling = useCases
        .createCardFromIntegration(boards, columns, cards, bindings, CLOCK,
            deleted)
        .execute(command).await().atMost(WAIT);

    assertEquals(Handling.WORKSPACE_DELETED, handling.detail());
    verifyNoInteractions(boards, columns, cards, bindings);
  }

  @Test
  void theCardFromAnEventStartIsRefused() {
    status.deleted();
    Delivery delivery = mock(Delivery.class);
    when(delivery.workspace()).thenReturn(WORKSPACE);
    CreateCardForEventStart.Command command = mock(
        CreateCardForEventStart.Command.class);
    when(command.delivery()).thenReturn(delivery);

    Handling handling = useCases
        .createCardForEventStart(useCases.occurrencePorts(boards, columns,
            cards, bindings, waits, mock(StartOccurrences.class), deleted),
            CLOCK)
        .execute(command).await().atMost(WAIT);

    assertEquals(Handling.WORKSPACE_DELETED, handling.detail());
    verifyNoInteractions(boards, columns, cards, bindings);
  }

  @Test
  void theAutomationsOfAMarkedWorkspaceDoNotRun() {
    mark();
    RunAutomations.Command command = mock(RunAutomations.Command.class);
    when(command.workspace()).thenReturn(WORKSPACE);
    RunAutomations.Refusal refusal = new RunAutomations.Refusal();

    useCases
        .runAutomations(
            new AutomationBoardPorts(boards, columns, mock(CardTypes.class),
                bindings),
            cards,
            new AutomationRulePorts(mock(Automations.class),
                mock(ExpressionEngine.class), mock(CardFieldsValidator.class)),
            mock(AutomationExecutions.class), CLOCK, deleted)
        .execute(command, refusal).await().atMost(WAIT);

    assertTrue(refusal.refused());
  }

  @Test
  void theScheduleOfAWorkspaceTheAccessSaysIsDeletedDoesNotFire() {
    Automations automations = mock(Automations.class);
    AutomationId id = new AutomationId("a-1");
    when(automations.dueSchedules(any(), anyInt())).thenReturn(Uni.createFrom()
        .item(List.of(new ScheduledAutomation(WORKSPACE, BOARD, id, NOW))));
    status.deleted();

    useCases
        .runScheduledAutomations(boards, cards, automations,
            mock(RunAutomations.class), CLOCK, deleted)
        .execute(10).await().atMost(WAIT);

    verify(automations, never()).find(any(), any(), any());
    verifyNoInteractions(boards, cards);
  }
}
