package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mock
@ApplicationScoped
public class InMemoryWorkspaces implements Workspaces {

  private static final Comparator<Workspace> BY_NAME = Comparator
      .comparing((Workspace workspace) -> workspace.name().strip()
          .toLowerCase(Locale.ROOT))
      .thenComparing(workspace -> workspace.id().value());

  private final Map<WorkspaceId, Workspace> stored = new ConcurrentHashMap<>();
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

  // NOTE: devolve tudo numa página só; a paginação é testada no núcleo e no
  // adaptador do DynamoDB.
  @Override
  public Uni<Results> list(Listing listing) {
    return Uni.createFrom().item(() -> new Results(byName(), null));
  }

  private List<Workspace> byName() {
    return stored.values().stream().sorted(BY_NAME).toList();
  }
}
