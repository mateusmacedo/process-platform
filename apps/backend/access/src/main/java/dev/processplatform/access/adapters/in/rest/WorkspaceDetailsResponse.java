package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.application.service.WorkspaceView;

public record WorkspaceDetailsResponse(String id, String name,
    List<String> permissions, List<RoleResponse> roles,
    List<GroupResponse> groups, List<MemberResponse> members,
    long revision) implements Revised {

  static WorkspaceDetailsResponse of(WorkspaceView view) {
    WorkspaceResponse workspace = WorkspaceResponse.of(view.access());
    return new WorkspaceDetailsResponse(workspace.id(), workspace.name(),
        workspace.permissions(),
        view.roles().stream().map(RoleResponse::of).toList(),
        view.groups().stream().map(GroupResponse::of).toList(),
        view.members().stream().map(MemberResponse::of).toList(),
        workspace.revision());
  }
}
