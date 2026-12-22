package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: grava o cartão pelos fakes dos cartões e mexe na
 * fila na mesma gravação, conferindo que a entrada lida ainda está nela, que a
 * nova ainda não está e que a coluna conferida não mudou.
 */
public class InMemoryCapacityWaits implements CapacityWaits {

  private static final Comparator<Queued> BY_ARRIVAL = Comparator
      .comparing((Queued queued) -> queued.capacityWait().since())
      .thenComparing(queued -> queued.capacityWait().card().value());

  private final InMemoryCards cards;
  private final InMemoryColumns columns;
  private final List<Queued> queue = new ArrayList<>();
  private Runnable interference = () -> {
  };
  private Runnable readInterference = () -> {
  };
  private int writes;
  private int drops;

  public InMemoryCapacityWaits(InMemoryCards cards, InMemoryColumns columns) {
    this.cards = cards;
    this.columns = columns;
  }

  public void clear() {
    queue.clear();
  }

  /** Põe na fila uma espera, como se outra gravação a tivesse deixado lá. */
  public void put(WorkspaceId workspace, BoardId board, CapacityWait wait) {
    queue.add(new Queued(workspace, board, wait));
  }

  /** A fila inteira, na ordem da chegada. */
  public List<Queued> queued() {
    List<Queued> ordered = new ArrayList<>(queue);
    ordered.sort(BY_ARRIVAL);
    return List.copyOf(ordered);
  }

  /** Outro pedido que grava logo antes de cada gravação desta porta. */
  public void interfere(Runnable change) {
    interference = change;
  }

  /** Outro pedido que grava logo antes de cada leitura da fila. */
  public void interfereWithReads(Runnable change) {
    readInterference = change;
  }

  public int writes() {
    return writes;
  }

  public int drops() {
    return drops;
  }

  @Override
  public Uni<CapacityWait> oldest(WorkspaceId workspace, BoardId board,
      ColumnId column) {
    return Uni.createFrom().item(() -> {
      readInterference.run();
      for (Queued queued : queued()) {
        boolean inColumn = queued.workspace().equals(workspace)
            && queued.board().equals(board)
            && queued.capacityWait().column().equals(column);
        if (inColumn) {
          return queued.capacityWait();
        }
      }
      return null;
    });
  }

  @Override
  public Uni<List<Queued>> all() {
    return Uni.createFrom().item(this::queued);
  }

  @Override
  public Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      Optional<CapacityWait> left, Optional<Column> guard,
      CommandContext context) {
    Card card = change.state();
    return Uni.createFrom()
        .item(() -> checked(workspace, card, left, guard))
        .flatMap(ignored -> cards.save(workspace, change, context))
        .invoke(saved -> requeued(workspace, card.board(), left,
            saved.capacityWait()));
  }

  @Override
  public Uni<Card> move(WorkspaceId workspace, CardMove move,
      Optional<CapacityWait> left, CommandContext context) {
    Card card = move.card().state();
    return Uni.createFrom()
        .item(() -> checked(workspace, card, left, Optional.empty()))
        .flatMap(ignored -> cards.move(workspace, move, context))
        .invoke(saved -> requeued(workspace, card.board(), left,
            saved.capacityWait()));
  }

  @Override
  public Uni<Void> drop(WorkspaceId workspace, BoardId board,
      CapacityWait wait) {
    return Uni.createFrom().item(() -> {
      drops++;
      queue.removeIf(queued -> isEntry(queued, workspace, board, wait));
      return null;
    });
  }

  private Card checked(WorkspaceId workspace, Card card,
      Optional<CapacityWait> left, Optional<Column> guard) {
    writes++;
    interference.run();
    Optional<CapacityWait> leaving = queuedOf(left);
    Optional<CapacityWait> entering = queuedOf(card.capacityWait());
    boolean sameEntry = leaving.isPresent() && entering.isPresent()
        && leaving.get().isSameEntry(entering.get());
    boolean leftGone = leaving
        .filter(wait -> !holds(workspace, card.board(), wait)).isPresent();
    boolean writtenTaken = !sameEntry && entering
        .filter(wait -> holds(workspace, card.board(), wait)).isPresent();
    boolean columnChanged = guard
        .filter(read -> !read.revision().equals(
            columns.get(workspace, read.id()).revision()))
        .isPresent();
    boolean unchanged = leaving.equals(entering);
    if (!unchanged && (leftGone || writtenTaken) || columnChanged) {
      throw BoardError.preconditionFailed("A fila ou a coluna mudaram");
    }
    return card;
  }

  private void requeued(WorkspaceId workspace, BoardId board,
      Optional<CapacityWait> left, Optional<CapacityWait> written) {
    Optional<CapacityWait> leaving = queuedOf(left);
    Optional<CapacityWait> entering = queuedOf(written);
    if (leaving.equals(entering)) {
      return;
    }
    leaving.ifPresent(wait -> queue
        .removeIf(queued -> isEntry(queued, workspace, board, wait)));
    entering
        .ifPresent(wait -> queue.add(new Queued(workspace, board, wait)));
  }

  private boolean holds(WorkspaceId workspace, BoardId board,
      CapacityWait wait) {
    for (Queued queued : queue) {
      if (isEntry(queued, workspace, board, wait)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isEntry(Queued queued, WorkspaceId workspace,
      BoardId board, CapacityWait wait) {
    return queued.workspace().equals(workspace)
        && queued.board().equals(board)
        && queued.capacityWait().isSameEntry(wait);
  }

  private static Optional<CapacityWait> queuedOf(
      Optional<CapacityWait> wait) {
    return wait.filter(CapacityWait::isWaiting);
  }
}
