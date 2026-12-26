package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingFact.BindingRemoved;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRenamed;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardFact.CardRetitled;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRemoved;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnLocked;
import dev.processplatform.board.core.domain.model.CommentFact.CommentAdded;
import dev.processplatform.board.core.domain.model.CommentFact.CommentRemoved;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ChangeLog.Scope;

class ChangeEntriesTest {

  private static final Authorship BY = MockedDynamo
      .by(new WorkspaceId("w-1"));
  private static final Optional<BoardId> BOARD = Optional
      .of(new BoardId("b-1"));
  private static final Scope IN_BOARD = Scope.NONE.withBoard("b-1");

  @Test
  void aFactOfTheBoardChangesTheBoardItNames() {
    assertEquals(new ChangeLog.Entry("board", Scope.NONE.withBoard("b-9")),
        ChangeEntries.of(new BoardRenamed(BY.occurrence("b-9"), "Vendas"),
            Optional.empty()));
  }

  @Test
  void theBindingOfAColumnCountsAsItsBoard() {
    assertEquals(new ChangeLog.Entry("board", IN_BOARD),
        ChangeEntries.of(new BindingActivated(BY.occurrence("k-buy"), "b-1",
            "k-buy", 3, "p-buy", 2, "column"), Optional.empty()));
    assertEquals(new ChangeLog.Entry("board", IN_BOARD),
        ChangeEntries.of(new BindingRemoved(BY.occurrence("k-buy"), "b-1",
            "k-buy", 4), Optional.empty()));
  }

  @Test
  void theCardTypeCountsAsItsBoard() {
    assertEquals(new ChangeLog.Entry("board", IN_BOARD), ChangeEntries
        .of(new CardTypeRemoved(BY.occurrence("t-order")), BOARD));
  }

  @Test
  void aFactOfTheColumnChangesTheColumnInItsBoard() {
    assertEquals(new ChangeLog.Entry("column", IN_BOARD), ChangeEntries
        .of(new ColumnLocked(BY.occurrence("c-doing")), BOARD));
  }

  @Test
  void aFactOfTheCardChangesTheCardInItsBoard() {
    assertEquals(new ChangeLog.Entry("card", IN_BOARD.withCard("card-7")),
        ChangeEntries.of(new CardRetitled(BY.occurrence("card-7"), "Café"),
            BOARD));
  }

  @Test
  void theCommentCountsAsItsCardWithoutTheBoardItDoesNotKnow() {
    Scope onCard = Scope.NONE.withCard("card-7");

    assertEquals(new ChangeLog.Entry("card", onCard),
        ChangeEntries.of(new CommentAdded(BY.occurrence("m-1"), "card-7"),
            Optional.empty()));
    assertEquals(new ChangeLog.Entry("card", onCard),
        ChangeEntries.of(new CommentRemoved(BY.occurrence("m-1"), "card-7"),
            Optional.empty()));
  }

  @Test
  void leavesTheBoardOutWhenTheWriteDoesNotTellIt() {
    assertEquals(new ChangeLog.Entry("column", Scope.NONE), ChangeEntries
        .of(new ColumnLocked(BY.occurrence("c-doing")), Optional.empty()));
  }
}
