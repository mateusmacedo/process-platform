package dev.processplatform.access.core.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

class InMemoryWorkspaces implements Workspaces {

  InMemoryReceipts receipts = new InMemoryReceipts();
  private final Map<WorkspaceId, Workspace> stored = new LinkedHashMap<>();
  private final List<WorkspaceDeleted> deletions = new ArrayList<>();
  private final InMemoryRoles roles;

  InMemoryWorkspaces(InMemoryRoles roles) {
    this.roles = roles;
  }

  public Uni<Void> create(Workspace workspace, Role administrator) {
    return roles.save(workspace.id(), administrator)
        .invoke(saved -> stored.put(workspace.id(), workspace))
        .replaceWithVoid();
  }

  @Override
  public Uni<Workspace> find(WorkspaceId id) {
    return Uni.createFrom().item(() -> present(stored.get(id)));
  }

  public Uni<Workspace> save(Workspace workspace) {
    return Uni.createFrom().item(() -> {
      Workspace current = stored.get(workspace.id());
      if (current == null || workspace.version() != current.version()) {
        throw AccessError.conflict("O espaço mudou desde a leitura");
      }
      Workspace saved = new Workspace(workspace.id(), workspace.name(),
          current.version() + 1, workspace.deleted());
      stored.put(saved.id(), saved);
      return saved;
    });
  }

  public Uni<Workspace> delete(Workspace deleted, WorkspaceDeleted fact) {
    return save(deleted).invoke(saved -> deletions.add(fact));
  }

  List<WorkspaceDeleted> deletions() {
    return List.copyOf(deletions);
  }

  @Override
  public Uni<List<Workspace>> all() {
    return Uni.createFrom().item(this::byName);
  }

  // NOTE: o cursor é a posição do próximo workspace na lista ordenada.
  @Override
  public Uni<Results> list(Listing listing) {
    return Uni.createFrom().item(() -> {
      List<Workspace> found = byName();
      int from = listing.cursor() == null
          ? 0
          : Integer.parseInt(listing.cursor());
      int to = Math.min(found.size(), from + listing.limit());
      String next = to < found.size() ? Integer.toString(to) : null;
      return new Results(found.subList(from, to), next);
    });
  }

  private static Workspace present(Workspace workspace) {
    return workspace == null || workspace.deleted() ? null : workspace;
  }

  void forget(WorkspaceId id) {
    stored.remove(id);
  }

  private List<Workspace> byName() {
    return stored.values().stream().filter(workspace -> !workspace.deleted())
        .sorted(Workspace.BY_NAME).toList();
  }

  @Override
  public Uni<Void> create(Workspace workspace, Role administrator,
      NewReceipt receipt) {
    return receipts.commit(receipt, create(workspace, administrator));
  }

  @Override
  public Uni<Workspace> save(Workspace workspace, NewReceipt receipt) {
    return receipts.commit(receipt, save(workspace));
  }

  @Override
  public Uni<Workspace> delete(Workspace deleted, WorkspaceDeleted fact,
      NewReceipt receipt) {
    return receipts.commit(receipt, delete(deleted, fact));
  }
}
