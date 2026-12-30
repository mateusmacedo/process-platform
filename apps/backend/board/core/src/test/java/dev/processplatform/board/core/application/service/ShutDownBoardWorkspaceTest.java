package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import dev.processplatform.board.core.domain.port.out.WorkspaceClosures;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.Change;
import io.smallrye.mutiny.Uni;

class ShutDownBoardWorkspaceTest {

  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FailingAutomations automations = new FailingAutomations(
      purchases.log);
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();

  @BeforeEach
  void refuseWritesAfterTheMark() {
    automations.refuseWritesWhen(
        workspace -> closures.stored(workspace) != null);
  }

  private ShutDownBoardWorkspace.Report shutDown() {
    return await(new ShutDownBoardWorkspace(closures, purchases.boards,
        automations, CLOCK).execute(
            new WorkspaceClosure(WORKSPACE,
                new PersonId("p-9"), "evt-1", NOW)));
  }

  private void store(WorkspaceId workspace, BoardId board, String id,
      AutomationTrigger trigger) {
    automations.put(workspace, new Automation(new AutomationId(id), board,
        workspace, AutomationScope.BOARD,
        new Definition("Automação " + id, true, trigger, Optional.empty(),
            List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Fixed(DOING)))),
        NOW, "p-ana", NOW, "p-ana", new Revision(1)));
  }

  private void storeSchedule(WorkspaceId workspace, BoardId board, String id) {
    store(workspace, board, id,
        new AutomationTrigger.Schedule(Duration.ofMinutes(1), TODO));
  }

  private boolean enabled(WorkspaceId workspace, String id) {
    return automations.get(workspace, new AutomationId(id)).definition()
        .enabled();
  }

  @Test
  void disablesTheSchedulesAndKeepsTheEventAutomations() {
    storeSchedule(WORKSPACE, ID, "a-1");
    store(WORKSPACE, ID, "a-2", new AutomationTrigger.Event("card.moved", 1));

    ShutDownBoardWorkspace.Report report = shutDown();

    assertEquals(new ShutDownBoardWorkspace.Report(1), report);
    assertFalse(enabled(WORKSPACE, "a-1"));
    assertTrue(enabled(WORKSPACE, "a-2"));
    assertEquals("evt-1", closures.stored(WORKSPACE).eventId());
    assertTrue(await(automations.dueSchedules(NOW.plusSeconds(3600), 50))
        .isEmpty());
  }

  @Test
  void disablesTheSchedulesOfEveryPageOfBoards() {
    for (int number = 0; number < 120; number++) {
      BoardId board = new BoardId("b-" + number);
      purchases.boards.put(new Board(board, WORKSPACE, "Quadro " + number,
          CodePrefix.standard(), BoardRules.none(), Optional.empty(),
          BoardLabels.none(), 1, 0, new Revision(1)));
      storeSchedule(WORKSPACE, board, "a-" + number);
    }

    assertEquals(new ShutDownBoardWorkspace.Report(120), shutDown());
  }

  @Test
  void changesNothingWhenTheSameDeletionArrivesAgain() {
    storeSchedule(WORKSPACE, ID, "a-1");
    shutDown();
    Automation disabled = automations.get(WORKSPACE, new AutomationId("a-1"));

    ShutDownBoardWorkspace.Report repeated = shutDown();

    assertEquals(new ShutDownBoardWorkspace.Report(0), repeated);
    assertEquals(disabled,
        automations.get(WORKSPACE, new AutomationId("a-1")));
  }

  @Test
  void continuesFromWhereItStoppedAfterAFailureInTheMiddle() {
    storeSchedule(WORKSPACE, ID, "a-1");
    storeSchedule(WORKSPACE, ID, "a-2");
    automations.failAfter(1);

    assertThrows(IllegalStateException.class, this::shutDown);

    assertEquals("evt-1", closures.stored(WORKSPACE).eventId());

    automations.failAfter(Integer.MAX_VALUE);

    assertEquals(new ShutDownBoardWorkspace.Report(1), shutDown());
    assertFalse(enabled(WORKSPACE, "a-1"));
    assertFalse(enabled(WORKSPACE, "a-2"));
  }

  @Test
  void leavesTheAutomationsOfAnotherWorkspaceAlone() {
    BoardId otherBoard = new BoardId("b-outro");
    purchases.boards.put(new Board(otherBoard, OTHER_WORKSPACE, "Outro",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 1, 0, new Revision(1)));
    storeSchedule(WORKSPACE, ID, "a-1");
    storeSchedule(OTHER_WORKSPACE, otherBoard, "a-2");

    shutDown();

    assertFalse(enabled(WORKSPACE, "a-1"));
    assertTrue(enabled(OTHER_WORKSPACE, "a-2"));
  }

  /**
   * WHY: a gravação que venceu a marca por um instante só é achada se o
   * encerramento marca antes e lista depois.
   */
  @Test
  void disablesTheScheduleWrittenJustBeforeTheMark() {
    BoardId late = new BoardId("b-late");
    WorkspaceClosures writingFirst = new WorkspaceClosures() {
      @Override
      public Uni<Void> markClosed(WorkspaceClosure closure) {
        purchases.boards.put(new Board(late, WORKSPACE, "Tardio",
            CodePrefix.standard(), BoardRules.none(), Optional.empty(),
            BoardLabels.none(), 1, 0, new Revision(1)));
        storeSchedule(WORKSPACE, late, "a-late");
        return closures.markClosed(closure);
      }

      @Override
      public Uni<Boolean> isClosed(WorkspaceId workspace) {
        return closures.isClosed(workspace);
      }
    };

    await(new ShutDownBoardWorkspace(writingFirst, purchases.boards,
        automations, CLOCK).execute(
            new WorkspaceClosure(WORKSPACE, new PersonId("p-9"), "evt-1",
                NOW)));

    assertFalse(enabled(WORKSPACE, "a-late"));
  }

  private static final class FailingAutomations extends InMemoryAutomations {

    private int savesLeft = Integer.MAX_VALUE;

    FailingAutomations(FactLog log) {
      super(log);
    }

    void failAfter(int saves) {
      savesLeft = saves;
    }

    @Override
    public Uni<Automation> saveForShutdown(WorkspaceId workspace,
        Change<Automation> change, CommandContext context) {
      if (savesLeft-- <= 0) {
        return Uni.createFrom()
            .failure(new IllegalStateException("store down"));
      }
      return super.saveForShutdown(workspace, change, context);
    }
  }
}
