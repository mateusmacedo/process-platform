package dev.processplatform.board.core.application.service;

import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardNesting;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.port.out.Cards;

/**
 * O cartão que nasce no fim da coluna, com o número seguinte do quadro: a
 * coluna travada e a de limite rígido cheia recusam, e a de limite flexível
 * aceita. O filho nasce sob o pai, com a herança da regra do quadro, e o pai
 * entra na mesma gravação, com mais um filho na coluna.
 */
final class CardBirth {

  /** O cartão a criar: onde, com que texto e, quando é filho, sob qual pai. */
  record Request(CardId id, ColumnId column, String title, String description,
      Optional<Change<Card>> parent) {
  }

  private CardBirth() {
  }

  static Cards.NewCard of(Board board, BoardColumns columns, Request request,
      Authorship by) {
    Column column = columns.find(request.column())
        .orElseThrow(() -> BoardError
            .invalidInput("A coluna do cartão precisa ser deste quadro"));
    Column.Appended appended = column.append();
    Board.NumberedCard numbered = board.numberNextCard();
    Change<Card> card = Card.create(request.id(), board.id(), column.id(),
        numbered.number(), appended.position(), request.title(),
        request.description(), by);
    Column admitted = appended.column().admit().column();
    if (request.parent().isEmpty()) {
      return new Cards.NewCard(numbered.board(), admitted, card);
    }
    Change<Card> parent = request.parent().get();
    Card parentState = parent.state();
    Change<Card> child = card
        .andThen(created -> CardNesting.nestUnder(created, parentState,
            Optional.empty(),
            by));
    Change<Card> counted = new Change<>(parentState.childEntered(column.id()),
        parent.facts());
    return new Cards.NewCard(numbered.board(), admitted, child,
        Optional.of(counted));
  }
}
