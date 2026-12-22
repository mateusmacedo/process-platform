package dev.processplatform.board.persistence;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.AutomationFact;
import dev.processplatform.board.core.domain.model.BindingFact;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingFact.BindingRemoved;
import dev.processplatform.board.core.domain.model.BoardFact;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardFact;
import dev.processplatform.board.core.domain.model.CardTypeFact;
import dev.processplatform.board.core.domain.model.ColumnFact;
import dev.processplatform.board.core.domain.model.CommentFact;
import dev.processplatform.board.core.domain.model.CommentFact.CommentAdded;
import dev.processplatform.board.core.domain.model.CommentFact.CommentRemoved;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ChangeLog.Scope;

/**
 * NOTE: o que cada fato do {@code board} muda no registro de mudanças do
 * workspace (ADR 0045): o recurso é o agregado do fato, como quadro, coluna ou
 * cartão, e o escopo leva o quadro e, no cartão, o cartão. A etiqueta é fato
 * do próprio quadro; o tipo de cartão e o vínculo entre coluna e processo
 * contam como quadro, e o comentário, como cartão. O quadro vem do agregado
 * gravado ({@code board}); o fato de quadro e o de vínculo o trazem, e o
 * comentário não o conhece.
 */
final class ChangeEntries {

  static final String BOARD = "board";
  static final String COLUMN = "column";
  static final String CARD = "card";

  private ChangeEntries() {
  }

  static ChangeLog.Entry of(DomainFact fact, Optional<BoardId> board) {
    String aggregate = fact.occurrence().aggregateId();
    return switch (fact) {
      case BoardFact ofBoard -> new ChangeLog.Entry(BOARD,
          Scope.NONE.withBoard(aggregate));
      case BindingFact binding -> new ChangeLog.Entry(BOARD,
          Scope.NONE.withBoard(boardOf(binding)));
      case CardTypeFact type -> new ChangeLog.Entry(BOARD, inBoard(board));
      case AutomationFact automation -> new ChangeLog.Entry(BOARD,
          inBoard(board));
      case ColumnFact column -> new ChangeLog.Entry(COLUMN, inBoard(board));
      case CardFact card -> new ChangeLog.Entry(CARD,
          inBoard(board).withCard(aggregate));
      case CommentFact comment -> new ChangeLog.Entry(CARD,
          inBoard(board).withCard(cardOf(comment)));
    };
  }

  private static Scope inBoard(Optional<BoardId> board) {
    return board.map(id -> Scope.NONE.withBoard(id.value()))
        .orElse(Scope.NONE);
  }

  private static String boardOf(BindingFact binding) {
    return switch (binding) {
      case BindingActivated activated -> activated.boardId();
      case BindingRemoved removed -> removed.boardId();
    };
  }

  private static String cardOf(CommentFact comment) {
    return switch (comment) {
      case CommentAdded added -> added.cardId();
      case CommentRemoved removed -> removed.cardId();
    };
  }
}
