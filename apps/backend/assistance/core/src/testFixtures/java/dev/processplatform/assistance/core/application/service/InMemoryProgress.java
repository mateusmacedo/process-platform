package dev.processplatform.assistance.core.application.service;

import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import io.smallrye.mutiny.Uni;

/**
 * As partes e a posse em memória, com as condições das escritas da tabela: a
 * sugestão aguarda, na mesma tentativa, e o {@code seq} é novo.
 */
final class InMemoryProgress implements SuggestionProgress {

  private final InMemoryAssistance store;
  private final Map<SuggestionId, List<SuggestionPart>> parts = new HashMap<>();
  private final List<Instant> leases = new ArrayList<>();
  private boolean stopRequested;
  private boolean leaseLost;
  private final List<String> stages = new ArrayList<>();

  InMemoryProgress(InMemoryAssistance store) {
    this.store = store;
  }

  void seed(SuggestionId id, SuggestionPart part) {
    parts.computeIfAbsent(id, key -> new ArrayList<>()).add(part);
  }

  void requestStop() {
    stopRequested = true;
  }

  void loseTheLease() {
    leaseLost = true;
  }

  List<SuggestionPart> stored(SuggestionId id) {
    return List.copyOf(parts.getOrDefault(id, List.of()));
  }

  List<Instant> leases() {
    return List.copyOf(leases);
  }

  @Override
  public Uni<List<SuggestionPart>> parts(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom().item(() -> stored(id));
  }

  @Override
  public Uni<Boolean> append(Suggestion attempted, SuggestionPart part,
      Instant leaseEnd) {
    return Uni.createFrom().item(() -> {
      boolean taken = stored(attempted.id()).stream()
          .anyMatch(existing -> existing.seq() == part.seq());
      if (!owns(attempted) || stopRequested || taken) {
        return false;
      }
      seed(attempted.id(), part);
      leases.add(leaseEnd);
      return true;
    });
  }

  @Override
  public Uni<Boolean> renew(Suggestion attempted, Instant leaseEnd) {
    return Uni.createFrom().item(() -> {
      if (!owns(attempted)) {
        return false;
      }
      leases.add(leaseEnd);
      return true;
    });
  }

  List<String> stages() {
    return List.copyOf(stages);
  }

  @Override
  public Uni<Boolean> enter(Suggestion attempted, SuggestionStage stage,
      String tool) {
    return Uni.createFrom().item(() -> {
      if (!owns(attempted)) {
        return false;
      }
      stages.add(tool == null ? stage.value() : stage.value() + ":" + tool);
      return true;
    });
  }

  @Override
  public Uni<SuggestionControl> control(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom().item(() -> {
      Suggestion current = store.stored(workspace, id);
      if (current == null || !current.isPending()) {
        return SuggestionControl.ENDED;
      }
      return stopRequested
          ? SuggestionControl.STOP_REQUESTED
          : SuggestionControl.RUNNING;
    });
  }

  private boolean owns(Suggestion attempted) {
    Suggestion current = store.stored(attempted.workspace(), attempted.id());
    return !leaseLost && current != null && current.isPending()
        && current.attempts() == attempted.attempts();
  }
}
