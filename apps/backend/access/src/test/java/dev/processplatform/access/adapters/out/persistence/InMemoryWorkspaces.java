package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import dev.processplatform.idempotency.NewReceipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@Mock
@ApplicationScoped
public class InMemoryWorkspaces implements Workspaces {

  @Inject
  InMemoryReceipts receipts;

  private final Map<WorkspaceId, Workspace> stored = new ConcurrentHashMap<>();
  private final AtomicReference<RuntimeException> nextFailure = new AtomicReference<>();
  private final List<WorkspaceDeleted> deletions = new CopyOnWriteArrayList<>();
  private final InMemoryRoles roles;

  InMemoryWorkspaces(InMemoryRoles roles) {
    this.roles = roles;
  }

  public Uni<Void> create(Workspace workspace, Role administrator) {
    return roles.save(workspace.id(), administrator)
        .invoke(saved -> stored.put(workspace.id(), workspace.savedAs(1)))
        .replaceWithVoid();
  }

  @Override
  public Uni<Workspace> find(WorkspaceId id) {
    return Uni.createFrom().item(() -> present(stored.get(id)));
  }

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
