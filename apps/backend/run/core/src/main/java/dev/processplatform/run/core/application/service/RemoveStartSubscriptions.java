package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.TimerEnd;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import dev.processplatform.run.core.domain.port.out.StartTimers;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Tira as inscrições de um vínculo removido ({@code binding.removed.v1}) ou as
 * de um workspace excluído ({@code workspace.deleted.v1}) e encerra os tempos
 * delas.
 *
 * <p>
 * NOTE: a remoção do vínculo fica gravada mesmo sem inscrição nenhuma, para a
 * ativação anterior que chegar depois dela não a desfazer.
 */
public final class RemoveStartSubscriptions {

  /**
   * O que saiu: quantos vínculos, quantos Inícios e quantos tempos foram
   * encerrados; {@code outdated} na remoção mais antiga que a gravada.
   */
  public record Removal(boolean outdated, int bindings, int starts,
      int closedTimers) {

    private static final Removal NOTHING = new Removal(false, 0, 0, 0);
    private static final Removal SUPERSEDED = new Removal(true, 0, 0, 0);

    private static Removal of(StartBinding binding) {
      return new Removal(false, 1, binding.starts().size(),
          binding.timers().size());
    }

    private Removal and(Removal other) {
      return new Removal(false, bindings + other.bindings,
          starts + other.starts, closedTimers + other.closedTimers);
    }
  }

  private final StartSubscriptions subscriptions;
  private final StartTimers timers;

  public RemoveStartSubscriptions(StartSubscriptions subscriptions,
      StartTimers timers) {
    this.subscriptions = Objects.requireNonNull(subscriptions,
        "subscriptions");
    this.timers = Objects.requireNonNull(timers, "timers");
  }

  public Uni<Removal> ofBinding(WorkspaceId workspace, BoardId board,
      BindingRef binding) {
    return subscriptions.of(workspace, board, binding.key())
        .flatMap(stored -> stored.version() > binding.version()
            ? Uni.createFrom().item(Removal.SUPERSEDED)
            : remove(workspace, board, binding, stored.active()));
  }

  private Uni<Removal> remove(WorkspaceId workspace, BoardId board,
      BindingRef binding, Optional<StartBinding> active) {
    List<StartSubscription> open = active.map(StartBinding::timers)
        .orElse(List.of());
    return close(workspace, board, binding, open, TimerEnd.REMOVED)
        .flatMap(closed -> subscriptions.retire(workspace, board, binding))
        .map(retired -> Boolean.TRUE.equals(retired)
            ? active.map(Removal::of).orElse(Removal.NOTHING)
            : Removal.SUPERSEDED);
  }

  /** Tira as inscrições de cada vínculo do workspace excluído. */
  public Uni<Removal> ofWorkspace(WorkspaceId workspace) {
    return subscriptions.activeIn(workspace)
        .flatMap(bindings -> Multi.createFrom().iterable(bindings).onItem()
            .transformToUniAndConcatenate(this::removeWithWorkspace).collect()
            .asList())
        .map(removals -> removals.stream().reduce(Removal.NOTHING,
            Removal::and));
  }

  private Uni<Removal> removeWithWorkspace(StartBinding binding) {
    return close(binding.workspace(), binding.board(), binding.binding(),
        binding.timers(), TimerEnd.WORKSPACE_DELETED)
        .flatMap(closed -> subscriptions.retire(binding.workspace(),
            binding.board(), binding.binding()))
        .replaceWith(Removal.of(binding));
  }

  private Uni<Void> close(WorkspaceId workspace, BoardId board,
      BindingRef binding, List<StartSubscription> open, TimerEnd reason) {
    return StartTimerCalls.each(open, timer -> timers.close(workspace, board,
        binding, timer.node(), reason));
  }
}
