package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import io.smallrye.mutiny.Uni;

/** Os vínculos por evento em memória, com as mesmas regras da tabela. */
public class InMemoryStartSubscriptions implements StartSubscriptions {

  private final Map<String, Stored> bindings = new ConcurrentSkipListMap<>();
  private final Map<String, LastStart> last = new ConcurrentSkipListMap<>();

  @Override
  public Uni<Stored> of(WorkspaceId workspace, BoardId board,
      String bindingKey) {
    return Uni.createFrom().item(() -> bindings.getOrDefault(
        keyOf(workspace, board, bindingKey), Stored.nothing()));
  }

  @Override
  public Uni<List<StartBinding>> activeIn(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> bindings.values().stream()
        .flatMap(stored -> stored.active().stream())
        .filter(binding -> binding.workspace().equals(workspace)).toList());
  }

  @Override
  public Uni<Boolean> activate(StartBinding binding) {
    return Uni.createFrom().item(() -> {
      String key = keyOf(binding.workspace(), binding.board(),
          binding.binding().key());
      Stored before = bindings.getOrDefault(key, Stored.nothing());
      int version = binding.binding().version();
      boolean replaces = before.version() < version
          || before.version() == version && before.active().isPresent();
      if (replaces) {
        put(binding);
      }
      return replaces;
    });
  }

  @Override
  public Uni<Boolean> retire(WorkspaceId workspace, BoardId board,
      BindingRef binding) {
    return Uni.createFrom().item(() -> {
      String key = keyOf(workspace, board, binding.key());
      Stored before = bindings.getOrDefault(key, Stored.nothing());
      boolean replaces = before.version() <= binding.version();
      if (replaces) {
        bindings.put(key, new Stored(binding.version(), Optional.empty()));
      }
      return replaces;
    });
  }

  @Override
  public Uni<Void> occurred(WorkspaceId workspace, LastStart start) {
    return Uni.createFrom().item(() -> last.merge(
        keyOf(workspace, start.board(), start.bindingKey()) + "/"
            + start.node(),
        start, (before, after) -> before.at().isAfter(after.at())
            ? before
            : after))
        .replaceWithVoid();
  }

  @Override
  public Uni<List<LastStart>> lastIn(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> last.entrySet().stream()
        .filter(entry -> entry.getKey().startsWith(workspace.value() + "/"))
        .map(Map.Entry::getValue)
        .filter(start -> start.board().equals(board)).toList());
  }

  public void put(StartBinding binding) {
    bindings.put(
        keyOf(binding.workspace(), binding.board(), binding.binding().key()),
        new Stored(binding.binding().version(), Optional.of(binding)));
  }

  public void clear() {
    bindings.clear();
    last.clear();
  }

  private static String keyOf(WorkspaceId workspace, BoardId board,
      String bindingKey) {
    return String.join("/", workspace.value(), board.value(), bindingKey);
  }
}
