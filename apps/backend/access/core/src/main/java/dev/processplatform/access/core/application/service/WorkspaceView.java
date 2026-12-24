package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Role;

public record WorkspaceView(WorkspaceAccess access, List<Role> roles,
    List<DirectoryGroup> groups, List<WorkspaceMember> members) {

  public WorkspaceView {
    Objects.requireNonNull(access, "access");
    roles = List.copyOf(roles);
    groups = List.copyOf(groups);
    members = List.copyOf(members);
  }
}
