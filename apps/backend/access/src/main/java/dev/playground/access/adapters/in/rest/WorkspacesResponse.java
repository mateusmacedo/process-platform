package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.ListWorkspaces;
import java.util.List;

/** Uma página da lista de workspaces; {@code nextCursor} é nulo na última. */
public record WorkspacesResponse(List<WorkspaceResponse> items,
    String nextCursor) {

  static WorkspacesResponse of(ListWorkspaces.Page page) {
    return new WorkspacesResponse(
        page.workspaces().stream().map(WorkspaceResponse::of).toList(),
        page.nextCursor());
  }
}
