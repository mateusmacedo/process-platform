package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.outbox.WriteDisputeLines;

/** O que da disputa contada pelo núcleo chega ao registro. */
class LoggedWriteDisputesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final WriteSubject CARD = WriteSubject
      .ofCard(WORKSPACE, new CardId("c-1")).within(MockedDynamo.CONTEXT);

  private final WriteDisputeLines lines = mock(WriteDisputeLines.class);
  private final LoggedWriteDisputes disputes = new LoggedWriteDisputes(lines);

  @Test
  void takesTheCardAndTheOperationThatWroteIt() {
    disputes.disputeEnded(new WriteDispute(CARD, 3, true));

    verify(lines).ended(Map.of("workspaceId", "w-1", "cardId", "c-1",
        "operationId", "req-1"), 3, true);
  }

  @Test
  void takesTheBoardOrTheTaskWithoutAnOperation() {
    disputes.disputeEnded(new WriteDispute(
        WriteSubject.ofBoard(WORKSPACE, new BoardId("b-1")), 2, false));
    disputes.disputeEnded(new WriteDispute(
        WriteSubject.ofTask(WORKSPACE, new TaskId("t-1")), 2, false));

    verify(lines).ended(Map.of("workspaceId", "w-1", "boardId", "b-1"), 2,
        false);
    verify(lines).ended(Map.of("workspaceId", "w-1", "taskId", "t-1"), 2,
        false);
  }

  @Test
  void theTableOfTheBoardsAndTheOneOfTheCardsPassTheDisputeOn() {
    MockedDynamo dynamo = new MockedDynamo();
    List<WriteDispute> told = new ArrayList<>();
    WriteDispute dispute = new WriteDispute(CARD, 2, false);

    new DynamoCards(dynamo.enhanced, MockedDynamo.CONFIG, dynamo.records(),
        told::add).disputeEnded(dispute);
    new DynamoBoards(dynamo.enhanced, MockedDynamo.CONFIG, dynamo.records(),
        told::add).disputeEnded(dispute);

    assertEquals(List.of(dispute, dispute), told);
  }
}
