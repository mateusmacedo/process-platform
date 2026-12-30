package dev.processplatform.access.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Os últimos workspaces que a pessoa abriu, do mais novo ao mais antigo, sem
 * repetir.
 */
public record RecentWorkspaceList(List<WorkspaceId> ids) {

  private static final int CAPACITY = 5;

  public RecentWorkspaceList {
    ids = List.copyOf(ids);
  }

  public static RecentWorkspaceList none() {
    return new RecentWorkspaceList(List.of());
  }

  public RecentWorkspaceList opened(WorkspaceId workspace) {
    List<WorkspaceId> reordered = new ArrayList<>(ids);
    reordered.remove(workspace);
    reordered.addFirst(workspace);
    int kept = Math.min(reordered.size(), CAPACITY);
    return new RecentWorkspaceList(reordered.subList(0, kept));
  }

  public List<WorkspaceId> among(Set<WorkspaceId> reachable) {
    return ids.stream().filter(reachable::contains).toList();
  }
}
