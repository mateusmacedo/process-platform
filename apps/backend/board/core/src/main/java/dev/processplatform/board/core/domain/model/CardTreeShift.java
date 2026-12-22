package dev.processplatform.board.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O arquivamento ou a restauração de um cartão com os descendentes: os
 * cartões mudados, com a raiz primeiro, as colunas com a ocupação nova e o
 * pai da raiz com a contagem dos filhos por coluna.
 *
 * <p>
 * NOTE: {@code released} é o pai de quem a raiz foi solta na restauração,
 * porque ele está arquivado; ele não muda, só deixa de listar a raiz entre os
 * filhos.
 */
public record CardTreeShift(List<Change<Card>> cards, List<Column> columns,
    Optional<Card> parent, Optional<CardId> released) {

  public CardTreeShift {
    cards = List.copyOf(cards);
    columns = List.copyOf(columns);
    Objects.requireNonNull(parent, "parent");
    Objects.requireNonNull(released, "released");
    if (cards.isEmpty()) {
      throw new IllegalArgumentException("a mudança tem ao menos a raiz");
    }
  }

  public Change<Card> root() {
    return cards.get(0);
  }
}
