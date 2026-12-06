package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A entrada do cartão na coluna de conclusão, conferida pelas barreiras que o
 * quadro tem ligadas (ADR 0037): o pai espera os filhos, e o cartão espera os
 * bloqueios. A primeira barreira que segura o cartão recusa com
 * {@code card_blocked}, na ordem do painel: filhos, depois bloqueios.
 *
 * <p>
 * NOTE: os filhos pendentes saem da contagem por coluna do próprio cartão, e
 * os bloqueios, dos cartões bloqueadores que ainda existem, lidos no momento
 * do movimento. O filho arquivado já saiu da contagem, e o bloqueador
 * arquivado não segura o cartão, como no painel, que só conta os cartões das
 * colunas.
 */
public record DoneEntry(Board board, Column done, Card card) {

  public DoneEntry {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(done, "done");
    Objects.requireNonNull(card, "card");
  }

  /** Se o movimento leva o cartão de outra coluna para a de conclusão. */
  public static boolean enters(Board board, Card card, ColumnId target) {
    return board.isDoneColumn(target) && !card.isIn(target);
  }

  /** Se a barreira dos bloqueios precisa ler os bloqueadores do cartão. */
  public boolean readsBlockers() {
    return board.rules().isOn(BoardRule.DONE_WAITS_BLOCKERS)
        && !card.blockers().isEmpty();
  }

  /** Recusa a entrada pela primeira barreira ligada que segura o cartão. */
  public void require(List<Card> blockers) {
    if (board.rules().isOn(BoardRule.PARENT_WAITS_CHILDREN)) {
      requireChildrenDone();
    }
    if (board.rules().isOn(BoardRule.DONE_WAITS_BLOCKERS)) {
      requireBlockersDone(blockers);
    }
  }

  private void requireChildrenDone() {
    ChildCounts children = card.children();
    int pending = children.total() - children.in(done.id());
    if (pending == 0) {
      return;
    }
    String counted = pending == 1 ? "1 filho" : pending + " filhos";
    throw BoardError.cardBlocked("O cartão " + card.title() + " tem "
        + counted + " fora de " + done.name()
        + ": conclua os filhos antes de levar o cartão para lá.");
  }

  private void requireBlockersDone(List<Card> blockers) {
    List<String> pending = new ArrayList<>();
    for (Card blocker : blockers) {
      boolean blocking = card.blockers().contains(blocker.id())
          && !blocker.isArchived();
      if (blocking && !blocker.isIn(done.id())) {
        pending.add(blocker.title());
      }
    }
    if (pending.isEmpty()) {
      return;
    }
    throw BoardError.cardBlocked("O cartão " + card.title()
        + " está bloqueado por " + String.join(", ", pending)
        + ": conclua o que o bloqueia antes de levar o cartão para "
        + done.name() + ".");
  }
}
