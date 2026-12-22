package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;

/**
 * O cartão da outra ponta de uma relação como ele está agora: o código pelo
 * prefixo atual do quadro dele, o título, o quadro, com o nome, e se está
 * arquivado.
 */
public record RelatedCard(CardId id, String code, String title, Board board,
    boolean archived) {

  public RelatedCard {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(board, "board");
  }

  static RelatedCard of(Card card, Board board) {
    return new RelatedCard(card.id(), card.code(board.codePrefix()),
        card.title(), board, card.isArchived());
  }
}
