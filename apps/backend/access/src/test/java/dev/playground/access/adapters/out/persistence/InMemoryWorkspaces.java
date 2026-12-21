package dev.playground.access.adapters.out.persistence;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.domain.model.Role;
import dev.playground.access.core.domain.model.Workspace;
import dev.playground.access.core.domain.model.WorkspaceDeleted;
import dev.playground.access.core.domain.model.WorkspaceId;
import dev.playground.access.core.domain.port.out.Workspaces;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

@Mock
@ApplicationScoped
public class InMemoryWorkspaces implements Workspaces {

  private static final Comparator<Workspace> BY_NAME = Comparator
      .comparing((Workspace workspace) -> workspace.name().strip()
          .toLowerCase(Locale.ROOT))
      .thenComparing(workspace -> workspace.id().value());

  private final Map<WorkspaceId, Workspace> stored = new ConcurrentHashMap<>();
  private final AtomicReference<RuntimeException> nextFailure = new AtomicReference<>();
  private final List<WorkspaceDeleted> deletions = new CopyOnWriteArrayList<>();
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
    return Uni.createFrom().item(() -> present(stored.get(id)));
  }

  @Override
  public Uni<Workspace> save(Workspace workspace) {
    return Uni.createFrom().item(() -> {
      RuntimeException failure = nextFailure.getAndSet(null);
      if (failure != null) {
        throw failure;
      }
      return stored.compute(workspace.id(),
          (id, current) -> saved(current, workspace));
    });
  }

  public void failNextSave(RuntimeException failure) {
    nextFailure.set(failure);
  }

  @Override
  public Uni<Workspace> delete(Workspace deleted, WorkspaceDeleted fact) {
    return save(deleted).invoke(saved -> deletions.add(fact));
  }

  /** Os fatos de exclusão gravados, na ordem. */
  public List<WorkspaceDeleted> deletions() {
    return List.copyOf(deletions);
  }

  @Override
  public Uni<List<Workspace>> all() {
    return Uni.createFrom().item(this::byName);
  }

  // NOTE: devolve tudo numa página só; a paginação é testada no núcleo e no
  // adaptador do DynamoDB.
  @Override
  public Uni<Results> list(Listing listing) {
    return Uni.createFrom().item(() -> new Results(byName(), null));
  }

  private static Workspace present(Workspace workspace) {
    return workspace == null || workspace.deleted() ? null : workspace;
  }

  private static Workspace saved(Workspace current, Workspace workspace) {
    if (current == null || workspace.version() != current.version()) {
      throw AccessError.conflict("O espaço mudou desde a leitura");
    }
    return new Workspace(workspace.id(), workspace.name(),
        current.version() + 1, workspace.deleted());
  }

  private List<Workspace> byName() {
    return stored.values().stream().filter(workspace -> !workspace.deleted())
        .sorted(BY_NAME).toList();
  }
}
