package dev.playground.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A regra "o pai acompanha os filhos" (ADR 0037): com ela ligada no quadro,
 * o pai que tem todos os filhos diretos na coluna de conclusão vai para lá.
 *
 * <p>
 * NOTE: os filhos contados são os da contagem por coluna do próprio pai, e o
 * filho arquivado já saiu dela; por isso arquivar o último filho pendente
 * também leva o pai. O pai sem filhos, o arquivado e o que já está na coluna
 * de conclusão ficam onde estão.
 */
public record ParentFollowsChildren(Board board, Card parent) {

  public ParentFollowsChildren {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(parent, "parent");
  }

  /** A coluna de conclusão, quando o pai precisa ir para ela. */
  public Optional<ColumnId> destination() {
    Optional<ColumnId> done = board.doneColumn();
    boolean applies = board.rules().isOn(BoardRule.PARENT_FOLLOWS_CHILDREN)
        && done.isPresent() && !parent.isArchived();
    if (!applies || parent.isIn(done.get())) {
      return Optional.empty();
    }
    if (!allChildrenIn(done.get())) {
      return Optional.empty();
    }
    return done;
  }

  private boolean allChildrenIn(ColumnId done) {
    ChildCounts children = parent.children();
    return children.total() > 0 && children.in(done) == children.total();
  }
}
