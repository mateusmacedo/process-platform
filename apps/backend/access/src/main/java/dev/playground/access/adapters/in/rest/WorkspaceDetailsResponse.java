package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.WorkspaceView;
import java.util.List;

public record WorkspaceDetailsResponse(String id, String name,
    List<String> permissions, List<RoleResponse> roles,
    List<MemberResponse> members) {

  static WorkspaceDetailsResponse of(WorkspaceView view) {
    WorkspaceResponse workspace = WorkspaceResponse.of(view.access());
    return new WorkspaceDetailsResponse(workspace.id(), workspace.name(),
        workspace.permissions(),
        view.roles().stream().map(RoleResponse::of).toList(),
        view.members().stream().map(MemberResponse::of).toList());
  }
}
