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
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.port.out.Cards;

/**
 * O cartão que nasce no fim da coluna, com o número seguinte do quadro: a
 * coluna travada e a de limite rígido cheia recusam, e a de limite flexível
 * aceita. O filho nasce sob o pai, com a herança da regra do quadro, e o pai
 * entra na mesma gravação, com mais um filho na coluna.
 */
final class CardBirth {

  /**
   * O cartão a criar: onde, com que texto e, quando é filho, sob qual pai. O
   * de uma ocorrência pode passar do limite da coluna, como o vínculo pede.
   */
  record Request(CardId id, ColumnId column, String title, String description,
      Optional<Change<Card>> parent, WipAdmission admission) {

    Request(CardId id, ColumnId column, String title, String description,
        Optional<Change<Card>> parent) {
      this(id, column, title, description, parent, WipAdmission.WITHIN_LIMIT);
    }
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
    Column.Admission entry = appended.column().admit(request.admission());
    Column admitted = entry.column();
    if (request.parent().isEmpty()) {
      return new Cards.NewCard(numbered.board(), admitted,
          warned(card, request, entry, by));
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

  /**
   * WHY: só a criação que pede para passar do limite avisa que passou; a do
   * limite flexível nunca avisou, e o quadro mostra a coluna acima dele.
   */
  private static Change<Card> warned(Change<Card> card, Request request,
      Column.Admission entry, Authorship by) {
    if (request.admission() == WipAdmission.WITHIN_LIMIT) {
      return card;
    }
    return entry.exceededBy(request.id(), by)
        .map(exceeded -> card
            .andThen(state -> Change.of(state, exceeded)))
        .orElse(card);
  }
}
