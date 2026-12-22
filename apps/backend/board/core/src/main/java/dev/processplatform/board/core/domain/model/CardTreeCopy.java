package dev.processplatform.board.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A cópia de um cartão com os descendentes: as cópias, com a da raiz
 * primeiro, o quadro com os números dados a elas e as colunas com a ocupação
 * nova.
 *
 * <p>
 * NOTE: {@code firstNumber} é o número da primeira cópia, que o quadro
 * gravado ainda precisa ter como o próximo; {@code parent} é o pai do cartão
 * copiado, com a cópia da raiz contada entre os filhos; {@code typeUses} soma,
 * por tipo, as cópias que entram na contagem de cartões dele.
 */
public record CardTreeCopy(Board board, long firstNumber,
    List<Change<Card>> copies, List<Column> columns, Optional<Card> parent,
    Map<CardTypeId, Integer> typeUses) {

  public CardTreeCopy {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(parent, "parent");
    copies = List.copyOf(copies);
    columns = List.copyOf(columns);
    typeUses = Map.copyOf(typeUses);
    if (copies.isEmpty()) {
      throw new IllegalArgumentException("a cópia tem ao menos a raiz");
    }
  }

  public Change<Card> root() {
    return copies.get(0);
  }
}
