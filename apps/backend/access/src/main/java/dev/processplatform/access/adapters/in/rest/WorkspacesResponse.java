package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.application.service.ListWorkspaces;

/** Uma página da lista de workspaces; {@code nextCursor} é nulo na última. */
public record WorkspacesResponse(List<WorkspaceResponse> items,
    String nextCursor) {

  static WorkspacesResponse of(ListWorkspaces.Page page) {
    return new WorkspacesResponse(
        page.workspaces().stream().map(WorkspaceResponse::of).toList(),
        page.nextCursor());
  }
}
