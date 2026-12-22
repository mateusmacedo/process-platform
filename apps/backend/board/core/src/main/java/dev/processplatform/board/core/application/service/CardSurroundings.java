package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/**
 * O quadro, as colunas e o pai do cartão, que os comandos que levam o cartão
 * com os descendentes leem antes de mudar a árvore; sem pai, ou com o pai que
 * não existe mais, {@code parent} é vazio.
 */
record CardSurroundings(Board board, BoardColumns columns,
    Optional<Card> parent) {

  CardSurroundings {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(columns, "columns");
    Objects.requireNonNull(parent, "parent");
  }

  static Uni<CardSurroundings> of(Boards boards, Columns columns, Cards cards,
      WorkspaceId workspace, Card card) {
    Uni<Optional<Card>> parent = card.parent().isEmpty()
        ? Uni.createFrom().item(Optional.empty())
        : cards.find(workspace, card.parent().get()).map(Optional::ofNullable);
    return BoardLookup.require(boards, workspace, card.board())
        .flatMap(board -> columns.of(workspace, board.id())
            .flatMap(found -> parent.map(read -> new CardSurroundings(board,
                new BoardColumns(found), read))));
  }
}
