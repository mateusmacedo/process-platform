package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: o recibo da chave do comando vence qualquer outra
 * condição, a espera que sai precisa ainda estar na fila e a coluna conferida
 * não pode ter mudado. O cartão é gravado pelo fake dos cartões.
 */
public class InMemoryStartOccurrences implements StartOccurrences {

  private static final Comparator<Queued> BY_ARRIVAL = Comparator
      .comparing((Queued queued) -> queued.waiting().since())
      .thenComparing(queued -> queued.waiting().request().occurrence()
          .digest());

  /** Uma recusa contada, no workspace dela. */
  public record Counted(WorkspaceId workspace, Refused refused) {
  }

  private final InMemoryCards cards;
  private final InMemoryColumns columns;
  private final List<Queued> queue = new ArrayList<>();
  private final List<Counted> refusals = new ArrayList<>();
  private final Set<String> receipts = new HashSet<>();
  private Runnable interference = () -> {
  };
  private Runnable readInterference = () -> {
  };

  public InMemoryStartOccurrences(InMemoryCards cards,
      InMemoryColumns columns) {
    this.cards = cards;
    this.columns = columns;
  }

  public void clear() {
    queue.clear();
    refusals.clear();
    receipts.clear();
  }

  /** Põe na fila uma espera, como se outra gravação a tivesse deixado lá. */
  public void put(WorkspaceId workspace, OccurrenceWait wait) {
    queue.add(new Queued(workspace, wait));
  }

  /** Conta uma recusa, como se outra gravação a tivesse contado. */
  public void put(WorkspaceId workspace, Refused refused) {
    refusals.add(new Counted(workspace, refused));
  }

  /** A fila inteira, na ordem da chegada. */
  public List<Queued> queued() {
    List<Queued> ordered = new ArrayList<>(queue);
    ordered.sort(BY_ARRIVAL);
    return List.copyOf(ordered);
  }

  public List<Refused> refused() {
    return refusals.stream().map(Counted::refused).toList();
  }

  /** Outro pedido que grava logo antes de cada gravação desta porta. */
  public void interfere(Runnable change) {
    interference = change;
  }

  /** Outro pedido que grava, ou uma falha, antes de cada leitura da fila. */
  public void interfereWithReads(Runnable change) {
    readInterference = change;
  }

  @Override
  public Uni<Boolean> create(Cards.NewCard creation,
      Optional<OccurrenceWait> left, CommandContext context) {
    WorkspaceId workspace = creation.board().workspace();
    return Uni.createFrom().item(() -> answered(context))
        .flatMap(answered -> {
          if (answered.booleanValue()) {
            return Uni.createFrom().item(false);
          }
          left.ifPresent(wait -> requireQueued(workspace, wait));
          return cards.create(creation, context)
              .map(card -> concluded(workspace, left, context));
        });
  }

  @Override
  public Uni<Boolean> hold(WorkspaceId workspace, OccurrenceWait wait,
      Column full, CommandContext context) {
    return Uni.createFrom().item(() -> {
      if (answered(context)) {
        return false;
      }
      Column stored = columns.get(workspace, full.id());
      if (stored == null || !stored.revision().equals(full.revision())) {
        throw changed();
      }
      queue.add(new Queued(workspace, wait));
      return concluded(workspace, Optional.empty(), context);
    });
  }

  @Override
  public Uni<Boolean> refuse(WorkspaceId workspace, Refused refused,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      if (answered(context)) {
        return false;
      }
      refused.left().ifPresent(wait -> requireQueued(workspace, wait));
      refusals.add(new Counted(workspace, refused));
      return concluded(workspace, refused.left(), context);
    });
  }

  private boolean answered(CommandContext context) {
    interference.run();
    return receipts.contains(context.idempotencyKey().value());
  }

  private boolean concluded(WorkspaceId workspace,
      Optional<OccurrenceWait> left, CommandContext context) {
    left.ifPresent(wait -> queue.remove(new Queued(workspace, wait)));
    receipts.add(context.idempotencyKey().value());
    return true;
  }

  private void requireQueued(WorkspaceId workspace, OccurrenceWait wait) {
    if (!queue.contains(new Queued(workspace, wait))) {
      throw changed();
    }
  }

  private static BoardError changed() {
    return BoardError.preconditionFailed("A fila mudou desde a leitura");
  }

  @Override
  public Uni<OccurrenceWait> oldest(WorkspaceId workspace, BoardId board,
      ColumnId column) {
    return Uni.createFrom().item(() -> {
      readInterference.run();
      for (Queued queued : queued()) {
        OccurrenceWait wait = queued.waiting();
        boolean inColumn = queued.workspace().equals(workspace)
            && wait.request().board().equals(board)
            && wait.column().equals(column);
        if (inColumn) {
          return wait;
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
  public Uni<Void> drop(WorkspaceId workspace, OccurrenceWait wait) {
    return Uni.createFrom().item(() -> {
      queue.remove(new Queued(workspace, wait));
      return null;
    });
  }

  @Override
  public Uni<Map<BindingKey, BindingOccurrences>> of(WorkspaceId workspace,
      BoardId board) {
    return Uni.createFrom().item(() -> {
      Set<BindingKey> keys = new HashSet<>();
      for (Queued queued : queue) {
        keys.add(queued.waiting().request().key());
      }
      for (Counted counted : refusals) {
        keys.add(counted.refused().key());
      }
      Map<BindingKey, BindingOccurrences> all = new HashMap<>();
      for (BindingKey key : keys) {
        BindingOccurrences shown = shownOf(workspace, board, key);
        if (!shown.isEmpty()) {
          all.put(key, shown);
        }
      }
      return all;
    });
  }

  private BindingOccurrences shownOf(WorkspaceId workspace, BoardId board,
      BindingKey key) {
    long waiting = queue.stream()
        .filter(queued -> queued.workspace().equals(workspace)
            && queued.waiting().request().board().equals(board)
            && queued.waiting().request().key().equals(key))
        .count();
    Map<String, BindingOccurrences.Refused> byCode = new HashMap<>();
    for (Counted counted : refusals) {
      Refused refused = counted.refused();
      boolean ofBinding = counted.workspace().equals(workspace)
          && refused.board().equals(board) && refused.key().equals(key);
      if (ofBinding) {
        byCode.merge(refused.reason().code(),
            new BindingOccurrences.Refused(refused.reason().code(), 1,
                refused.at()),
            (before, last) -> new BindingOccurrences.Refused(before.code(),
                before.count() + 1, last.lastAt()));
      }
    }
    return new BindingOccurrences((int) waiting,
        List.copyOf(byCode.values()));
  }
}
