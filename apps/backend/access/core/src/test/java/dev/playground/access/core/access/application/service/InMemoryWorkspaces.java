package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

class InMemoryWorkspaces implements Workspaces {

  private static final Comparator<Workspace> BY_NAME = Comparator
      .comparing((Workspace workspace) -> workspace.name().strip()
          .toLowerCase(Locale.ROOT))
      .thenComparing(workspace -> workspace.id().value());

  private final Map<WorkspaceId, Workspace> stored = new LinkedHashMap<>();
  private final InMemoryRoles roles;

  InMemoryWorkspaces(InMemoryRoles roles) {
    this.roles = roles;
  }

  @Override
  public Uni<Void> create(Workspace workspace, Role administrator) {
    return roles.save(workspace.id(), administrator)
        .invoke(saved -> stored.put(workspace.id(), workspace))
        .replaceWithVoid();
  }

  @Override
  public Uni<Workspace> find(WorkspaceId id) {
    return Uni.createFrom().item(() -> stored.get(id));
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

  void forget(WorkspaceId id) {
    stored.remove(id);
  }

  private List<Workspace> byName() {
    return stored.values().stream().sorted(BY_NAME).toList();
  }
}
