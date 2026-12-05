package dev.playground.board.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.time.Duration;
import java.util.Optional;

/**
 * O quadro "Compras", já gravado uma vez, no workspace dos testes, com as
 * colunas "A fazer", "Fazendo" e "Feito", nessa ordem.
 */
final class PurchasesBoard {

  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final WorkspaceId OTHER_WORKSPACE = new WorkspaceId("w-2");
  static final BoardId ID = new BoardId("b-compras");
  static final Revision SAVED = new Revision(1);
  static final ColumnId TODO = new ColumnId("c-todo");
  static final ColumnId DOING = new ColumnId("c-doing");
  static final ColumnId DONE = new ColumnId("c-done");
  private static final Duration TIMEOUT = Duration.ofSeconds(5);

  final InMemoryBoards boards = new InMemoryBoards();
  final InMemoryColumns columns = new InMemoryColumns();
  final InMemoryCards cards = new InMemoryCards(boards, columns);
  final FixedGrants grants = new FixedGrants();

  PurchasesBoard() {
    boards.put(stored(0));
    Position first = Position.first();
    Position second = Position.after(first).orElseThrow();
    Position third = Position.after(second).orElseThrow();
    columns.put(WORKSPACE, column(TODO, "A fazer", first));
    columns.put(WORKSPACE, column(DOING, "Fazendo", second));
    columns.put(WORKSPACE, column(DONE, "Feito", third));
  }

  static Column column(ColumnId id, String name, Position position) {
    return new Column(id, ID, name, position, Optional.empty(), false, false,
        0, Optional.empty(), SAVED);
  }

  /** Um cartão do quadro, já gravado uma vez, sem descrição. */
  static Card card(CardId id, ColumnId column, long number, Position position,
      String title) {
    return new Card(id, ID, column, number, position, title, "",
        Optional.empty(), Optional.empty(), Optional.empty(), SAVED);
  }

  static Board stored(long cardCount) {
    return new Board(ID, WORKSPACE, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), cardCount + 1, cardCount, SAVED);
  }

  static <T> T await(Uni<T> uni) {
    return uni.await().atMost(TIMEOUT);
  }

  static void assertFails(BoardError.Code code, Uni<?> uni) {
    BoardError error = assertThrows(BoardError.class, () -> await(uni));
    assertEquals(code, error.code());
  }
}
