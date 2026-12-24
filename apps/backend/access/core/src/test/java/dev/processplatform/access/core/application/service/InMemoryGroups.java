package dev.processplatform.access.core.application.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import io.smallrye.mutiny.Uni;

class InMemoryGroups implements Groups {

  private final Map<WorkspaceId, Map<GroupId, DirectoryGroup>> stored = new LinkedHashMap<>();

  @Override
  public Uni<List<DirectoryGroup>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> List.copyOf(of(workspace).values()));
  }

  @Override
  public Uni<DirectoryGroup> find(WorkspaceId workspace, GroupId id) {
    return Uni.createFrom().item(() -> of(workspace).get(id));
  }

  @Override
  public Uni<DirectoryGroup> add(WorkspaceId workspace, DirectoryGroup group) {
    return Uni.createFrom().item(() -> write(workspace, group));
  }

  @Override
  public Uni<DirectoryGroup> replace(WorkspaceId workspace,
      DirectoryGroup read, DirectoryGroup changed) {
    return Uni.createFrom().item(() -> write(workspace, changed));
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, DirectoryGroup group) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireCurrentVersion(workspace, group);
      of(workspace).remove(group.id());
    });
  }

  DirectoryGroup write(WorkspaceId workspace, DirectoryGroup group) {
    requireCurrentVersion(workspace, group);
    requireFreeName(workspace, group);
    DirectoryGroup saved = group.savedAs(group.version() + 1);
    of(workspace).put(saved.id(), saved);
    return saved;
  }

  void requireCurrentVersion(WorkspaceId workspace, DirectoryGroup group) {
    DirectoryGroup current = of(workspace).get(group.id());
    long savedVersion = current == null ? 0 : current.version();
    if (group.version() != savedVersion) {
      throw AccessError.conflict("O agrupamento mudou desde a leitura");
    }
  }

  private void requireFreeName(WorkspaceId workspace, DirectoryGroup group) {
    boolean taken = of(workspace).values().stream()
        .filter(other -> !other.id().equals(group.id()))
        .filter(other -> other.kind() == group.kind())
        .anyMatch(
            other -> other.normalizedName().equals(group.normalizedName()));
    if (taken) {
      throw AccessError.groupNameTaken("Outro agrupamento já tem esse nome");
    }
  }

  private Map<GroupId, DirectoryGroup> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
